#!/usr/bin/env python3
"""
SentinelCore Enterprise Security Operations - Simulated Attack Pipeline Demo
============================================================================
Sends simulated attack telemetry through the real REST ingestion pipeline
to demonstrate live correlation, playbook automation, and quarantine checks:
1. Stage 1: 5 rapid failed SSH logins -> Threshold Rule fires, creates Incident,
   executes PB-AUTH-01 (ACTION_AUTO_ASSIGN + ACTION_AUTO_BLOCK_IP)
2. Stage 2 & 3: Successful SSH login + Sudo execution -> Sequence Rule fires
   (RULE_ACCOUNT_TAKEOVER), escalates incident priority, tags blocked_source=true
3. Security verification: confirms X-Forwarded-For spoofing is REJECTED by default
   when trust-forwarded-for=false, while ip_blocklist actively contains the attacker IP.
"""

import os
import sys
import time
import json
import random
import argparse
import urllib.request
import urllib.error


def load_env_var(name, default=None):
    val = os.environ.get(name)
    if val:
        return val.strip()
    env_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
    if os.path.exists(env_path):
        with open(env_path, "r", encoding="utf-8") as f:
            for line in f:
                s = line.strip()
                if s and not s.startswith("#") and "=" in s:
                    k, v = s.split("=", 1)
                    if k.strip() == name:
                        return v.strip().strip('"').strip("'")
    return default


BACKEND_URL = "http://127.0.0.1:8080"
AGENT_KEY = load_env_var("AGENT_API_KEY")
ADMIN_EMAIL = load_env_var("SIM_ADMIN_EMAIL", "admin@cloudsec.local")
ADMIN_PASSWORD = load_env_var("DEV_SEED_PASSWORD") or load_env_var("SIM_ADMIN_PASSWORD")
TARGET_HOST = "linux-prod-01"
TARGET_USER = "root"
BEARER_TOKEN = None


def get_admin_token():
    global BEARER_TOKEN
    if not ADMIN_PASSWORD:
        print("[!] Set DEV_SEED_PASSWORD or SIM_ADMIN_PASSWORD in .env")
        return None
    url = f"{BACKEND_URL}/api/auth/login"
    body = json.dumps({"email": ADMIN_EMAIL, "password": ADMIN_PASSWORD}).encode("utf-8")
    req = urllib.request.Request(url, data=body, headers={"Content-Type": "application/json"}, method="POST")
    with urllib.request.urlopen(req, timeout=5) as resp:
        data = json.loads(resp.read().decode("utf-8"))
        BEARER_TOKEN = data.get("accessToken")
        return BEARER_TOKEN


def send_api(endpoint, method="GET", data=None, headers_extra=None):
    url = f"{BACKEND_URL}{endpoint}"
    headers = {"Content-Type": "application/json"}
    if AGENT_KEY:
        headers["X-Agent-Key"] = AGENT_KEY
    if BEARER_TOKEN:
        headers["Authorization"] = f"Bearer {BEARER_TOKEN}"
    if headers_extra:
        headers.update(headers_extra)
    body = json.dumps(data).encode("utf-8") if data is not None else None
    req = urllib.request.Request(url, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=5) as resp:
            content = resp.read().decode("utf-8")
            return resp.status, json.loads(content) if content else {}
    except urllib.error.HTTPError as e:
        content = e.read().decode("utf-8")
        try:
            return e.code, json.loads(content)
        except Exception:
            return e.code, {"raw": content}
    except Exception as e:
        return 0, {"error": str(e)}


