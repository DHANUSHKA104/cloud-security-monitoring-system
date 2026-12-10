package com.cloudsec.monitor.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TestDatabaseSafetyGuardTest {

    @Test
    @DisplayName("Safety guard rejects dev/working database URL under test profile")
    void rejectsDevDatabaseUrl() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.1:5432/cloudsec");
        TestDatabaseSafetyGuard guard = new TestDatabaseSafetyGuard(env);

        assertThrows(IllegalStateException.class, guard::verifyIsolatedDatabase);
    }

    @Test
    @DisplayName("Safety guard allows cloudsec_test and cloudsec_verify database URLs")
    void allowsIsolatedTestDatabases() {
        MockEnvironment testEnv = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.1:5432/cloudsec_test");
        MockEnvironment verifyEnv = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.1:5432/cloudsec_verify?sslmode=disable");

        assertDoesNotThrow(() -> new TestDatabaseSafetyGuard(testEnv).verifyIsolatedDatabase());
        assertDoesNotThrow(() -> new TestDatabaseSafetyGuard(verifyEnv).verifyIsolatedDatabase());
    }
}
