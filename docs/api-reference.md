# CloudSec Monitor API Reference

- **Version:** `1.1.0`
- **Description:** Cloud Security Monitoring System with Incident Management Assistance
- **Server:** `http://localhost:8080` (Local development)
- **OpenAPI Spec:** [openapi.json](openapi.json)

| Method | Path | Required Role / Auth | Summary / Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/agents` | ADMIN, ANALYST, VIEWER | listAgents |
| `POST` | `/api/agents/heartbeat` | Agent Key (X-Agent-Key) | heartbeat |
| `POST` | `/api/agents/register` | Agent Key (X-Agent-Key) | register |
| `GET` | `/api/alerts` | ADMIN, ANALYST, VIEWER | getAlerts |
| `GET` | `/api/alerts/stats` | ADMIN, ANALYST, VIEWER | getAlertStats |
| `GET` | `/api/alerts/{id}` | ADMIN, ANALYST, VIEWER | getAlertById |
| `POST` | `/api/alerts/{id}/resolve` | ADMIN, ANALYST | resolveAlert |
| `GET` | `/api/assets` | ADMIN, ANALYST, VIEWER | getAssets |
| `POST` | `/api/assets` | ADMIN | createAsset |
| `GET` | `/api/assets/code/{code}` | ADMIN, ANALYST, VIEWER | getAssetByCode |
| `GET` | `/api/assets/stats` | ADMIN, ANALYST, VIEWER | getAssetStats |
| `GET` | `/api/assets/{id}` | ADMIN, ANALYST, VIEWER | getAssetById |
| `PATCH` | `/api/assets/{id}` | ADMIN | updateAsset |
| `DELETE` | `/api/assets/{id}` | ADMIN | deleteAsset |
| `GET` | `/api/assets/{id}/packages` | ADMIN, ANALYST, VIEWER | getAssetPackages |
| `POST` | `/api/assets/{id}/packages` | Agent Key (X-Agent-Key) | syncPackages |
| `POST` | `/api/auth/change-password` | Authenticated | changePassword |
| `POST` | `/api/auth/login` | Public (no auth) | login |
| `POST` | `/api/auth/logout` | Public (no auth) | logout |
| `GET` | `/api/auth/me` | Authenticated | getCurrentUser |
| `POST` | `/api/auth/mfa/disable` | Authenticated | disableMfa |
| `POST` | `/api/auth/mfa/enable` | Authenticated | enableMfa |
| `POST` | `/api/auth/mfa/verify` | Public (no auth) | verifyMfa |
| `POST` | `/api/auth/refresh` | Public (no auth) | refresh |
| `POST` | `/api/auth/reset-password` | Public (no auth) | resetPassword |
| `POST` | `/api/auth/signup` | Public (no auth) | signup |
| `GET` | `/api/blocklist` | ADMIN, ANALYST, VIEWER | getActiveBlocklist |
| `POST` | `/api/blocklist` | ADMIN | manualBlock |
| `GET` | `/api/blocklist/allowlist` | ADMIN, ANALYST, VIEWER | getAllowlist |
| `POST` | `/api/blocklist/allowlist` | ADMIN | addAllowlist |
| `DELETE` | `/api/blocklist/allowlist/{id}` | ADMIN | removeAllowlist |
| `DELETE` | `/api/blocklist/{ip}` | ADMIN | unblockIp |
| `GET` | `/api/dashboard/at-risk` | Authenticated (ANY) | getAtRisk |
| `GET` | `/api/dashboard/feed` | Authenticated (ANY) | getFeed |
| `GET` | `/api/dashboard/insights` | Authenticated (ANY) | getInsights |
| `GET` | `/api/dashboard/overview` | Authenticated (ANY) | getUnifiedOverview |
| `GET` | `/api/dashboard/summary` | Authenticated (ANY) | getSummary_1 |
| `GET` | `/api/dashboard/trends` | Authenticated (ANY) | getTrends |
| `GET` | `/api/dashboard/workload` | Authenticated (ANY) | getWorkload |
| `POST` | `/api/demo/reset` | Sim Key (X-Sim-Key) | resetDemo |
| `GET` | `/api/detection-rules` | ADMIN, ANALYST, VIEWER | getDetectionRules |
| `GET` | `/api/events` | ADMIN, ANALYST, VIEWER | searchEvents |
| `POST` | `/api/events` | Agent Key (X-Agent-Key) | ingestSingle |
| `POST` | `/api/events/bulk` | Agent Key (X-Agent-Key) | ingestBulk |
| `GET` | `/api/events/stats` | ADMIN, ANALYST, VIEWER | getEventStats |
| `GET` | `/api/events/{id}` | ADMIN, ANALYST, VIEWER | getEventById |
| `GET` | `/api/incidents` | Authenticated (ANY) | getIncidents |
| `POST` | `/api/incidents` | ADMIN, ANALYST | createIncident |
| `GET` | `/api/incidents/{id}` | Authenticated (ANY) | getIncidentById |
| `POST` | `/api/incidents/{id}/acknowledge` | ADMIN, ANALYST | acknowledgeIncident |
| `POST` | `/api/incidents/{id}/assign` | ADMIN, ANALYST | assignIncident |
| `POST` | `/api/incidents/{id}/comments` | ADMIN, ANALYST | addComment |
| `POST` | `/api/incidents/{id}/escalate` | ADMIN, ANALYST | escalateIncident |
| `POST` | `/api/incidents/{id}/reopen` | ADMIN, ANALYST | reopenIncident |
| `PATCH` | `/api/incidents/{id}/status` | ADMIN, ANALYST | updateStatus |
| `GET` | `/api/incidents/{id}/timeline` | Authenticated (ANY) | getTimeline |
| `GET` | `/api/incidents/{incidentId}/playbook` | ADMIN, ANALYST, VIEWER | getPlaybookForIncident |
| `POST` | `/api/incidents/{incidentId}/playbook/steps/{stepId}/execute` | ADMIN, ANALYST | executeStep |
| `POST` | `/api/monitoring/collect` | ADMIN, ANALYST | collectNow |
| `GET` | `/api/monitoring/history` | Authenticated (ANY) | history |
| `GET` | `/api/monitoring/latest` | Authenticated (ANY) | latest |
| `GET` | `/api/playbooks` | ADMIN, ANALYST, VIEWER | getAllPlaybooks |
| `GET` | `/api/playbooks/category/{category}` | ADMIN, ANALYST, VIEWER | getPlaybookByCategory |
| `GET` | `/api/reports/incident/{id}/csv` | ADMIN, ANALYST | downloadIncidentCsv |
| `GET` | `/api/reports/incident/{id}/pdf` | ADMIN, ANALYST | downloadIncidentPdf |
| `GET` | `/api/risk/assets/{id}` | ADMIN, ANALYST, VIEWER | getAssetRisk |
| `GET` | `/api/risk/history` | ADMIN, ANALYST, VIEWER | getHistory |
| `GET` | `/api/risk/summary` | ADMIN, ANALYST, VIEWER | getOrganizationSummary |
| `GET` | `/api/risk/users/{id}` | ADMIN, ANALYST | getUserRisk |
| `GET` | `/api/risk/weights` | ADMIN, ANALYST, VIEWER | getWeights |
| `PUT` | `/api/risk/weights` | ADMIN | updateWeights |
| `GET` | `/api/shifts` | ADMIN, ANALYST | getShifts |
| `POST` | `/api/shifts` | ADMIN | createShift |
| `GET` | `/api/shifts/handover` | ADMIN, ANALYST | getHandover |
| `GET` | `/api/shifts/on-now` | Authenticated (ANY) | getOnNow |
| `DELETE` | `/api/shifts/{id}` | ADMIN | deleteShift |
| `POST` | `/api/shifts/{id}/handover` | ADMIN, ANALYST | executeShiftHandover |
| `POST` | `/api/sim/incidents` | Sim Key (X-Sim-Key) | ingestIncident |
| `POST` | `/api/sim/seed` | Sim Key (X-Sim-Key) | seedHistory |
| `GET` | `/api/skills` | Authenticated | getSkills |
| `POST` | `/api/skills` | ADMIN | createSkill |
| `GET` | `/api/sla-policies` | Authenticated (ANY) | getPolicies |
| `PUT` | `/api/sla-policies/{priority}` | ADMIN | updatePolicy |
| `GET` | `/api/teams` | Authenticated | getTeams |
| `POST` | `/api/teams` | ADMIN | createTeam |
| `GET` | `/api/teams/{id}` | Authenticated | getTeamById |
| `PATCH` | `/api/teams/{id}` | ADMIN | updateTeam |
| `GET` | `/api/teams/{id}/members` | Authenticated | getTeamMembers |
| `PUT` | `/api/teams/{id}/members/{userId}` | ADMIN | setTeamMember |
| `DELETE` | `/api/teams/{id}/members/{userId}` | ADMIN | removeTeamMember |
| `POST` | `/api/teams/{teamId}/members` | ADMIN | addTeamMember |
| `GET` | `/api/users` | ADMIN | getUsers |
| `POST` | `/api/users` | ADMIN | createUser |
| `GET` | `/api/users/{id}` | ADMIN or self | getUserById |
| `PATCH` | `/api/users/{id}` | ADMIN | updateUser |
| `PUT` | `/api/users/{id}/skills` | ADMIN | updateUserSkills |
| `GET` | `/api/vulnerabilities` | ADMIN, ANALYST, VIEWER | getFindings |
| `POST` | `/api/vulnerabilities/scan` | ADMIN, ANALYST | runScan |
| `GET` | `/api/vulnerabilities/summary` | ADMIN, ANALYST, VIEWER | getSummary |
