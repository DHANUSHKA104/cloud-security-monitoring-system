package com.cloudsec.monitor.blocklist;

import com.cloudsec.monitor.common.dto.ErrorResponse;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class IpBlocklistFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(IpBlocklistFilter.class);

    private final IpBlocklistService ipBlocklistService;
    private final ObjectMapper objectMapper;
    private final boolean trustForwardedFor;

    // Rate-limit log emissions per blocked IP (at most once every 60s per IP)
    private final ConcurrentHashMap<String, Instant> rateLimiter = new ConcurrentHashMap<>();

    public IpBlocklistFilter(
            IpBlocklistService ipBlocklistService,
            ObjectMapper objectMapper,
            @Value("${app.security.trust-forwarded-for:false}") boolean trustForwardedFor
    ) {
        this.ipBlocklistService = ipBlocklistService;
        this.objectMapper = objectMapper;
        this.trustForwardedFor = trustForwardedFor;
    }

    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) return "127.0.0.1";
        if (trustForwardedFor) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String firstIp = forwarded.split(",")[0].trim();
                if (!firstIp.isEmpty()) {
                    return IpBlocklistService.normalizeIp(firstIp);
                }
            }
        }
        return IpBlocklistService.normalizeIp(request.getRemoteAddr());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String clientIp = resolveClientIp(request);

        if (ipBlocklistService.isBlocked(clientIp)) {
            Instant lastLog = rateLimiter.get(clientIp);
            Instant now = Instant.now();
            if (lastLog == null || now.isAfter(lastLog.plusSeconds(60))) {
                rateLimiter.put(clientIp, now);
                log.warn("Blocked request to {} from quarantined IP {}", request.getRequestURI(), clientIp);
            }

            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            ErrorResponse error = new ErrorResponse(
                    HttpStatus.FORBIDDEN.value(),
                    HttpStatus.FORBIDDEN.getReasonPhrase(),
                    "IP_BLOCKED",
                    "Access denied: IP address " + clientIp + " is actively quarantined in blocklist.",
                    request.getRequestURI(),
                    List.of()
            );

            response.getWriter().write(objectMapper.writeValueAsString(error));
            return;
        }

        filterChain.doFilter(request, response);
    }
}
