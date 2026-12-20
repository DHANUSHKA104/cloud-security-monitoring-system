-- ============================================================================
-- V12__expand_real_cves.sql: Additional Real NVD CVEs & Python Package Aliases
-- ============================================================================

INSERT INTO cve_package_aliases (package_name, cve_product)
VALUES
    ('requests', 'python-requests'),
    ('python-urllib3', 'urllib3'),
    ('python3-urllib3', 'urllib3'),
    ('python-starlette', 'starlette'),
    ('python3-starlette', 'starlette'),
    ('python-h11', 'h11'),
    ('python3-h11', 'h11')
ON CONFLICT (package_name) DO UPDATE SET cve_product = EXCLUDED.cve_product;

INSERT INTO cves (cve_id, description, cvss_score, severity)
VALUES
    ('CVE-2025-43859', 'HTTP Request Smuggling in Python h11 ChunkedReader due to lenient chunked line terminator parsing', 9.1, 'CRITICAL'),
    ('CVE-2025-62727', 'Starlette quadratic-time HTTP Range header parsing Denial of Service in FileResponse/StaticFiles', 7.5, 'HIGH'),
    ('CVE-2025-66418', 'urllib3 unbounded HTTP decompression chain resource exhaustion Denial of Service', 7.5, 'HIGH'),
    ('CVE-2024-37891', 'urllib3 Proxy-Authorization header not stripped across cross-origin redirects when proxy is unset', 4.4, 'MEDIUM')
ON CONFLICT (cve_id) DO UPDATE SET
    description = EXCLUDED.description,
    cvss_score = EXCLUDED.cvss_score,
    severity = EXCLUDED.severity;

INSERT INTO cve_affected_ranges (cve_id, product, version_start, version_start_including, version_end, version_end_including, fixed_version)
VALUES
    ('CVE-2025-43859', 'h11', '0.1.0', true, '0.16.0', false, '0.16.0'),
    ('CVE-2025-62727', 'starlette', '0.39.0', true, '0.49.1', false, '0.49.1'),
    ('CVE-2025-66418', 'urllib3', '1.24.0', true, '2.6.0', false, '2.6.0'),
    ('CVE-2024-37891', 'urllib3', '2.0.0', true, '2.2.2', false, '2.2.2'),
    ('CVE-2024-37891', 'urllib3', '1.26.0', true, '1.26.19', false, '1.26.19')
ON CONFLICT (cve_id, product, version_start, version_end) DO NOTHING;
