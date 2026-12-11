package com.cloudsec.monitor.blocklist;

import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class IpBlocklistService {

    private static final Logger log = LoggerFactory.getLogger(IpBlocklistService.class);

    private final IpBlocklistRepository repository;
    private final IpAllowlistRepository allowlistRepository;

    // Fast in-memory cache for O(1) checks on every HTTP request
    private final ConcurrentHashMap<String, Instant> blocklistCache = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<String> allowlistCidrsCache = new CopyOnWriteArrayList<>();

    // Built-in loopback / local addresses that must never be blocked
    private static final Set<String> BUILTIN_IMMUNE_IPS = Set.of(
            "127.0.0.1",
            "0:0:0:0:0:0:0:1",
            "::1",
            "localhost"
    );

    public IpBlocklistService(IpBlocklistRepository repository, IpAllowlistRepository allowlistRepository) {
        this.repository = repository;
        this.allowlistRepository = allowlistRepository;
    }

    @PostConstruct
    public void initCache() {
        refreshCache();
    }

    public static String normalizeIp(String ip) {
        if (ip == null) return null;
        String clean = ip.trim();
        if (clean.isEmpty()) return clean;
        if (clean.startsWith("[") && clean.endsWith("]")) {
            clean = clean.substring(1, clean.length() - 1);
        }
        String lower = clean.toLowerCase();
        if (lower.startsWith("::ffff:")) {
            clean = clean.substring(7);
            lower = clean.toLowerCase();
        }
        if ("0:0:0:0:0:0:0:1".equals(lower) || "::1".equals(lower)) {
            return "127.0.0.1";
        }
        return clean;
    }

    public synchronized void refreshCache() {
        try {
            Instant now = Instant.now();
            List<IpBlocklist> active = repository.findByExpiresAtAfterOrderByBlockedAtDesc(now);
            blocklistCache.clear();
            for (IpBlocklist b : active) {
                blocklistCache.put(normalizeIp(b.getIpAddress()), b.getExpiresAt());
            }

            List<IpAllowlist> allowRows = allowlistRepository.findAll();
            allowlistCidrsCache.clear();
            for (IpAllowlist a : allowRows) {
                allowlistCidrsCache.add(a.getCidr());
            }
            log.info("Initialized IP Blocklist cache ({} active blocked IPs, {} allowlist CIDRs)",
                    blocklistCache.size(), allowlistCidrsCache.size());
        } catch (Exception e) {
            log.warn("Could not preload IP blocklist/allowlist cache: {}", e.getMessage());
        }
    }

    public boolean isImmune(String ip) {
        if (ip == null || ip.isBlank()) return true;
        String normalized = normalizeIp(ip);
        if (BUILTIN_IMMUNE_IPS.contains(normalized.toLowerCase())) return true;

        for (String cidr : allowlistCidrsCache) {
            if (matchesCidr(normalized, cidr)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesCidr(String ipStr, String cidr) {
        try {
            if (!cidr.contains("/")) {
                InetAddress a = InetAddress.getByName(normalizeIp(ipStr));
                InetAddress b = InetAddress.getByName(normalizeIp(cidr));
                return Arrays.equals(a.getAddress(), b.getAddress());
            }
            String[] parts = cidr.split("/", 2);
            InetAddress targetAddr = InetAddress.getByName(normalizeIp(ipStr));
            InetAddress networkAddr = InetAddress.getByName(parts[0].trim());
            int prefixLen = Integer.parseInt(parts[1].trim());

            byte[] targetBytes = targetAddr.getAddress();
            byte[] networkBytes = networkAddr.getAddress();
            if (targetBytes.length != networkBytes.length) {
                return false;
            }
            int fullBytes = prefixLen / 8;
            int remBits = prefixLen % 8;
            for (int i = 0; i < fullBytes && i < targetBytes.length; i++) {
                if (targetBytes[i] != networkBytes[i]) return false;
            }
            if (remBits > 0 && fullBytes < targetBytes.length) {
                int mask = (0xFF << (8 - remBits)) & 0xFF;
                if ((targetBytes[fullBytes] & mask) != (networkBytes[fullBytes] & mask)) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isBlocked(String ip) {
        if (ip == null || ip.isBlank() || isImmune(ip)) {
            return false;
        }

        String normalized = normalizeIp(ip);
        Instant expiresAt = blocklistCache.get(normalized);
        if (expiresAt == null) {
            return false;
        }

        if (Instant.now().isAfter(expiresAt)) {
            blocklistCache.remove(normalized);
            return false;
        }

        return true;
    }

    @Transactional
    public IpBlocklist blockIp(String ip, String blockedBy, String reason, Duration duration) {
        if (ip == null || ip.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "IP address is required");
        }

        String targetIp = normalizeIp(ip);
        if (targetIp.contains("/") || !isParseableIp(targetIp)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid IP address syntax: " + ip);
        }
        if (isImmune(targetIp)) {
            log.warn("Attempted to block immune/allowlisted IP {}. Ignoring request.", targetIp);
            return null;
        }

        Instant expiresAt = Instant.now().plus(duration != null ? duration : Duration.ofHours(24));

        Optional<IpBlocklist> existing = repository.findByIpAddress(targetIp);
        IpBlocklist record;
        if (existing.isPresent()) {
            record = existing.get();
            record.setBlockedByPlaybook(blockedBy != null ? blockedBy : "SYSTEM");
            record.setReason(reason != null ? reason : "Suspicious activity detected");
            if (expiresAt.isAfter(record.getExpiresAt())) {
                record.setExpiresAt(expiresAt);
            }
        } else {
            record = new IpBlocklist(targetIp, blockedBy != null ? blockedBy : "SYSTEM",
                    reason != null ? reason : "Suspicious activity detected", expiresAt);
        }

        IpBlocklist saved = repository.save(record);
        blocklistCache.put(targetIp, saved.getExpiresAt());
        log.warn("IP {} actively quarantined in ip_blocklist until {}", targetIp, saved.getExpiresAt());
        return saved;
    }

    @Transactional
    public boolean unblockIp(String ip) {
        if (ip == null || ip.isBlank()) return false;
        String targetIp = normalizeIp(ip);
        Optional<IpBlocklist> existing = repository.findByIpAddress(targetIp);
        if (existing.isEmpty()) {
            blocklistCache.remove(targetIp);
            return false;
        }
        repository.delete(existing.get());
        blocklistCache.remove(targetIp);
        log.info("IP {} successfully removed from blocklist", targetIp);
        return true;
    }

    @Transactional(readOnly = true)
    public List<IpBlocklist> getActiveBlockedIps() {
        return repository.findByExpiresAtAfterOrderByBlockedAtDesc(Instant.now());
    }

    @Transactional(readOnly = true)
    public List<IpAllowlist> getAllowlist() {
        return allowlistRepository.findAll();
    }

    @Transactional
    public IpAllowlist addAllowlistCidr(String cidr, String description, UUID createdBy) {
        if (cidr == null || cidr.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "CIDR or IP address is required");
        }
        String trimmed = cidr.trim();
        String normalizedCidr;
        if (trimmed.contains("/")) {
            String[] parts = trimmed.split("/", 2);
            String base = normalizeIp(parts[0]);
            InetAddress addr = parseIp(base);
            if (addr == null) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid IP/CIDR syntax: " + cidr);
            }
            int maxPrefix = addr.getAddress().length * 8;
            int prefix;
            try {
                prefix = Integer.parseInt(parts[1].trim());
            } catch (NumberFormatException e) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid CIDR prefix length: " + parts[1]);
            }
            if (prefix < 0 || prefix > maxPrefix) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "CIDR prefix out of range (0-" + maxPrefix + ")");
            }
            normalizedCidr = base + "/" + prefix;
        } else {
            String base = normalizeIp(trimmed);
            InetAddress addr = parseIp(base);
            if (addr == null) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid IP/CIDR syntax: " + cidr);
            }
            int defaultPrefix = addr.getAddress().length * 8;
            normalizedCidr = base + "/" + defaultPrefix;
        }

        if (allowlistRepository.existsByCidr(normalizedCidr)) {
            return allowlistRepository.findByCidr(normalizedCidr).orElseThrow();
        }
        IpAllowlist saved = allowlistRepository.save(
                new IpAllowlist(normalizedCidr, description != null && !description.isBlank() ? description.trim() : "Trusted admin allowlist CIDR", createdBy)
        );
        refreshCache();
        return saved;
    }

    private static boolean isParseableIp(String ip) {
        return parseIp(ip) != null;
    }

    private static InetAddress parseIp(String ip) {
        if (ip == null || ip.isBlank()) return null;
        try {
            // Reject hostnames by checking numeric IPv4 or IPv6 structure
            boolean looksNumeric = ip.matches("^[0-9.]+$") || ip.contains(":");
            if (!looksNumeric) return null;
            return InetAddress.getByName(ip);
        } catch (Exception e) {
            return null;
        }
    }

    @Transactional
    public void removeAllowlistCidr(UUID id) {
        IpAllowlist entry = allowlistRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Allowlist entry not found"));
        if ("127.0.0.0/8".equals(entry.getCidr()) || "::1/128".equals(entry.getCidr())) {
            throw new ApiException(ErrorCode.CONFLICT, "Cannot delete protected loopback allowlist entry");
        }
        allowlistRepository.delete(entry);
        refreshCache();
    }

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void cleanupExpiredEntries() {
        try {
            Instant now = Instant.now();
            repository.deleteByExpiresAtBefore(now);
            blocklistCache.entrySet().removeIf(entry -> now.isAfter(entry.getValue()));
        } catch (Exception e) {
            log.debug("Blocklist cleanup encountered transient issue: {}", e.getMessage());
        }
    }
}
