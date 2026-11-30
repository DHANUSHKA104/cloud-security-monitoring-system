package com.cloudsec.monitor.agent;

import com.cloudsec.monitor.agent.dto.PackageReportDto;
import com.cloudsec.monitor.asset.*;
import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.vulnerability.AssetPackage;
import com.cloudsec.monitor.vulnerability.AssetPackageRepository;
import com.cloudsec.monitor.vulnerability.CvePackageAlias;
import com.cloudsec.monitor.vulnerability.CvePackageAliasRepository;
import com.cloudsec.monitor.vulnerability.VulnerabilityScannerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class AgentService {

    private static final Logger log = LoggerFactory.getLogger(AgentService.class);

    private final AgentRepository agentRepository;
    private final AssetRepository assetRepository;
    private final AssetPackageRepository packageRepository;
    private final CvePackageAliasRepository aliasRepository;
    private final VulnerabilityScannerService scannerService;

    public AgentService(
            AgentRepository agentRepository,
            AssetRepository assetRepository,
            AssetPackageRepository packageRepository,
            CvePackageAliasRepository aliasRepository,
            VulnerabilityScannerService scannerService
    ) {
        this.agentRepository = agentRepository;
        this.assetRepository = assetRepository;
        this.packageRepository = packageRepository;
        this.aliasRepository = aliasRepository;
        this.scannerService = scannerService;
    }

    @Transactional
    public Agent registerAgent(String hostname, String agentVersion) {
        if (hostname == null || hostname.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Hostname cannot be null or blank");
        }

        String host = hostname.trim();
        Optional<Agent> existingOpt = agentRepository.findByHostname(host);

        // Find or provision matching Asset
        String assetCode = "SRV-" + host.toUpperCase();
        Asset asset = assetRepository.findByCodeIgnoreCase(assetCode)
                .or(() -> assetRepository.findByNameIgnoreCase(host))
                .orElseGet(() -> {
                    Asset newAsset = new Asset(
                            assetCode,
                            host,
                            AssetType.VIRTUAL_MACHINE,
                            CloudProvider.ON_PREMISE,
                            Criticality.HIGH,
                            "127.0.0.1",
                            "res-" + host.toLowerCase(),
                            AssetStatus.ACTIVE,
                            "Infrastructure Security"
                    );
                    newAsset.setStatus(AssetStatus.ACTIVE);
                    return assetRepository.save(newAsset);
                });

        Agent agent;
        if (existingOpt.isPresent()) {
            agent = existingOpt.get();
            agent.setAgentVersion(agentVersion != null ? agentVersion : "1.0.0");
            agent.setLastSeenAt(Instant.now());
            if (agent.getAsset() == null) {
                agent.setAsset(asset);
            }
        } else {
            agent = new Agent(asset, host, agentVersion != null ? agentVersion : "1.0.0");
        }

        Agent saved = agentRepository.save(agent);
        log.info("Agent registered/updated: hostname={}, version={}, assetId={}", host, agent.getAgentVersion(), asset.getId());
        return saved;
    }

    @Transactional
    public void heartbeat(String hostname) {
        if (hostname == null || hostname.isBlank()) return;
        agentRepository.findByHostname(hostname.trim()).ifPresent(agent -> {
            agent.setLastSeenAt(Instant.now());
            agentRepository.save(agent);
        });
    }

    @Transactional
    public Map<String, Object> syncPackages(UUID assetId, List<PackageReportDto> packages) {
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Asset not found with ID: " + assetId));

        // Atomically replace package snapshot, deduplicating multi-arch/repeated reports
        packageRepository.deleteByAssetId(assetId);
        packageRepository.flush();

        Set<String> seenKeys = new HashSet<>();
        List<AssetPackage> entities = new ArrayList<>();
        for (PackageReportDto dto : packages) {
            if (dto.getPackageName() == null || dto.getPackageName().isBlank()
                    || dto.getInstalledVersion() == null || dto.getInstalledVersion().isBlank()) {
                continue;
            }
            String pkgName = dto.getPackageName().trim();
            String instVer = dto.getInstalledVersion().trim();
            String arch = (dto.getArchitecture() != null && !dto.getArchitecture().isBlank())
                    ? dto.getArchitecture().trim()
                    : "amd64";
            String dedupKey = pkgName + "|" + instVer + "|" + arch;
            if (!seenKeys.add(dedupKey)) {
                continue;
            }

            String product = dto.getCveProduct();
            if (product == null || product.isBlank()) {
                product = aliasRepository.findByPackageName(pkgName)
                        .map(CvePackageAlias::getCveProduct)
                        .orElse(pkgName);
            }
            entities.add(new AssetPackage(asset, pkgName, product.trim(), instVer, arch));
        }

        packageRepository.saveAll(entities);
        log.info("Synchronized {} unique package entries for asset {}", entities.size(), asset.getName());

        // Trigger immediate vulnerability scan
        scannerService.scanAsset(assetId);

        return Map.of(
                "assetId", assetId,
                "syncedPackages", entities.size(),
                "status", "SUCCESS"
        );
    }
}
