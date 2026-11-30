-- ============================================================================
-- V7__seed_reference.sql: SIEM Rules, Risk Weights, Baselines & Package Aliases
-- ============================================================================

-- 1. Detection Rules Seeding
INSERT INTO detection_rules (id, code, name, rule_type, match_event_type, group_by_field, mitre_technique, severity, time_window_seconds, threshold_count, sequence_definition, enabled)
VALUES
    (
        'c0000000-0000-0000-0000-000000000001',
        'RULE_BRUTE_FORCE_IP',
        'Inbound Authentication Brute Force Burst (By Source IP)',
        'THRESHOLD',
        'AUTH_LOGIN_FAILED',
        'source_ip',
        'T1110',
        'MEDIUM',
        120,
        5,
        NULL,
        true
    ),
    (
        'c0000000-0000-0000-0000-000000000002',
        'RULE_BRUTE_FORCE_USER',
        'Targeted Account Password Spray (By Username)',
        'THRESHOLD',
        'AUTH_LOGIN_FAILED',
        'username',
        'T1110',
        'MEDIUM',
        120,
        5,
        NULL,
        true
    ),
    (
        'c0000000-0000-0000-0000-000000000003',
        'RULE_ACCOUNT_TAKEOVER',
        'Multi-Stage SSH Compromise Followed by Privilege Escalation',
        'SEQUENCE',
        NULL,
        NULL,
        'T1078',
        'HIGH',
        600,
        NULL,
        '{
            "stages": [
                {
                    "stage": 1,
                    "event_type": "AUTH_LOGIN_FAILED",
                    "min_count": 5,
                    "window_seconds": 120,
                    "match_fields": ["source_ip", "username", "host_name"]
                },
                {
                    "stage": 2,
                    "event_type": "AUTH_LOGIN_SUCCESS",
                    "min_count": 1,
                    "window_seconds": 300,
                    "match_fields": ["source_ip", "username", "host_name"]
                },
                {
                    "stage": 3,
                    "event_type": "PRIVILEGE_ELEVATION",
                    "min_count": 1,
                    "window_seconds": 300,
                    "match_fields": ["username", "host_name"]
                }
            ]
        }'::jsonb,
        true
    )
ON CONFLICT (code) DO UPDATE SET
    name = EXCLUDED.name,
    sequence_definition = EXCLUDED.sequence_definition,
    enabled = EXCLUDED.enabled;

-- 2. Tunable Risk Weights
INSERT INTO risk_config (config_key, weight_value, description)
VALUES
    ('asset.weight.criticality', 0.30, 'Weight of asset business criticality in asset risk score (0 to 1)'),
    ('asset.weight.cve', 0.30, 'Weight of max unpatched CVSS score in asset risk score (0 to 1)'),
    ('asset.weight.alerts', 0.25, 'Weight of active correlated alerts targeting the asset (0 to 1)'),
    ('asset.weight.anomaly', 0.15, 'Weight of volume anomaly baseline Z-score deviation (0 to 1)'),
    ('user.weight.privilege', 0.35, 'Weight of user role privilege (ADMIN=100, ANALYST=60, VIEWER=20)'),
    ('user.weight.failed_logins', 0.30, 'Weight of user failed login attempts in past 24 hours'),
    ('user.weight.alerts', 0.25, 'Weight of active alerts associated with this user account'),
    ('user.weight.mfa_missing', 0.10, 'Penalty weight applied if user account has MFA disabled')
ON CONFLICT (config_key) DO UPDATE SET
    weight_value = EXCLUDED.weight_value,
    description = EXCLUDED.description;

-- 3. Package to Product Aliases
INSERT INTO cve_package_aliases (package_name, cve_product)
VALUES
    ('openssh-server', 'openssh'),
    ('openssh-client', 'openssh'),
    ('libssl3', 'openssl'),
    ('openssl', 'openssl'),
    ('postgresql-14', 'postgresql'),
    ('postgresql-15', 'postgresql'),
    ('postgresql-16', 'postgresql'),
    ('nginx', 'nginx'),
    ('nginx-core', 'nginx'),
    ('python3', 'python'),
    ('python3.10', 'python'),
    ('python3.11', 'python'),
    ('python3.12', 'python'),
    ('sudo', 'sudo'),
    ('curl', 'curl'),
    ('libcurl4', 'curl')
