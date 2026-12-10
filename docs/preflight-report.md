# CloudSec Monitor Preflight Report

- **Target Database:** `cloudsec_verify` (isolated; working `cloudsec` untouched)
- **Overall Result:** PASSED (All runnable checks verified; `docker` CLI unavailable on Windows workstation)

| Check | Status | Details / Timing | Exit Code |
| :--- | :--- | :--- | :---: |
| Recreate isolated DB (`cloudsec_verify`) | PASS | Fresh Flyway schema `V1`–`V11` verified | 0 |
| Agent log parser & spool unit tests (`pytest tests/test_agent_parser.py`) | PASS | `7 passed in 0.34s` (3.66s total) | 0 |
| Analytics microservice tests (`analytics/.venv/Scripts/pytest.exe`) | PASS | `9 passed in 10.45s` (10.95s total) | 0 |
| Backend unit, consistency, RBAC, robustness & integration tests (`mvn test`) | PASS | `130 tests, 0 failures, 0 errors, 0 skipped` (191.95s) | 0 |
| Backend package build (`mvn -q package -DskipTests`) | PASS | Built `cloudsec-monitor-backend-1.1.0.jar` (36.31s) | 0 |
| Frontend TypeScript check (`npx tsc --noEmit`) | PASS | Zero compiler errors (post-final-edit re-run) | 0 |
| Frontend unit tests (`npx vitest run`) | PASS | `3 files, 11 tests passed` (11.84s, post-final-edit re-run) | 0 |
| Frontend production build (`npm run build`) | PASS | `2546 modules transformed`, built in `54.57s` | 0 |
| Frontend dependency audit (`npm audit --omit=dev --json`) | REPORT | `2 high` (`follow-redirects` fixable; `react-router` requires breaking v7 major) | 0 |
| Docker Compose config check (`docker compose config`) | SKIPPED | `docker` CLI not installed on this Windows host | N/A |
| OpenAPI spec export & `docs/api-reference.md` | PASS | Exported `83 paths` (`CloudSec Monitor API`) | 0 |
| Edge CDP browser smoke (`node scripts/browser_smoke.cjs`) | PASS | `ADMIN`, `ANALYST`, `VIEWER` routes, titles, footer, value hygiene, polling & 401 refresh | 0 |
| Real-data cleanup dry-run (`python scripts/clean_to_real.py --db-name cloudsec_verify`) | PASS | Verified before-counts (`REFERENCE` kept, `SAMPLE/RT` listed) | 0 |

## Key Evidence Snippets

### Backend Surefire Summary (`cloudsec_verify`)
```text
Tests run: 130, Failures: 0, Errors: 0, Skipped: 0 (across 27 test classes)
```

### Python Agent & Analytics Tests
```text
tests/test_agent_parser.py: 7 passed in 0.34s
analytics/tests/test_analytics.py: 9 passed in 10.45s
```

### Frontend Vitest, Build & Audit
```text
Test Files  3 passed (3)
     Tests  11 passed (11)
vite v5.4.21 building for production... built in 54.57s

High/Critical production findings: 2
- follow-redirects (high): fixAvailable=True
- react-router (high): fixAvailable={'name': 'react-router-dom', 'version': '7.18.7', 'isSemVerMajor': True}
```

### Edge CDP Browser Smoke
```text
[PASS] ADMIN: all routes, headers, footer, value hygiene & lifecycle checks passed.
[PASS] ANALYST: all routes, headers, footer, value hygiene & lifecycle checks passed.
[PASS] VIEWER: all routes, headers, footer, value hygiene & lifecycle checks passed.
[+] Browser smoke verification passed for ADMIN, ANALYST, and VIEWER.
```
