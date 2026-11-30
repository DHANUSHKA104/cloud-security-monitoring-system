package com.cloudsec.monitor.risk;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "risk_config")
public class RiskConfig {

    @Id
    @Column(name = "config_key", length = 50)
    private String configKey;

    @Column(name = "weight_value", nullable = false, precision = 4, scale = 2)
    private BigDecimal weightValue;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    public RiskConfig() {
    }

    public RiskConfig(String configKey, BigDecimal weightValue, String description) {
        this.configKey = configKey;
        this.weightValue = weightValue;
        this.description = description;
    }

    public String getConfigKey() {
        return configKey;
    }

    public void setConfigKey(String configKey) {
        this.configKey = configKey;
    }

    public BigDecimal getWeightValue() {
        return weightValue;
    }

    public void setWeightValue(BigDecimal weightValue) {
        this.weightValue = weightValue;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
