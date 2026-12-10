package com.cloudsec.monitor.config;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Safety guard ensuring tests under the "test" profile never connect to the dev/working database.
 */
@Component
@Profile("test")
public class TestDatabaseSafetyGuard {

    private final Environment environment;

    public TestDatabaseSafetyGuard(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    public void verifyIsolatedDatabase() {
        String url = environment.getProperty("spring.datasource.url", "");
        String lower = url.toLowerCase();
        boolean isIsolated = lower.endsWith("/cloudsec_test")
                || lower.contains("/cloudsec_test?")
                || lower.endsWith("/cloudsec_verify")
                || lower.contains("/cloudsec_verify?");
        if (!isIsolated) {
            throw new IllegalStateException(
                    "Refusing to boot test profile against non-isolated database URL: " + url
                            + ". Tests must target cloudsec_test or cloudsec_verify."
            );
        }
    }
}