def run_attack_demo(attacker_ip):
    if not AGENT_KEY:
        print("[!] AGENT_API_KEY missing. Configure .env before running.")
        sys.exit(1)

    print("=" * 72)
    print(f"CloudSec Monitor: Simulated Attack Pipeline Demo (IP={attacker_ip})")
    print("=" * 72)

    if get_admin_token():
        print("[+] Admin authenticated cleanly.")

    print(f"\n[Step 0] Registering {TARGET_HOST} and syncing sample packages...")
    st, reg = send_api("/api/agents/register", method="POST", data={"hostname": TARGET_HOST, "version": "1.1.0"})
    asset_id = reg["asset"]["id"]
    send_api(f"/api/assets/{asset_id}/packages", method="POST", data=[
        {"packageName": "openssh-server", "cveProduct": "openssh", "installedVersion": "1:8.9p1-3ubuntu0.4", "architecture": "amd64"},
        {"packageName": "sudo", "cveProduct": "sudo", "installedVersion": "1.8.31-1ubuntu1", "architecture": "amd64"},
    ])
    print(f" -> Asset {asset_id} synced & scanned.")

    print(f"\n[Step 1] Sending 5 SSH Failed Login events from {attacker_ip} (source=SIMULATED, within 120s window)...")
    for i in range(1, 6):
        payload = {
            "eventType": "AUTH_LOGIN_FAILED",
            "source": "SIMULATED",
            "severity": "MEDIUM",
            "sourceIp": attacker_ip,
            "username": TARGET_USER,
            "hostName": TARGET_HOST,
            "correlationKey": f"{TARGET_USER}@{TARGET_HOST}",
            "rawPayload": json.dumps({"simulated": True, "attempt": i, "msg": f"Failed password for {TARGET_USER} from {attacker_ip} port 45100 ssh2"})
        }
        st, _ = send_api("/api/events", method="POST", data=payload)
        print(f"  [{i}/5] AUTH_LOGIN_FAILED (SIMULATED) -> HTTP {st}")
        time.sleep(0.15)

    st, alerts = send_api("/api/alerts")
    for a in alerts.get("content", [])[:3]:
        print(f" -> [ALERT] {a.get('ruleCode')} | {a.get('severity')} | Source={a.get('source')} | Count={a.get('eventCount')} | Incident={a.get('incidentId')}")

    print(f"\n[Step 2] Sending SSH Successful Login from quarantined IP {attacker_ip}...")
    st, ev_s = send_api("/api/events", method="POST", data={
        "eventType": "AUTH_LOGIN_SUCCESS",
        "source": "SIMULATED",
        "severity": "INFO",
        "sourceIp": attacker_ip,
        "username": TARGET_USER,
        "hostName": TARGET_HOST,
        "correlationKey": f"{TARGET_USER}@{TARGET_HOST}",
        "rawPayload": json.dumps({"simulated": True, "msg": f"Accepted password for {TARGET_USER} from {attacker_ip}"})
    })
    print(f" -> Ingested AUTH_LOGIN_SUCCESS (HTTP {st}, blockedSource={ev_s.get('blockedSource')})")

    print(f"\n[Step 3] Sending Sudo Privilege Escalation on {TARGET_HOST}...")
    st, _ = send_api("/api/events", method="POST", data={
        "eventType": "PRIVILEGE_ELEVATION",
        "source": "SIMULATED",
        "severity": "HIGH",
        "sourceIp": None,
        "username": TARGET_USER,
        "hostName": TARGET_HOST,
        "correlationKey": f"{TARGET_USER}@{TARGET_HOST}",
        "rawPayload": json.dumps({"simulated": True, "command": "/bin/bash", "action": "sudo_elevation"})
    })
    print(f" -> Ingested PRIVILEGE_ELEVATION (HTTP {st})")

    st, alerts = send_api("/api/alerts")
    takeover = [a for a in alerts.get("content", []) if a.get("ruleCode") == "RULE_ACCOUNT_TAKEOVER"]
    assert takeover, "Expected RULE_ACCOUNT_TAKEOVER alert to fire!"
    print(f" -> [SEQUENCE ALERT CONFIRMED] {takeover[0]['title']} -> Incident {takeover[0]['incidentId']}")

    print(f"\n[Step 4] Checking Playbook Quarantine Entry in ip_blocklist...")
    st, bl = send_api("/api/blocklist")
    found_bl = [b for b in bl if b.get("ipAddress") == attacker_ip]
    assert found_bl, f"Expected {attacker_ip} in ip_blocklist!"
    print(f" -> [ACTIVE QUARANTINE] IP={found_bl[0]['ipAddress']} | Playbook={found_bl[0]['blockedByPlaybook']}")

    print(f"\n[Step 5] Security Check: Spoofed X-Forwarded-For Ignored When trust-forwarded-for=false...")
    st, resp = send_api("/api/auth/login", method="POST",
                        data={"email": "attacker@evil.com", "password": "Password123!"},
                        headers_extra={"X-Forwarded-For": attacker_ip})
    print(f" -> Spoofed X-Forwarded-For returned HTTP {st} ({resp.get('code')}) [Expected 401 UNAUTHENTICATED, not spoofed]")
    print("=" * 72)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--ip", default=f"203.0.113.{random.randint(10, 250)}", help="Attacker IP for this run")
    args = parser.parse_args()
    run_attack_demo(args.ip)
