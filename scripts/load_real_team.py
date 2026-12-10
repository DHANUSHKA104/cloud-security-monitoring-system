#!/usr/bin/env python3
"""
CloudSec Monitor - Real Team, Teams, Skills & Shifts Importer
=============================================================
Imports rows from templates/real_team.csv (or --csv <path>) into PostgreSQL:
  CSV columns: full_name,email,role,team,skills,shift_start_utc,shift_end_utc
And checks 24-hour UTC analyst shift coverage, printing any uncovered hours.
"""

import argparse
import csv
import getpass
import os
import subprocess
import sys
import uuid
from datetime import datetime, timedelta, timezone

import bcrypt

PSQL = r"C:\projects\pgsql\bin\psql.exe"
VALID_ROLES = {"ADMIN", "ANALYST", "VIEWER"}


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


def parse_hhmm(value):
    s = value.strip()
    if s == "24:00":
        return 24 * 60
    parts = s.split(":")
    if len(parts) != 2:
        raise ValueError(f"Invalid UTC time '{value}', expected HH:MM")
    h, m = int(parts[0]), int(parts[1])
    if not (0 <= h <= 23 and 0 <= m <= 59):
        raise ValueError(f"Out of range UTC time '{value}'")
    return h * 60 + m


def covered_hours_for_shift(start_min, end_min):
    hours = set()
    duration = end_min - start_min
    if duration <= 0:
        duration += 24 * 60
    for offset_min in range(0, duration, 60):
        hour = ((start_min + offset_min) // 60) % 24
        hours.add(hour)
    return hours


def run_psql(sql, db_name, db_user, pg_env):
    cmd = [
        PSQL, "-h", "127.0.0.1", "-U", db_user, "-d", db_name,
        "-X", "-q", "-t", "-A", "-v", "ON_ERROR_STOP=1", "-c", sql
    ]
    res = subprocess.run(cmd, env=pg_env, capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"psql failed: {res.stderr.strip()}")
    return res.stdout.strip()


def sql_str(val):
    return "'" + str(val).replace("'", "''") + "'"


def main():
    project_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    dot_env = load_env(project_root)

    parser = argparse.ArgumentParser(description="Import real team CSV and report 24h UTC coverage gaps")
    parser.add_argument("--csv", default=os.path.join(project_root, "templates", "real_team.csv"),
                        help="Path to team CSV file")
    parser.add_argument("--days", type=int, default=7, help="Number of days ahead to schedule daily shifts")
    parser.add_argument("--password-env", default="REAL_TEAM_INIT_PASSWORD",
                        help="Environment variable containing initial password for newly created accounts")
    parser.add_argument("--db-name", default=dot_env.get("DB_NAME", "cloudsec"))
    parser.add_argument("--db-user", default=dot_env.get("DB_USER", "cloudsec"))
    args = parser.parse_args()

    if not os.path.exists(args.csv):
        print(f"[!] CSV not found: {args.csv}")
        sys.exit(1)

    rows = []
    with open(args.csv, "r", encoding="utf-8", newline="") as f:
        filtered = (line for line in f if line.strip() and not line.lstrip().startswith("#"))
        reader = csv.DictReader(filtered)
        expected = ["full_name", "email", "role", "team", "skills", "shift_start_utc", "shift_end_utc"]
        if reader.fieldnames != expected:
            print(f"[!] Invalid CSV header: {reader.fieldnames}. Expected: {expected}")
            sys.exit(1)
        for idx, row in enumerate(reader, start=2):
            role = (row["role"] or "").strip().upper()
            if role not in VALID_ROLES:
                print(f"[!] Row {idx}: invalid role '{role}'")
                sys.exit(1)
            start_min = parse_hhmm(row["shift_start_utc"])
            end_min = parse_hhmm(row["shift_end_utc"])
            rows.append({
                "full_name": row["full_name"].strip(),
                "email": row["email"].strip().lower(),
                "role": role,
                "team": (row["team"] or "").strip(),
                "skills": [s.strip() for s in (row["skills"] or "").replace(",", ";").split(";") if s.strip()],
                "start_min": start_min,
                "end_min": end_min,
            })

    if not rows:
        print(f"[i] No team rows present in {args.csv}.")
        print("[!] 24-hour UTC analyst coverage gaps: 00:00..23:00 UTC (24/24 hours uncovered).")
        return

    init_pw = os.environ.get(args.password_env, "").strip()
    if not init_pw:
        init_pw = getpass.getpass("Initial password for newly created users: ").strip()
    if len(init_pw) < 8:
        print("[!] Initial password must be at least 8 characters.")
        sys.exit(1)

    pw_hash = bcrypt.hashpw(init_pw.encode("utf-8"), bcrypt.gensalt(rounds=10)).decode("utf-8")

    pg_env = os.environ.copy()
    if "PGPASSWORD" not in pg_env and dot_env.get("DB_PASSWORD"):
        pg_env["PGPASSWORD"] = dot_env["DB_PASSWORD"]

    today_utc = datetime.now(timezone.utc).replace(hour=0, minute=0, second=0, microsecond=0)
    sql_parts = ["BEGIN;"]

    for r in rows:
        user_id = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"cloudsec-user:{r['email']}"))
        sql_parts.append(
            f"INSERT INTO users (id, full_name, email, password_hash, role, active, mfa_enabled) "
            f"VALUES ({sql_str(user_id)}, {sql_str(r['full_name'])}, {sql_str(r['email'])}, "
            f"{sql_str(pw_hash)}, {sql_str(r['role'])}, true, false) "
            f"ON CONFLICT (email) DO UPDATE SET full_name = EXCLUDED.full_name, role = EXCLUDED.role, active = true;"
        )

        if r["team"]:
            sql_parts.append(
                f"INSERT INTO teams (id, name, description) "
                f"SELECT {sql_str(str(uuid.uuid5(uuid.NAMESPACE_DNS, 'cloudsec-team:' + r['team'])))}, "
                f"{sql_str(r['team'])}, 'Real SOC team' "
                f"WHERE NOT EXISTS (SELECT 1 FROM teams WHERE LOWER(name) = LOWER({sql_str(r['team'])}));"
            )
            sql_parts.append(
                f"INSERT INTO team_members (team_id, user_id, team_role) "
                f"SELECT t.id, u.id, 'MEMBER' FROM teams t, users u "
                f"WHERE LOWER(t.name) = LOWER({sql_str(r['team'])}) AND LOWER(u.email) = LOWER({sql_str(r['email'])}) "
                f"ON CONFLICT (team_id, user_id) DO NOTHING;"
            )

        for sk in r["skills"]:
            sql_parts.append(
                f"INSERT INTO skills (id, name) "
                f"SELECT {sql_str(str(uuid.uuid5(uuid.NAMESPACE_DNS, 'cloudsec-skill:' + sk)))}, {sql_str(sk)} "
                f"WHERE NOT EXISTS (SELECT 1 FROM skills WHERE LOWER(name) = LOWER({sql_str(sk)}));"
            )
            sql_parts.append(
                f"INSERT INTO user_skills (user_id, skill_id, level) "
                f"SELECT u.id, s.id, 2 FROM users u, skills s "
                f"WHERE LOWER(u.email) = LOWER({sql_str(r['email'])}) AND LOWER(s.name) = LOWER({sql_str(sk)}) "
                f"ON CONFLICT (user_id, skill_id) DO NOTHING;"
            )

        for d in range(args.days):
            s_dt = today_utc + timedelta(days=d, minutes=r["start_min"])
            e_dt = today_utc + timedelta(days=d, minutes=r["end_min"])
            if e_dt <= s_dt:
                e_dt += timedelta(days=1)
            sql_parts.append(
                f"INSERT INTO shifts (id, user_id, starts_at, ends_at) "
                f"SELECT {sql_str(str(uuid.uuid4()))}, u.id, {sql_str(s_dt.isoformat())}, {sql_str(e_dt.isoformat())} "
                f"FROM users u WHERE LOWER(u.email) = LOWER({sql_str(r['email'])}) "
                f"AND NOT EXISTS ("
                f"  SELECT 1 FROM shifts sh WHERE sh.user_id = u.id "
                f"  AND sh.starts_at = {sql_str(s_dt.isoformat())} AND sh.ends_at = {sql_str(e_dt.isoformat())}"
                f");"
            )

    sql_parts.append("COMMIT;")
    run_psql("\n".join(sql_parts), args.db_name, args.db_user, pg_env)

    # Compute 24-hour UTC analyst coverage
    covered = set()
    analyst_rows = [r for r in rows if r["role"] == "ANALYST"]
    for r in analyst_rows:
        covered.update(covered_hours_for_shift(r["start_min"], r["end_min"]))
    gaps = [f"{h:02d}:00 UTC" for h in range(24) if h not in covered]

    print(f"[+] Imported/updated {len(rows)} real team member(s) into '{args.db_name}' ({args.days}-day shifts).")
    if gaps:
        print(f"[!] 24-hour UTC analyst coverage gaps ({len(gaps)}/24h uncovered): {', '.join(gaps)}")
    else:
        print("[+] Full 24-hour UTC analyst shift coverage (0/24 hours uncovered).")


if __name__ == "__main__":
    main()