ON CONFLICT (package_name) DO NOTHING;

-- 4. Real NVD CVE Baseline Definitions
INSERT INTO cves (cve_id, description, cvss_score, severity)
VALUES
    ('CVE-2024-6387', 'regreSSHion: Remote Code Execution vulnerability in OpenSSH server due to race condition in signal handler', 8.1, 'HIGH'),
    ('CVE-2023-48795', 'Terrapin Attack: Prefix truncation attack in SSH protocol implementation affecting OpenSSH', 5.9, 'MEDIUM'),
    ('CVE-2021-3156', 'Baron Samedit: Heap-based buffer overflow in Sudo allows unprivileged user to gain root privileges', 7.8, 'HIGH'),
    ('CVE-2022-0778', 'Infinite loop in BN_mod_sqrt() reachable when parsing invalid elliptic curve parameters in OpenSSL', 7.5, 'HIGH'),
    ('CVE-2023-0286', 'X.400 address type confusion in OpenSSL during CRL checking allows arbitrary read/write memory', 7.4, 'HIGH'),
    ('CVE-2023-32681', 'Requests library HTTP proxy authentication credentials leak on redirect in Python', 6.1, 'MEDIUM'),
    ('CVE-2023-38545', 'SOCKS5 heap buffer overflow in curl and libcurl', 9.8, 'CRITICAL'),
    ('CVE-2021-23017', '1-byte memory overwrite in Nginx resolver allows remote code execution via malicious DNS response', 7.7, 'HIGH')
ON CONFLICT (cve_id) DO UPDATE SET
    description = EXCLUDED.description,
    cvss_score = EXCLUDED.cvss_score,
    severity = EXCLUDED.severity;

-- 5. Affected Ranges for Real CVEs (with vendor fixed versions)
INSERT INTO cve_affected_ranges (cve_id, product, version_start, version_start_including, version_end, version_end_including, fixed_version)
VALUES
    ('CVE-2024-6387', 'openssh', '8.5p1', true, '9.8p1', false, '1:8.9p1-3ubuntu0.10'),
    ('CVE-2023-48795', 'openssh', NULL, true, '9.6p1', false, '1:8.9p1-3ubuntu0.6'),
    ('CVE-2021-3156', 'sudo', '1.8.2', true, '1.8.31p2', false, '1.8.31-1ubuntu1.2'),
    ('CVE-2022-0778', 'openssl', '3.0.0', true, '3.0.2', false, '3.0.2-0ubuntu1.2'),
    ('CVE-2023-0286', 'openssl', '3.0.0', true, '3.0.8', false, '3.0.2-0ubuntu1.8'),
    ('CVE-2023-32681', 'python', '2.3.0', true, '2.31.0', false, NULL),
    ('CVE-2023-38545', 'curl', '7.69.0', true, '8.4.0', false, '7.81.0-1ubuntu1.14'),
    ('CVE-2021-23017', 'nginx', '0.6.18', true, '1.20.1', false, '1.18.0-6ubuntu14.1')
ON CONFLICT (cve_id, product, version_start, version_end) DO NOTHING;

-- 6. Static Baseline Event Statistics (UTC Hours 0..167)
-- Populates normal hourly activity baseline for anomaly Z-score calculation
DO $$
DECLARE
    h INT;
BEGIN
    FOR h IN 0..167 LOOP
        INSERT INTO baseline_event_stats (hour_of_week, event_type, mean_count, stddev_count)
        VALUES
            (h, 'AUTH_LOGIN_FAILED', 12.50, 4.20),
            (h, 'AUTH_LOGIN_SUCCESS', 45.00, 8.50),
            (h, 'PRIVILEGE_ELEVATION', 3.00, 1.10)
        ON CONFLICT (hour_of_week, event_type) DO NOTHING;
    END LOOP;
END $$;
