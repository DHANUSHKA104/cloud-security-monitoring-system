-- ============================================================================
-- V8__audit_fixes_and_cves.sql: Schema Hardening, Allowlist, Playbooks & CVEs
-- ============================================================================

-- 1. Multi-architecture uniqueness on asset_packages
ALTER TABLE asset_packages ADD COLUMN IF NOT EXISTS architecture VARCHAR(30) NOT NULL DEFAULT 'amd64';

-- Deduplicate any existing duplicate rows before adding unique constraint
DELETE FROM asset_packages a
USING asset_packages b
WHERE a.id > b.id
  AND a.asset_id = b.asset_id
  AND a.package_name = b.package_name
  AND a.installed_version = b.installed_version
  AND a.architecture = b.architecture;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_asset_pkg_ver_arch') THEN
        ALTER TABLE asset_packages
            ADD CONSTRAINT uq_asset_pkg_ver_arch UNIQUE (asset_id, package_name, installed_version, architecture);
    END IF;
END $$;

-- 2. Trusted CIDR IP Allowlist (Admin-managed immunity rules)
CREATE TABLE IF NOT EXISTS ip_allowlist (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    cidr VARCHAR(64) NOT NULL UNIQUE,
    description VARCHAR(255) NOT NULL,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO ip_allowlist (cidr, description)
VALUES
    ('127.0.0.0/8', 'IPv4 Loopback Interface Immunity'),
    ('::1/128', 'IPv6 Loopback Interface Immunity')
ON CONFLICT (cidr) DO NOTHING;

-- 3. Fix Vulnerability Status Overclaim (CONFIRMED -> POTENTIALLY_VULNERABLE)
UPDATE vulnerability_findings
SET status = 'POTENTIALLY_VULNERABLE'
WHERE status = 'CONFIRMED';

-- 4. Wire Automated Action Codes into Real Playbook Steps
UPDATE playbook_steps
SET action_code = 'ACTION_AUTO_ASSIGN',
    action_type = 'AUTOMATED',
    name = 'Auto-Assign Optimal On-Shift Analyst',
    instructions = 'Execute 100-point smart routing matrix (Skill 40, Workload 30, History 20, Runway 10) to assign responder.'
WHERE playbook_id = 'b0000000-0000-0000-0000-000000000001' AND step_order = 2;

UPDATE playbook_steps
SET action_code = 'ACTION_AUTO_BLOCK_IP',
    action_type = 'AUTOMATED',
    name = 'Application-Layer Quarantine Offending IP',
    instructions = 'Insert offending external IP into ip_blocklist cache; IpBlocklistFilter rejects HTTP/API traffic with 403 IP_BLOCKED.'
WHERE playbook_id = 'b0000000-0000-0000-0000-000000000001' AND step_order = 3;

UPDATE playbook_steps
SET action_code = 'ACTION_AUTO_BLOCK_IP',
    action_type = 'AUTOMATED',
    name = 'Enforce Application-Layer IP Quarantine',
    instructions = 'Insert intrusion source IP into ip_blocklist cache to isolate HTTP/API ingress during multi-stage escalation.'
WHERE playbook_id = 'b0000000-0000-0000-0000-000000000004' AND step_order = 2;

UPDATE playbook_steps
SET action_code = 'ACTION_AUTO_ASSIGN',
    action_type = 'AUTOMATED'
WHERE playbook_id = 'b0000000-0000-0000-0000-000000000004' AND step_order = 1;

-- 5. Align Detection Rule MITRE Mapping (Sudo maps accurately to T1548.003 alongside T1078)
UPDATE detection_rules
SET mitre_technique = 'T1078,T1548.003'
WHERE code = 'RULE_ACCOUNT_TAKEOVER';

-- 6. Real NVD Multi-Branch Corrections & Package Aliases
INSERT INTO cve_package_aliases (package_name, cve_product)
VALUES
    ('python3-requests', 'python-requests')
ON CONFLICT (package_name) DO UPDATE SET cve_product = EXCLUDED.cve_product;

-- Fix CVE-2023-32681 to python-requests instead of python interpreter
UPDATE cve_affected_ranges
SET product = 'python-requests'
WHERE cve_id = 'CVE-2023-32681' AND product = 'python';

-- Add CVE-2021-3156 1.9.x branch (1.9.0 to 1.9.5p1 inclusive) & make 1.8.31p2 inclusive
UPDATE cve_affected_ranges
SET version_end_including = true
WHERE cve_id = 'CVE-2021-3156' AND product = 'sudo' AND version_start = '1.8.2';

INSERT INTO cve_affected_ranges (cve_id, product, version_start, version_start_including, version_end, version_end_including, fixed_version)
VALUES
    ('CVE-2021-3156', 'sudo', '1.9.0', true, '1.9.5p1', true, '1.9.5-1ubuntu1'),
    ('CVE-2022-0778', 'openssl', '1.1.1', true, '1.1.1n', false, '1.1.1f-1ubuntu2.12'),
    ('CVE-2023-0286', 'openssl', '1.1.1', true, '1.1.1t', false, '1.1.1f-1ubuntu2.17')
ON CONFLICT (cve_id, product, version_start, version_end) DO NOTHING;

-- Add verified PostgreSQL NVD CVEs
INSERT INTO cves (cve_id, description, cvss_score, severity)
VALUES
    ('CVE-2024-0985', 'PostgreSQL late privilege drop in REFRESH MATERIALIZED VIEW CONCURRENTLY allows arbitrary SQL function execution', 8.0, 'HIGH'),
    ('CVE-2023-5869', 'PostgreSQL buffer overflow via SQL array modification allows arbitrary code execution by authenticated user', 8.8, 'HIGH')
ON CONFLICT (cve_id) DO UPDATE SET
    description = EXCLUDED.description,
    cvss_score = EXCLUDED.cvss_score,
    severity = EXCLUDED.severity;

INSERT INTO cve_affected_ranges (cve_id, product, version_start, version_start_including, version_end, version_end_including, fixed_version)
VALUES
    ('CVE-2024-0985', 'postgresql', '14.0', true, '14.11', false, '14.11-0ubuntu0.22.04.1'),
    ('CVE-2024-0985', 'postgresql', '16.0', true, '16.2', false, '16.2-1ubuntu4'),
    ('CVE-2023-5869', 'postgresql', '14.0', true, '14.10', false, '14.10-0ubuntu0.22.04.1'),
    ('CVE-2023-5869', 'postgresql', '16.0', true, '16.1', false, '16.1-1')
ON CONFLICT (cve_id, product, version_start, version_end) DO NOTHING;

-- 7. Performance Indexes for Search & Event Filtering
CREATE INDEX IF NOT EXISTS idx_sec_events_type_host ON security_events(event_type, host_name);
CREATE INDEX IF NOT EXISTS idx_alerts_host_status ON alerts(host_name, status);

-- 8. Grant read-only analytics role on new tables
DO $$
BEGIN
    IF EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'analytics_ro') THEN
        GRANT SELECT ON ip_allowlist TO analytics_ro;
    END IF;
END $$;
