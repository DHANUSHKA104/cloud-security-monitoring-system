-- ============================================================
-- V6: Vulnerabilities and Compliance Gaps
-- ============================================================

-- Vulnerability severity / status enums are stored as VARCHAR

CREATE TABLE IF NOT EXISTS vulnerabilities (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    asset_id    UUID NOT NULL REFERENCES assets(id) ON DELETE CASCADE,
    cve_id      VARCHAR(50),
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    severity    VARCHAR(20)  NOT NULL,
    status      VARCHAR(30)  NOT NULL DEFAULT 'OPEN',
    cvss_score  NUMERIC(4,1),
    detected_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_vulnerabilities_asset_id  ON vulnerabilities(asset_id);
CREATE INDEX IF NOT EXISTS idx_vulnerabilities_status    ON vulnerabilities(status);
CREATE INDEX IF NOT EXISTS idx_vulnerabilities_severity  ON vulnerabilities(severity);
CREATE INDEX IF NOT EXISTS idx_vulnerabilities_cve_id    ON vulnerabilities(cve_id);

-- --------------------------------------------------------

CREATE TABLE IF NOT EXISTS compliance_gaps (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    asset_id    UUID NOT NULL REFERENCES assets(id) ON DELETE CASCADE,
    framework   VARCHAR(50)  NOT NULL,
    control_id  VARCHAR(50)  NOT NULL,
    description TEXT         NOT NULL,
    severity    VARCHAR(20)  NOT NULL,
    status      VARCHAR(30)  NOT NULL DEFAULT 'OPEN',
    detected_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_compliance_gaps_asset_id  ON compliance_gaps(asset_id);
CREATE INDEX IF NOT EXISTS idx_compliance_gaps_status    ON compliance_gaps(status);
CREATE INDEX IF NOT EXISTS idx_compliance_gaps_severity  ON compliance_gaps(severity);
CREATE INDEX IF NOT EXISTS idx_compliance_gaps_framework ON compliance_gaps(framework);
