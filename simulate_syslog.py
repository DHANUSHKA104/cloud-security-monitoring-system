#!/usr/bin/env python3
"""
CloudSec Monitor - Background Simulated Syslog Telemetry Generator
Generates simulated authentication & system telemetry into logs/auth.log tagged [SIMULATED]
"""

import os
import time
import random
from datetime import datetime, timezone

LOG_DIR = os.path.join(os.getcwd(), "logs")
LOG_FILE = os.path.join(LOG_DIR, "auth.log")

USERS = ["dev-alice", "dev-bob", "svc-deployer", "sysadmin-ops", "analyst-charlie"]
IPS = ["192.168.1.10", "192.168.1.15", "10.0.0.50", "172.16.10.4"]

def ensure_log_dir():
    os.makedirs(LOG_DIR, exist_ok=True)
    if not os.path.exists(LOG_FILE):
        with open(LOG_FILE, "a") as f:
            f.write(f"# CloudSec Monitor Simulated Log Stream Started\n")

def generate_entry():
    now_str = datetime.now(timezone.utc).strftime("%b %d %H:%M:%S")
    user = random.choice(USERS)
    ip = random.choice(IPS)
    port = random.randint(30000, 60000)

    event_type = random.choices(["SUCCESS", "SESSION", "FAILED", "CRON"], weights=[0.6, 0.25, 0.1, 0.05])[0]

    if event_type == "SUCCESS":
        return f"[SIMULATED] {now_str} linux-prod-01 sshd[{random.randint(1000, 9999)}]: Accepted publickey for {user} from {ip} port {port} ssh2\n"
    elif event_type == "SESSION":
        return f"[SIMULATED] {now_str} linux-prod-01 systemd-logind[{random.randint(1000, 9999)}]: New session c{random.randint(1, 100)} of user {user}.\n"
    elif event_type == "CRON":
        return f"[SIMULATED] {now_str} linux-prod-01 CRON[{random.randint(1000, 9999)}]: pam_unix(cron:session): session opened for user root by (uid=0)\n"
    else:
        return f"[SIMULATED] {now_str} linux-prod-01 sshd[{random.randint(1000, 9999)}]: Failed password for invalid user visitor from {ip} port {port} ssh2\n"

def run_simulation(count=20, interval=1.0):
    ensure_log_dir()
    print(f"[*] Simulating {count} syslog lines into {LOG_FILE}...")
    for i in range(count):
        entry = generate_entry()
        with open(LOG_FILE, "a") as f:
            f.write(entry)
        time.sleep(interval)
    print("[+] Syslog simulation complete.")

if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("--count", type=int, default=30)
    parser.add_argument("--interval", type=float, default=0.5)
    args = parser.parse_args()
    run_simulation(count=args.count, interval=args.interval)
