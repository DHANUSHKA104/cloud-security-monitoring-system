#!/usr/bin/env python3
"""
SentinelCore SIEM - Clean Demo State Reset Utility
==================================================
Clears synthetic SIEM demo events, alerts, sequence trackers, vulnerability
findings, active test blocklist entries, and SIEM-generated incidents so
demos always run cleanly from a known baseline.
"""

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
UPDATE users SET active = true WHERE email IN ('admin@cloudsec.local', 'dhanushka1042007@gmail.com', 'alice.analyst@cloudsec.local', 'bob.analyst@cloudsec.local', 'ravi.kumar@cloudsec.local');
"""

def reset_db():
    env = os.environ.copy()
    if "PGPASSWORD" not in env:
        env_path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), ".env")
        if os.path.exists(env_path):
            with open(env_path, "r", encoding="utf-8") as f:
                for line in f:
                    if line.startswith("DB_PASSWORD="):
                        env["PGPASSWORD"] = line.split("=", 1)[1].strip()
    cmd = [PSQL, "-h", "127.0.0.1", "-U", "cloudsec", "-d", "cloudsec", "-c", SQL_RESET]
    res = subprocess.run(cmd, env=env, capture_output=True, text=True)
    if res.returncode != 0:
        print("[!] Reset failed:", res.stderr)
        sys.exit(1)
    print("[+] Demo database reset cleanly.")

if __name__ == "__main__":
    reset_db()
