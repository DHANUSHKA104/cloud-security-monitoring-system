#!/usr/bin/env python3
"""
CloudSec Monitor - Clean Sample/Demo Data to Real-Only Baseline
===============================================================
Dry-run by default. Pass --apply (requires interactive typing CONFIRM) to:
1. Create a timestamped pg_dump backup in ./backups/
2. Remove sample/demo runtime & seed rows (non-admin sample users, sample shifts/teams,
   sample assets/packages/CVEs findings, incidents, alerts, events, blocklist, risk history)
3. Preserve all real reference tables (sla_policies, skills, playbooks, playbook_steps,
   detection_rules, risk_config, cves, cve_affected_ranges, cve_package_aliases,
   baseline_event_stats, ip_allowlist).
4. Print row counts before and after.
"""

import argparse
import json
import os
import subprocess
import sys
from datetime import datetime, timezone

PSQL = r"C:\projects\pgsql\bin\psql.exe"
PG_DUMP = r"C:\projects\pgsql\bin\pg_dump.exe"

COUNT_TABLES = [
    "users",
    "teams",
    "team_members",
    "user_skills",
    "shifts",
    "assets",
    "asset_packages",
    "agents",
    "vulnerability_findings",
    "incidents",
    "incident_events",
    "incident_playbook_executions",
    "alerts",
    "alert_evidence",
    "security_events",
    "sequence_tracking_instances",
    "ip_blocklist",
    "risk_score_history",
    "system_metrics",
    "sla_policies",
    "skills",
    "playbooks",
    "playbook_steps",
    "detection_rules",
    "risk_config",
    "cves",
    "cve_affected_ranges",
    "cve_package_aliases",
    "baseline_event_stats",
    "ip_allowlist",
]

REFERENCE_TABLES = {
    "sla_policies",
    "skills",
    "playbooks",
    "playbook_steps",
    "detection_rules",
    "risk_config",
    "cves",
    "cve_affected_ranges",
    "cve_package_aliases",
    "baseline_event_stats",
    "ip_allowlist",
}


def load_env(project_root):
    vals = {}
    env_path = os.path.join(project_root, ".env")
    if os.path.exists(env_path):
        with open(env_path, "r", encoding="utf-8") as f:
            for line in f:
                s = line.strip()
                if s and not s.startswith("#") and "=" in s:
                    k, v = s.split("=", 1)
                    vals[k.strip()] = v.strip().strip('"').strip("'")
    return vals


def run_psql(sql, db_name, db_user, pg_env):
    cmd = [
        PSQL, "-h", "127.0.0.1", "-U", db_user, "-d", db_name,
        "-X", "-q", "-t", "-A", "-v", "ON_ERROR_STOP=1", "-c", sql
    ]
    res = subprocess.run(cmd, env=pg_env, capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"psql failed: {res.stderr.strip()}")
    return res.stdout.strip()


def fetch_counts(db_name, db_user, pg_env):
    unions = " UNION ALL ".join(
        f"SELECT '{t}' AS tbl, count(*)::bigint AS cnt FROM {t}" for t in COUNT_TABLES
    )
    out = run_psql(f"SELECT json_object_agg(tbl, cnt) FROM ({unions}) q;", db_name, db_user, pg_env)
    return json.loads(out) if out else {}


def build_clean_sql(admin_email):
    escaped = admin_email.replace("'", "''")
    return f"""
BEGIN;
DELETE FROM alert_evidence;
DELETE FROM alerts;
DELETE FROM sequence_tracking_instances;
DELETE FROM security_events;
DELETE FROM ip_blocklist;
DELETE FROM vulnerability_findings;
DELETE FROM asset_packages;
DELETE FROM agents;
DELETE FROM risk_score_history;
DELETE FROM system_metrics;
DELETE FROM incident_playbook_executions;
DELETE FROM incident_events;
DELETE FROM incidents;
DELETE FROM assets;
DELETE FROM refresh_tokens WHERE user_id IN (
    SELECT id FROM users WHERE LOWER(email) <> LOWER('{escaped}')
);
DELETE FROM shifts WHERE user_id IN (
    SELECT id FROM users WHERE LOWER(email) <> LOWER('{escaped}')
);
DELETE FROM user_skills WHERE user_id IN (
    SELECT id FROM users WHERE LOWER(email) <> LOWER('{escaped}')
);
DELETE FROM team_members WHERE user_id IN (
    SELECT id FROM users WHERE LOWER(email) <> LOWER('{escaped}')
);
UPDATE ip_allowlist SET created_by = NULL WHERE created_by IN (
    SELECT id FROM users WHERE LOWER(email) <> LOWER('{escaped}')
);
DELETE FROM teams WHERE id NOT IN (SELECT DISTINCT team_id FROM team_members);
DELETE FROM users WHERE LOWER(email) <> LOWER('{escaped}');
COMMIT;
"""


