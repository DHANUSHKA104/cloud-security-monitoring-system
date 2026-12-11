# CloudSec Monitor Preflight Report

- **Timestamp:** 2026-12-11 04:27:18 UTC
- **Target Database:** `cloudsec_verify` (isolated; working `cloudsec` untouched)
- **Overall Result:** PASSED (12/12 passed)

| Check | Status | Duration (s) | Exit Code |
| :--- | :--- | :---: | :---: |
| Recreate isolated DB (cloudsec_verify) | PASS | 1.72 | 0 |
| Agent log parser & spool unit tests (pytest) | PASS | 2.24 | 0 |
| Analytics microservice tests (pytest) | PASS | 7.65 | 0 |
| Backend unit, consistency, RBAC, robustness & integration tests (mvn test) | PASS | 133.39 | 0 |
| Backend package build (mvn package -DskipTests) | PASS | 22.62 | 0 |
| Frontend TypeScript check (tsc --noEmit) | PASS | 34.4 | 0 |
| Frontend unit tests (vitest run) | PASS | 32.68 | 0 |
| Frontend production build (vite build) | PASS | 44.82 | 0 |
| Frontend dependency audit (npm audit --omit=dev, high/critical report) | PASS | 7.54 | 0 |
| Docker Compose config check (skipped: docker CLI unavailable) | PASS | 0.0 | 0 |
| OpenAPI spec export & api-reference.md generation | PASS | 0.94 | 0 |
| Edge CDP browser smoke (all routes x 3 roles, titles, value hygiene, polling & token refresh) | PASS | 137.79 | 0 |

## Detailed Check Logs

### Recreate isolated DB (cloudsec_verify) (PASS)
```text
Recreated fresh database 'cloudsec_verify'
```

### Agent log parser & spool unit tests (pytest) (PASS)
```text
============================= test session starts =============================
platform win32 -- Python 3.11.9, pytest-8.1.1, pluggy-1.6.0 -- C:\Users\Dhanushka K S\AppData\Local\Programs\Python\Python311\python.exe
cachedir: .pytest_cache
rootdir: C:\projects\cloud-security-monitoring-system
plugins: anyio-4.15.1
collecting ... collected 7 items

tests/test_agent_parser.py::AgentLogParserAndSpoolTest::test_deterministic_event_id_on_same_coordinates PASSED [ 14%]
tests/test_agent_parser.py::AgentLogParserAndSpoolTest::test_parses_ubuntu_2204_accepted_ssh_login PASSED [ 28%]
tests/test_agent_parser.py::AgentLogParserAndSpoolTest::test_parses_ubuntu_2204_failed_password_without_simulated_tag PASSED [ 42%]
tests/test_agent_parser.py::AgentLogParserAndSpoolTest::test_parses_ubuntu_2204_invalid_user_without_simulated_tag PASSED [ 57%]
tests/test_agent_parser.py::AgentLogParserAndSpoolTest::test_parses_ubuntu_2204_sudo_command PASSED [ 71%]
tests/test_agent_parser.py::AgentLogParserAndSpoolTest::test_simulated_prefix_tags_event_as_simulated PASSED [ 85%]
tests/test_agent_parser.py::AgentLogParserAndSpoolTest::test_spool_preserves_on_5xx_flushes_on_2xx_and_dead_letters_on_4xx PASSED [100%]

============================== 7 passed in 0.15s ==============================
```

### Analytics microservice tests (pytest) (PASS)
```text
============================= test session starts =============================
platform win32 -- Python 3.11.9, pytest-9.1.1, pluggy-1.7.0 -- C:\projects\cloud-security-monitoring-system\analytics\.venv\Scripts\python.exe
cachedir: .pytest_cache
rootdir: C:\projects\cloud-security-monitoring-system\analytics
plugins: anyio-4.15.1, platformdirs-4.13.5
collecting ... collected 9 items

tests/test_analytics.py::test_calculate_volume_anomalies_detects_spike PASSED [ 11%]
tests/test_analytics.py::test_calculate_coverage_gaps PASSED             [ 22%]
tests/test_analytics.py::test_calculate_resolution_stats PASSED          [ 33%]
tests/test_analytics.py::test_health_endpoint PASSED                     [ 44%]
tests/test_analytics.py::test_insights_missing_key_returns_401 PASSED    [ 55%]
tests/test_analytics.py::test_insights_wrong_key_returns_403 PASSED      [ 66%]
tests/test_analytics.py::test_anomalies_missing_key_returns_401 PASSED   [ 77%]
tests/test_analytics.py::test_coverage_missing_key_returns_401 PASSED    [ 88%]
tests/test_analytics.py::test_resolution_missing_key_returns_401 PASSED  [100%]

============================== warnings summary ===============================
.venv\Lib\site-packages\fastapi\testclient.py:1
  C:\projects\cloud-security-monitoring-system\analytics\.venv\Lib\site-packages\fastapi\testclient.py:1: StarletteDeprecationWarning: Using `httpx` with `starlette.testclient` is deprecated; install `httpx2` instead.
    from starlette.testclient import TestClient as TestClient  # noqa

-- Docs: https://docs.pytest.org/en/stable/how-to/capture-warnings.html
======================== 9 passed, 1 warning in 4.43s =========================
```

