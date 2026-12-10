# CloudSec Monitor (Cloud Security Monitoring System)

**Project Version:** 1.1.0  
**License:** MIT  

[![Java](https://img.shields.io/badge/Java-17-orange.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.4-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-18.3.1-blue.svg)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.9.3-blue.svg)](https://www.typescriptlang.org/)
[![Vite](https://img.shields.io/badge/Vite-5.4.21-purple.svg)](https://vitejs.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue.svg)](https://www.postgresql.org/)
[![FastAPI](https://img.shields.io/badge/FastAPI-0.161.1-teal.svg)](https://fastapi.tiangolo.com/)

---

> **NVD Attribution**: This product uses data from the NVD API but is not endorsed or certified by the NVD.
>
> **Static Reference Baseline & Simulated Telemetry**: The 168-hour `baseline_event_stats` table (`V7`) is a **static reference baseline** used for anomaly Z-score calculations. Synthetic events sent by `demo_attack.py` and `simulate_syslog.py` are tagged `source=SIMULATED` and visibly badged `SIMULATED` in Log Explorer and Alert Workbench; `python scripts/reset_demo.py --purge-simulated` removes only simulated records.
>
> **Real Linux Host Path**: See [docs/real-host-runbook.md](docs/real-host-runbook.md) to run `agent.py` against `/var/log/auth.log` and `dpkg-query` on Ubuntu 22.04 (WSL2 or Docker) so telemetry and CVEs come from a real host without the `SIMULATED` tag.

---

## 1. Installed Runtime & Library Versions

Verified directly against project configuration and environment (`npm ls --depth=0`, `analytics/.venv/Scripts/pip.exe list`, `backend/pom.xml`):

- **Backend (Java / Spring):** Java `17`, Spring Boot `3.2.4`, Flyway `10.10.0`, JJWT `0.12.5`, springdoc-openapi `2.5.0`, OpenPDF `1.3.40`, OSHI `6.6.5`
- **Frontend (React / Vite):** React `18.3.1`, React DOM `18.3.1`, TypeScript `5.9.3`, Vite `5.4.21`, Recharts `2.15.4`, TanStack React Query `5.104.5`, React Router DOM `6.30.6`, Axios `1.20.0`, Zustand `4.5.7`, Tailwind CSS `4.3.3`, Vitest `1.6.1`
- **Analytics Service (Python):** Python `3.11.9`, FastAPI `0.161.1`, NumPy `1.26.4`, Pydantic `2.14.1`, Uvicorn `0.29.0`, Psycopg `3.1.18`, Pytest `9.1.1`
- **Database:** PostgreSQL `16`

---

## 2. Architecture Overview

```text
+-----------------------------------------------------------------------------------+
|                                 CLIENT TIER                                       |
|                  React 18 + TypeScript + Vite SPA (:5173)                         |
+------------------------------------------+----------------------------------------+
                                           | HTTP / REST (JWT Bearer + HttpOnly Refresh)
                                           v
+-----------------------------------------------------------------------------------+
|                                APPLICATION TIER                                   |
|               Spring Boot 3.2.4 REST API & Security Engine (:8080)                |
|  - IpBlocklistFilter -> JwtAuthFilter -> RBAC (ADMIN > ANALYST > VIEWER)          |
|  - DetectionRuleEngine (Threshold + Sequence) -> AlertService -> PlaybookService  |
|  - SmartRoutingService (100-pt) & SlaEscalationScheduler (25% / 75% tiers)        |
|  - RiskScoringService (0-100 Org Threat Index) & OSHI SystemMonitoringService     |
+----------------------+------------------------------------+-----------------------+
                       |                                    |
          Internal REST| (2s timeout, fallback)  PostgreSQL | (Flyway V1-V11)
                       v                                    v
+-------------------------------+   +-----------------------------------------------+
|         ANALYTICS TIER        |   |                 DATABASE TIER                 |
|    FastAPI (:8000) + NumPy    |   |              PostgreSQL 16 (:5432)            |
+---------------+---------------+   +-----------------------------------------------+
                | SELECT (analytics_ro)                     ^
                +-------------------------------------------+
```

---

## 3. 13-Module Map

| # | Module | Backend Files (`backend/src/main/java/com/cloudsec/monitor/`) | Frontend Page / Components (`frontend/src/`) | Flyway Migration |
| :-: | :--- | :--- | :--- | :--- |
| 1 | Auth, MFA & RBAC | `auth/`, `security/`, `config/SecurityConfig.java` | `pages/Login.tsx`, `pages/SignUp.tsx`, `contexts/AuthContext/` | `V1__init.sql` |
| 2 | Users, Teams, Skills & Shifts | `user/`, `team/`, `shift/` | `pages/Users.tsx`, `pages/Profile.tsx`, `features/user-management/` | `V1__init.sql`, `V2__reference_data.sql`, `V10__seed_24h_shifts.sql` |
| 3 | Executive Dashboard & Insights | `dashboard/` | `pages/Dashboard.tsx`, `features/dashboard/` | `V1`, `V3`, `V6`, `V7` |
| 4 | Incident Management & Smart Routing | `incident/` | `pages/Incidents.tsx`, `pages/IncidentDetails.tsx`, `features/incidents/` | `V1__init.sql`, `V2__reference_data.sql` |
| 5 | SLA Policies & Escalation | `incident/SlaPolicyService.java`, `incident/SlaEscalationScheduler.java` | `pages/Workflows.tsx`, `pages/KnowledgeBase.tsx` | `V1__init.sql`, `V2__reference_data.sql` |
| 6 | Cloud Asset Inventory & Packages | `asset/`, `agent/` | `pages/Assets.tsx`, `features/assets/` | `V4__asset_inventory.sql`, `V6__unified_siem_engine.sql` |
| 7 | Guided Response Playbooks | `playbook/` | `features/playbooks/`, `pages/Workflows.tsx` | `V5__response_playbooks.sql` |
| 8 | SIEM Log Ingestion & Correlation | `event/`, `detection/` | `pages/LogExplorer.tsx`, `pages/AlertWorkbench.tsx` | `V6__unified_siem_engine.sql`, `V11__add_alert_source.sql` |
| 9 | Quarantine Blocklist & Allowlist | `blocklist/` | `pages/Blocklist.tsx` | `V6__unified_siem_engine.sql`, `V8__audit_fixes_and_cves.sql` |
| 10 | Vulnerability & CVE Matching | `vulnerability/` | `pages/Vulnerabilities.tsx` | `V6__unified_siem_engine.sql`, `V7__seed_reference.sql`, `V8__audit_fixes_and_cves.sql` |
| 11 | Risk Scoring Engine | `risk/` | `pages/RiskScoring.tsx` (`/risk`) | `V6__unified_siem_engine.sql`, `V7__seed_reference.sql` |
| 12 | Host Resource Telemetry (OSHI) | `monitoring/` | `pages/Dashboard.tsx` (Host Telemetry chart) | `V9__system_metrics.sql` |
| 13 | Forensic Reports (OpenPDF/CSV) & OpenAPI | `report/`, `config/OpenApiConfig.java` | `pages/IncidentDetails.tsx` (Dossier & CSV buttons) | N/A (reads `incidents`, `incident_events`) |

See [docs/api-reference.md](docs/api-reference.md) and [docs/openapi.json](docs/openapi.json) for the exported API specification (`CloudSec Monitor API` / Swagger UI at `http://localhost:8080/swagger-ui.html`).

---

## 4. Setup & Running Locally

### Step 1: Environment & Databases
```bash
cp .env.example .env
cd frontend && cp .env.example .env && cd ..
```
Create isolated databases in PostgreSQL 16:
```sql
CREATE DATABASE cloudsec;
CREATE DATABASE cloudsec_test;
CREATE DATABASE cloudsec_verify;
```

### Step 2: Run Services
- **Backend (:8080):** `cd backend && mvn spring-boot:run` (or `java -jar target/cloudsec-monitor-backend-1.1.0.jar`)
- **Frontend (:5173):** `cd frontend && npm install && npm run dev`
- **Analytics (:8000):** `cd analytics && .venv\Scripts\uvicorn app.main:app --port 8000`
- **Unified Unified Demo Runner:** `python start-demo.py` (or `python demo_attack.py`)

### Step 3: Clean Sample Data & Load Real Team Data
1. Preview what sample rows would be removed (dry-run by default):
   ```bash
   python scripts/clean_to_real.py
   ```
2. Back up with `pg_dump` and clean sample/demo rows while keeping reference tables (`cves`, `detection_rules`, `playbooks`, `sla_policies`, `risk_config`, `skills`, `baseline_event_stats`):
   ```bash
   python scripts/clean_to_real.py --apply
   ```
3. Fill in `templates/real_team.csv` and import real analysts/teams/shifts (reports any 24h UTC shift gaps):
   ```bash
   python scripts/load_real_team.py --csv templates/real_team.csv
   ```
4. To remove only simulated telemetry (`source = 'SIMULATED'`) later:
   ```bash
   python scripts/reset_demo.py --purge-simulated
   ```

---

## 5. Verification & Preflight

Run the isolated preflight gate against a fresh `cloudsec_verify` database (never touches working `cloudsec`):
```bash
python scripts/preflight.py
```
Outputs are written to [docs/preflight-report.md](docs/preflight-report.md).

Docker Compose configuration (`docker-compose.yml`): `docker` CLI was not installed on the verification Windows host, so `docker compose config` / `docker compose up` were not executed here.

---

## 6. Honest Limitations

1. **Application-layer quarantine only:** `IpBlocklistFilter` enforces `403 IP_BLOCKED` at the HTTP/Spring filter layer; no OS firewall (`iptables` / AWS Security Groups) mutation occurs.
2. **Windows agent mode & package inventory:** `agent.py` runs `dpkg-query` only on Linux hosts (`Ubuntu`/`Debian`); on Windows hosts it tails `./logs/auth.log` and skips native OS package discovery unless `--demo-packages` is explicitly passed.
3. **Static reference baseline & CVE seed count:** `baseline_event_stats` (`168` hourly rows) is seeded reference data rather than rolling dynamically per customer environment, and `cves` contains `10` seeded CVE records (`15` affected package ranges). Patched Ubuntu backport strings can still be flagged as `POTENTIALLY_VULNERABLE` depending on epoch/backport versioning.
4. **In-sequence simulator & demo keys:** `demo_attack.py` and `simulate_syslog.py` generate `SIMULATED` events for pipeline verification rather than live network intrusion.
5. **Docker Compose runtime:** Not executed on this workstation because Docker Desktop/Engine CLI is not installed.
