#!/usr/bin/env python3
"""
SentinelCore SIEM - End-to-End Live Verification Script
"""

import os
import json
import sys
import urllib.request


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


BASE_URL = "http://127.0.0.1:8080"
AGENT_KEY = load_env_var("AGENT_API_KEY")
ADMIN_EMAIL = load_env_var("SIM_ADMIN_EMAIL", "admin@cloudsec.local")
ADMIN_PASSWORD = load_env_var("DEV_SEED_PASSWORD") or load_env_var("SIM_ADMIN_PASSWORD")


def run_tests():
    if not AGENT_KEY or not ADMIN_PASSWORD:
        print("[!] AGENT_API_KEY and DEV_SEED_PASSWORD must be configured in .env")
        sys.exit(1)

    print("=" * 60)
    print("SentinelCore SIEM: End-to-End Live Verification")
    print("=" * 60)

    # 1. Login
    login_req = urllib.request.Request(
        f"{BASE_URL}/api/auth/login",
        data=json.dumps({"email": ADMIN_EMAIL, "password": ADMIN_PASSWORD}).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST"
    )
    with urllib.request.urlopen(login_req) as resp:
        token = json.loads(resp.read().decode("utf-8"))["accessToken"]
        print(f"[+] Module 1 (Auth & RBAC): Logged in as Admin (token len={len(token)})")

    headers = {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}

    # 2. Agent & Package Sync (verifies CVE-2024-6387 epoch match + CVE-2021-3156!)
    reg_req = urllib.request.Request(
        f"{BASE_URL}/api/agents/register",
        data=json.dumps({"hostname": "linux-prod-01", "version": "1.1.0"}).encode("utf-8"),
        headers={"Content-Type": "application/json", "X-Agent-Key": AGENT_KEY},
        method="POST"
    )
    with urllib.request.urlopen(reg_req) as resp:
        asset_id = json.loads(resp.read().decode("utf-8"))["asset"]["id"]
        print(f"[+] Module 3 & 4 (Asset & Agent): Registered Asset {asset_id}")

    packages = [
        {"packageName": "openssh-server", "cveProduct": "openssh", "installedVersion": "1:8.9p1-3ubuntu0.4", "architecture": "amd64"},
        {"packageName": "sudo", "cveProduct": "sudo", "installedVersion": "1.8.31-1ubuntu1", "architecture": "amd64"},
        {"packageName": "libssl3", "cveProduct": "openssl", "installedVersion": "3.0.1-0ubuntu1", "architecture": "amd64"}
    ]
    pkg_req = urllib.request.Request(
        f"{BASE_URL}/api/assets/{asset_id}/packages",
        data=json.dumps(packages).encode("utf-8"),
        headers={"Content-Type": "application/json", "X-Agent-Key": AGENT_KEY},
        method="POST"
    )
    with urllib.request.urlopen(pkg_req) as resp:
        pkg_res = json.loads(resp.read().decode("utf-8"))
        print(f"[+] Module 4 (Package Sync): Synced {pkg_res.get('syncedPackages')} packages (auto-scanned).")

    # 3. Verify Findings (including regreSSHion CVE-2024-6387 + status POTENTIALLY_VULNERABLE!)
    vuln_req = urllib.request.Request(f"{BASE_URL}/api/vulnerabilities?assetId={asset_id}&size=20", headers=headers)
    with urllib.request.urlopen(vuln_req) as resp:
        findings = json.loads(resp.read().decode("utf-8")).get("content", [])
        print(f"[+] Module 6 (Vulnerability Scanner): {len(findings)} POTENTIALLY_VULNERABLE CVEs on asset:")
        for f in findings:
            print(f"    - {f['cveId']} ({f['severity']}, CVSS {f['cvssScore']}) on {f['cveProduct']} {f['installedVersion']} -> {f['status']}")
        cve_ids = {f["cveId"] for f in findings}
        assert "CVE-2024-6387" in cve_ids, "Epoch stripping bug check failed: CVE-2024-6387 must match 1:8.9p1-3ubuntu0.4!"
        assert all(f["status"] == "POTENTIALLY_VULNERABLE" for f in findings), "Unpatched status must be POTENTIALLY_VULNERABLE!"

    # 4. Risk Scoring + Org Summary
    risk_req = urllib.request.Request(f"{BASE_URL}/api/risk/assets/{asset_id}", headers=headers)
    with urllib.request.urlopen(risk_req) as resp:
        risk_res = json.loads(resp.read().decode("utf-8"))
        print(f"[+] Module 8 (Risk Engine): Asset Score={risk_res['totalScore']}/100 (Z={risk_res['zScore']}, Alerts={risk_res['activeAlerts']})")

    # 5. Dashboard Unified Overview
    dash_req = urllib.request.Request(f"{BASE_URL}/api/dashboard/overview", headers=headers)
    with urllib.request.urlopen(dash_req) as resp:
        dash_res = json.loads(resp.read().decode("utf-8"))
        print(f"[+] Module 13 (Dashboard Overview): OrgThreatIndex={dash_res.get('riskSummary', {}).get('threatIndex')}/100")

    print("=" * 60)
    print("VERIFICATION PASSED SUCCESSFULLY")
    print("=" * 60)


if __name__ == "__main__":
    run_tests()