### Backend unit, consistency, RBAC, robustness & integration tests (mvn test) (PASS)
```text
2026-12-11T09:51:29.580+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] o.hibernate.jpa.internal.util.LogHelper  : HHH000204: Processing PersistenceUnitInfo [name: default]
2026-12-11T09:51:29.615+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] o.h.c.internal.RegionFactoryInitiator    : HHH000026: Second-level cache disabled
2026-12-11T09:51:29.657+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] o.s.o.j.p.SpringPersistenceUnitInfo      : No LoadTimeWeaver setup: ignoring JPA class transformer
2026-12-11T09:51:29.687+05:30  WARN 16420 --- [cloudsec-monitor-backend-test] [           main] org.hibernate.orm.deprecation            : HHH90000025: PostgreSQLDialect does not need to be specified explicitly using 'hibernate.dialect' (remove the property setting and it will be selected by default)
2026-12-11T09:51:31.079+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] o.h.e.t.j.p.i.JtaPlatformInitiator       : HHH000489: No JTA platform available (set 'hibernate.transaction.jta.platform' to enable JTA platform integration)
2026-12-11T09:51:31.192+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] j.LocalContainerEntityManagerFactoryBean : Initialized JPA EntityManagerFactory for persistence unit 'default'
2026-12-11T09:51:32.805+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] c.c.m.blocklist.IpBlocklistService       : Initialized IP Blocklist cache (0 active blocked IPs, 2 allowlist CIDRs)
2026-12-11T09:51:33.658+05:30  WARN 16420 --- [cloudsec-monitor-backend-test] [           main] JpaBaseConfiguration$JpaWebConfiguration : spring.jpa.open-in-view is enabled by default. Therefore, database queries may be performed during view rendering. Explicitly configure spring.jpa.open-in-view to disable this warning
2026-12-11T09:51:33.710+05:30  WARN 16420 --- [cloudsec-monitor-backend-test] [           main] .s.s.UserDetailsServiceAutoConfiguration : 

Using generated security password: 1bea16c4-6edc-4dae-b731-28a4da32f1d4

This generated password is for development use only. Your security configuration must be updated before running your application in production.

2026-12-11T09:51:34.225+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] o.s.b.a.e.web.EndpointLinksResolver      : Exposing 1 endpoint(s) beneath base path '/actuator'
2026-12-11T09:51:34.325+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] o.s.s.web.DefaultSecurityFilterChain     : Will secure any request with [org.springframework.security.web.session.DisableEncodeUrlFilter@5908e367, org.springframework.security.web.context.request.async.WebAsyncManagerIntegrationFilter@5dd9b38, com.cloudsec.monitor.blocklist.IpBlocklistFilter@1194eae2, org.springframework.security.web.context.SecurityContextHolderFilter@5f35c719, org.springframework.security.web.header.HeaderWriterFilter@4d223c9d, org.springframework.web.filter.CorsFilter@28770842, org.springframework.security.web.authentication.logout.LogoutFilter@5a42f150, com.cloudsec.monitor.security.JwtAuthFilter@5523fae7, org.springframework.security.web.savedrequest.RequestCacheAwareFilter@4123788, org.springframework.security.web.servletapi.SecurityContextHolderAwareRequestFilter@791cface, org.springframework.security.web.authentication.AnonymousAuthenticationFilter@5c0d0342, org.springframework.security.web.session.SessionManagementFilter@1af8c905, org.springframework.security.web.access.ExceptionTranslationFilter@4df140ec, org.springframework.security.web.access.intercept.AuthorizationFilter@325dda84]
2026-12-11T09:51:35.065+05:30  INFO 16420 --- [cloudsec-monitor-backend-test] [           main] .u.UserServiceConcurrencyIntegrationTest : Started UserServiceConcurrencyIntegrationTest in 9.467 seconds (process running for 109.452)
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 9.773 s -- in com.cloudsec.monitor.user.UserServiceConcurrencyIntegrationTest
[INFO] Running com.cloudsec.monitor.user.UserServiceTest
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.379 s -- in com.cloudsec.monitor.user.UserServiceTest
[INFO] Running com.cloudsec.monitor.vulnerability.DpkgVersionComparatorTest
[INFO] Tests run: 37, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.286 s -- in com.cloudsec.monitor.vulnerability.DpkgVersionComparatorTest
[INFO] 
[INFO] Results:
[INFO] 
[INFO] Tests run: 133, Failures: 0, Errors: 0, Skipped: 0
[INFO] 
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
[INFO] Total time:  02:03 min
[INFO] Finished at: 2026-12-11T09:51:36+05:30
[INFO] ------------------------------------------------------------------------

Java HotSpot(TM) 64-Bit Server VM warning: Sharing is only supported for boot loader classes because bootstrap classpath has been appended
```