def main():
    project_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    dot_env = load_env(project_root)

    parser = argparse.ArgumentParser(description="Clean sample/demo records to a real-only baseline")
    parser.add_argument("--apply", action="store_true", help="Actually apply cleanup after CONFIRM and pg_dump backup")
    parser.add_argument("--admin-email", default=dot_env.get("SIM_ADMIN_EMAIL", "admin@cloudsec.local"),
                        help="Real admin email to preserve")
    parser.add_argument("--db-name", default=dot_env.get("DB_NAME", "cloudsec"), help="PostgreSQL database name")
    parser.add_argument("--db-user", default=dot_env.get("DB_USER", "cloudsec"), help="PostgreSQL username")
    args = parser.parse_args()

    pg_env = os.environ.copy()
    if "PGPASSWORD" not in pg_env and dot_env.get("DB_PASSWORD"):
        pg_env["PGPASSWORD"] = dot_env["DB_PASSWORD"]

    escaped_admin = args.admin_email.replace("'", "''")
    kept_admins = run_psql(
        f"SELECT count(*) FROM users WHERE LOWER(email) = LOWER('{escaped_admin}');",
        args.db_name, args.db_user, pg_env
    )
    if kept_admins == "0":
        print(f"[!] Preserved admin '{args.admin_email}' does not exist in users table. Aborting to prevent lockout.")
        sys.exit(1)

    before = fetch_counts(args.db_name, args.db_user, pg_env)

    print(f"Target DB: {args.db_name} | Preserved Admin: {args.admin_email} | Mode: {'APPLY' if args.apply else 'DRY-RUN'}")
    print("-" * 72)
    print(f"{'Table':<30} {'Type':<12} {'Current Rows':>12} {'Action'}")
    print("-" * 72)
    for tbl in COUNT_TABLES:
        kind = "REFERENCE" if tbl in REFERENCE_TABLES else "SAMPLE/RT"
        action = "KEEP" if tbl in REFERENCE_TABLES else ("KEEP ADMIN ONLY" if tbl == "users" else "CLEAR")
        print(f"{tbl:<30} {kind:<12} {before.get(tbl, 0):>12} {action}")
    print("-" * 72)

    if not args.apply:
        print("\n[DRY-RUN] No rows were modified. Pass --apply to take a pg_dump backup and execute cleanup.")
        return

    confirm = input("\nType CONFIRM to create a pg_dump backup and delete all non-reference/sample rows: ").strip()
    if confirm != "CONFIRM":
        print("[!] Confirmation failed (expected 'CONFIRM'). Aborted cleanly.")
        sys.exit(1)

    backup_dir = os.path.join(project_root, "backups")
    os.makedirs(backup_dir, exist_ok=True)
    ts = datetime.now(timezone.utc).strftime("%Y%m%d_%H%M%SZ")
    backup_file = os.path.join(backup_dir, f"{args.db_name}_pre_clean_{ts}.sql")

    print(f"[*] Creating pg_dump backup at {backup_file}...")
    dump_cmd = [PG_DUMP, "-h", "127.0.0.1", "-U", args.db_user, "-d", args.db_name, "-f", backup_file]
    dump_res = subprocess.run(dump_cmd, env=pg_env, capture_output=True, text=True)
    if dump_res.returncode != 0:
        print("[!] pg_dump failed:", dump_res.stderr.strip())
        sys.exit(1)
    print("[+] Backup complete.")

    print("[*] Applying cleanup transaction...")
    run_psql(build_clean_sql(args.admin_email), args.db_name, args.db_user, pg_env)
    after = fetch_counts(args.db_name, args.db_user, pg_env)

    print("\nRow counts BEFORE vs AFTER:")
    print("-" * 64)
    print(f"{'Table':<30} {'Before':>12} {'After':>12}")
    print("-" * 64)
    for tbl in COUNT_TABLES:
        print(f"{tbl:<30} {before.get(tbl, 0):>12} {after.get(tbl, 0):>12}")
    print("-" * 64)
    print("[+] Clean-to-real complete.")


if __name__ == "__main__":
    main()
