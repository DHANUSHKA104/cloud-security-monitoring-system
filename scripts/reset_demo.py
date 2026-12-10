#!/usr/bin/env python3
"""
CloudSec Monitor - Demo & Simulated Data Reset Utility
======================================================
Default mode clears synthetic demo/test runtime tables to reset the demo baseline.
Use --purge-simulated to remove ONLY records tagged SIMULATED while preserving real
agent telemetry, real assets, and real user incidents.
"""

import argparse
import os
import subprocess
import sys

PSQL = r"C:\projects\pgsql\bin\psql.exe"

SQL_RESET = """
DELETE FROM alert_evidence;
DELETE FROM alerts;
DELETE FROM sequence_tracking_instances;
DELETE FROM ip_blocklist;
DELETE FROM vulnerability_findings;
DELETE FROM asset_packages;
DELETE FROM risk_score_history;
DELETE FROM security_events;
DELETE FROM incident_playbook_executions WHERE incident_id IN (
    SELECT id FROM incidents WHERE title LIKE '[SIEM Alert]%' OR code LIKE 'INC-2026-9%'
);
DELETE FROM incident_events WHERE incident_id IN (
    SELECT id FROM incidents WHERE title LIKE '[SIEM Alert]%' OR code LIKE 'INC-2026-9%'
);
DELETE FROM incidents WHERE title LIKE '[SIEM Alert]%' OR code LIKE 'INC-2026-9%';
UPDATE users SET active = true WHERE email IN ('admin@cloudsec.local', 'dhanushka1042007@gmail.com');
"""

SQL_PURGE_SIMULATED = """
DELETE FROM alert_evidence WHERE alert_id IN (SELECT id FROM alerts WHERE source = 'SIMULATED')
   OR event_id IN (SELECT id FROM security_events WHERE source = 'SIMULATED');
DELETE FROM incident_playbook_executions WHERE incident_id IN (
    SELECT incident_id FROM alerts WHERE source = 'SIMULATED' AND incident_id IS NOT NULL
);
DELETE FROM incident_events WHERE incident_id IN (
    SELECT incident_id FROM alerts WHERE source = 'SIMULATED' AND incident_id IS NOT NULL
);
DELETE FROM incidents WHERE id IN (
    SELECT DISTINCT incident_id FROM alerts WHERE source = 'SIMULATED' AND incident_id IS NOT NULL
)
AND NOT EXISTS (
    SELECT 1 FROM alerts a2 WHERE a2.incident_id = incidents.id AND a2.source <> 'SIMULATED'
);
DELETE FROM alerts WHERE source = 'SIMULATED';
DELETE FROM security_events WHERE source = 'SIMULATED';
DELETE FROM sequence_tracking_instances WHERE state::text ILIKE '%SIMULATED%';
"""


def load_db_password():
    if os.environ.get("PGPASSWORD"):
        return os.environ["PGPASSWORD"]
    env_path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), ".env")
    if os.path.exists(env_path):
        with open(env_path, "r", encoding="utf-8") as f:
            for line in f:
                s = line.strip()
                if s.startswith("DB_PASSWORD="):
                    return s.split("=", 1)[1].strip().strip('"').strip("'")
    return ""


def reset_db(db_name="cloudsec", purge_simulated=False):
    env = os.environ.copy()
    pwd = load_db_password()
    if pwd:
        env["PGPASSWORD"] = pwd
    sql = SQL_PURGE_SIMULATED if purge_simulated else SQL_RESET
    cmd = [PSQL, "-h", "127.0.0.1", "-U", "cloudsec", "-d", db_name, "-v", "ON_ERROR_STOP=1", "-c", sql]
    res = subprocess.run(cmd, env=env, capture_output=True, text=True)
    if res.returncode != 0:
        print("[!] Reset failed:", res.stderr)
        sys.exit(1)
    mode = "Purged SIMULATED records" if purge_simulated else "Full demo baseline reset"
    print(f"[+] {mode} cleanly on database '{db_name}'.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="CloudSec Monitor reset / purge utility")
    parser.add_argument("--purge-simulated", action="store_true",
                        help="Remove ONLY source=SIMULATED events/alerts and linked simulated incidents")
    parser.add_argument("--db-name", default="cloudsec", help="Target PostgreSQL database name")
    args = parser.parse_args()
    reset_db(db_name=args.db_name, purge_simulated=args.purge_simulated)