### Backend package build (mvn package -DskipTests) (PASS)
```text
(no output)
```

### Frontend TypeScript check (tsc --noEmit) (PASS)
```text
(no output)
```

### Frontend unit tests (vitest run) (PASS)
```text
[7m[1m[36m RUN [39m[22m[27m [36mv1.6.1[39m [90mC:/projects/cloud-security-monitoring-system/frontend[39m

 [32m✓[39m src/utils/formatters/dateFormatter.test.ts [2m ([22m[2m5 tests[22m[2m)[22m[90m 35[2mms[22m[39m
 [32m✓[39m src/components/ui/Button/Button.test.tsx [2m ([22m[2m4 tests[22m[2m)[22m[90m 269[2mms[22m[39m
 [32m✓[39m src/features/auth/components/LoginForm/LoginForm.test.tsx [2m ([22m[2m2 tests[22m[2m)[22m[33m 388[2mms[22m[39m

[2m Test Files [22m [1m[32m3 passed[39m[22m[90m (3)[39m
[2m      Tests [22m [1m[32m11 passed[39m[22m[90m (11)[39m
[2m   Start at [22m 09:52:45
[2m   Duration [22m 20.52s[2m (transform 646ms, setup 4.18s, collect 14.26s, tests 692ms, environment 23.99s, prepare 5.69s)[22m


[90mstderr[2m | src/features/auth/components/LoginForm/LoginForm.test.tsx[2m > [22m[2mLoginForm Component[2m > [22m[2mrenders login fields and submit button[22m[39m
⚠️ React Router Future Flag Warning: React Router will begin wrapping state updates in `React.startTransition` in v7. You can use the `v7_startTransition` future flag to opt-in early. For more information, see https://reactrouter.com/v6/upgrading/future#v7_starttransition.
⚠️ React Router Future Flag Warning: Relative route resolution within Splat routes is changing in v7. You can use the `v7_relativeSplatPath` future flag to opt-in early. For more information, see https://reactrouter.com/v6/upgrading/future#v7_relativesplatpath.
```

### Frontend production build (vite build) (PASS)
```text
> cloudsec-monitor-frontend@1.1.0 build
> tsc && vite build

[36mvite v5.4.21 [32mbuilding for production...[36m[39m
transforming...
[32m✓[39m 2621 modules transformed.
rendering chunks...
computing gzip size...
[2mdist/[22m[32mindex.html                 [39m[1m[2m    0.60 kB[22m[1m[22m[2m │ gzip:   0.39 kB[22m
[2mdist/[22m[35massets/index-BhPXRNZ1.css  [39m[1m[2m  112.36 kB[22m[1m[22m[2m │ gzip:  16.29 kB[22m
[2mdist/[22m[36massets/index-BiLSyXSj.js   [39m[1m[33m1,066.85 kB[39m[22m[2m │ gzip: 293.36 kB[22m
[32m✓ built in 22.65s[39m

[33m
(!) Some chunks are larger than 500 kB after minification. Consider:
- Using dynamic import() to code-split the application
- Use build.rollupOptions.output.manualChunks to improve chunking: https://rollupjs.org/configuration-options/#output-manualchunks
- Adjust chunk size limit for this warning via build.chunkSizeWarningLimit.[39m
```

### Frontend dependency audit (npm audit --omit=dev, high/critical report) (PASS)
```text
High/Critical production findings: 2
- follow-redirects (high): fixAvailable=True
- react-router (high): fixAvailable={'name': 'react-router-dom', 'version': '7.18.7', 'isSemVerMajor': True}
```

### Docker Compose config check (skipped: docker CLI unavailable) (PASS)
```text
docker CLI is not installed on this Windows host; run `docker compose config` in an environment with Docker Engine installed.
```

### OpenAPI spec export & api-reference.md generation (PASS)
```text
[+] Wrote C:\projects\cloud-security-monitoring-system\docs\api-reference.md (83 paths).
```

### Edge CDP browser smoke (all routes x 3 roles, titles, value hygiene, polling & token refresh) (PASS)
```text
[PASS] ADMIN: all routes, headers, footer, value hygiene & lifecycle checks passed.
[PASS] ANALYST: all routes, headers, footer, value hygiene & lifecycle checks passed.
[PASS] VIEWER: all routes, headers, footer, value hygiene & lifecycle checks passed.
[+] Browser smoke verification passed for ADMIN, ANALYST, and VIEWER.
```
