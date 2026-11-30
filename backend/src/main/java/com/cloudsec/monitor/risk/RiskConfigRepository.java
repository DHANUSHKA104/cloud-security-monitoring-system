package com.cloudsec.monitor.risk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RiskConfigRepository extends JpaRepository<RiskConfig, String> {
    Optional<RiskConfig> findByConfigKey(String configKey);
}
