#!/usr/bin/env python3
"""
SentinelCore Enterprise Security Operations - Endpoint Tracking Agent
=====================================================================
Features:
- Tail-a-file mode: monitors /var/log/auth.log on Linux/WSL or a local file
  (default: ./logs/auth.log on Windows). Windows Security Event Log & dpkg-query
  are not executed natively on Windows.
- Log rotation & truncation detection using (st_dev, st_ino) + byte offset.
- Deterministic UUIDv5 event ID generation: uuid5(ns, host:dev:ino:offset).
- Persistent offline spooling queue (spool.jsonl) with atomic rewrites on 2xx
  and dead-letter quarantine (dead_letter.jsonl) on 4xx payloads.
- Package inventory discovery via `dpkg-query -W -f='${db:Status-Status}\\t${Package}\\t${Version}\\t${Architecture}\\n'`.
- Authentication via X-Agent-Key (from AGENT_API_KEY env var, .env file, or --key).
"""

import os
import sys
import time
import json
import uuid
import re
import socket
import platform
import subprocess
import argparse
from datetime import datetime, timezone
import urllib.request
import urllib.error

UUID_NAMESPACE = uuid.UUID('6ba7b810-9dad-11d1-80b4-00c04fd430c8')

SSH_FAILED_REGEX = re.compile(r"Failed (?:password|publickey) for (?:invalid user )?([a-zA-Z0-9_\-\.]+) from ([0-9a-fA-F\:\.]+) port \d+")
SSH_SUCCESS_REGEX = re.compile(r"Accepted (?:password|publickey) for ([a-zA-Z0-9_\-\.]+) from ([0-9a-fA-F\:\.]+) port \d+")
SUDO_REGEX = re.compile(r"sudo:\s+([a-zA-Z0-9_\-\.]+)\s+:.*COMMAND=(.*)")


def load_dotenv_key(key_name, default=None):
    val = os.environ.get(key_name)
    if val:
        return val.strip()
    env_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
    if os.path.exists(env_path):
        with open(env_path, "r", encoding="utf-8") as f:
            for line in f:
                s = line.strip()
                if s and not s.startswith("#") and "=" in s:
                    k, v = s.split("=", 1)
                    if k.strip() == key_name:
                        return v.strip().strip('"').strip("'")
    return default


class SentinelAgent:
    def __init__(self, backend_url="http://127.0.0.1:8080", agent_key=None,
                 log_path=None, hostname=None, spool_dir="agent_spool",
                 include_demo_packages=False, source_override="LINUX_AUTH_LOG"):
        self.backend_url = backend_url.rstrip("/")
        self.agent_key = agent_key or load_dotenv_key("AGENT_API_KEY")
        if not self.agent_key:
            raise RuntimeError("AGENT_API_KEY must be set via --key, environment variable, or .env")

        self.hostname = hostname or socket.gethostname()
        self.include_demo_packages = include_demo_packages
        self.default_source = (source_override or "LINUX_AUTH_LOG").strip().upper()
        self.spool_dir = spool_dir
        os.makedirs(self.spool_dir, exist_ok=True)
        self.spool_file = os.path.join(self.spool_dir, "spool.jsonl")
        self.dead_letter_file = os.path.join(self.spool_dir, "dead_letter.jsonl")
        self.state_file = os.path.join(self.spool_dir, "offset.json")

        if log_path:
            self.log_path = log_path
        elif platform.system() == "Linux" and os.path.exists("/var/log/auth.log"):
            self.log_path = "/var/log/auth.log"
        else:
            # Default safe tail-a-file mode (cross-OS compatible)
            self.log_path = os.path.join(os.getcwd(), "logs", "auth.log")
            os.makedirs(os.path.dirname(self.log_path), exist_ok=True)
            if not os.path.exists(self.log_path):
                with open(self.log_path, "a", encoding="utf-8") as f:
                    f.write(f"# SentinelCore Tail File Initialized at {datetime.now(timezone.utc).isoformat()}\n")

        self.asset_id = None
        self.last_heartbeat = 0
        self.file_pos = 0
        self.file_dev = 0
        self.file_ino = 0
        self.load_state()

    def load_state(self):
        if os.path.exists(self.state_file):
            try:
                with open(self.state_file, "r", encoding="utf-8") as f:
                    state = json.load(f)
                    self.file_pos = int(state.get("file_pos", 0))
                    self.file_dev = int(state.get("file_dev", 0))
                    self.file_ino = int(state.get("file_ino", 0))
                    self.asset_id = state.get("asset_id")
            except Exception:
                self.file_pos = 0

    def save_state(self):
        tmp_state = self.state_file + ".tmp"
        try:
            with open(tmp_state, "w", encoding="utf-8") as f:
                json.dump({
                    "file_pos": self.file_pos,
                    "file_dev": self.file_dev,
                    "file_ino": self.file_ino,
                    "asset_id": self.asset_id
                }, f)
            os.replace(tmp_state, self.state_file)
        except Exception as e:
            print(f"[!] Failed to persist offset state: {e}")

    def send_request(self, endpoint, method="GET", data=None):
        url = f"{self.backend_url}{endpoint}"
        headers = {
            "Content-Type": "application/json",
            "X-Agent-Key": self.agent_key
        }
        body = json.dumps(data).encode("utf-8") if data is not None else None
        req = urllib.request.Request(url, data=body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=5) as response:
                resp_body = response.read().decode("utf-8")
                return response.status, json.loads(resp_body) if resp_body else {}
        except urllib.error.HTTPError as e:
            resp_body = e.read().decode("utf-8")
            return e.code, {"error": resp_body}
        except Exception as e:
            return 0, {"error": str(e)}

    def register(self):
        print(f"[*] Registering agent for host {self.hostname} with backend {self.backend_url}...")
        status, resp = self.send_request("/api/agents/register", method="POST", data={
            "hostname": self.hostname,
            "version": "1.1.0"
        })
        if status in (200, 201):
            if "asset" in resp and resp["asset"]:
                self.asset_id = resp["asset"]["id"]
            elif "assetId" in resp:
                self.asset_id = resp.get("assetId")
            print(f"[+] Agent registered successfully. Asset ID: {self.asset_id}")
            self.save_state()
            return True
        else:
            print(f"[!] Agent registration failed: status {status}, response: {resp}")
            return False

    def heartbeat(self):
        now = time.time()
        if now - self.last_heartbeat >= 15:
            status, _ = self.send_request("/api/agents/heartbeat", method="POST", data={"hostname": self.hostname})
            if status in (200, 201):
                self.last_heartbeat = now

    def discover_packages(self):
        packages = []
        if platform.system() == "Linux":
            try:
                out = subprocess.check_output(
                    ["dpkg-query", "-W", "-f=${db:Status-Status}\t${Package}\t${Version}\t${Architecture}\n"],
                    stderr=subprocess.DEVNULL
                )
                for line in out.decode("utf-8", errors="ignore").splitlines():
                    parts = line.strip().split("\t")
                    if len(parts) >= 4 and parts[0] == "installed":
                        packages.append({
                            "packageName": parts[1],
                            "installedVersion": parts[2],
                            "architecture": parts[3]
                        })
            except Exception as e:
                print(f"[!] dpkg-query unavailable on this host: {e}")
        else:
            # Cross-OS real package inventory via Python stdlib importlib.metadata
            try:
                import importlib.metadata as importlib_metadata
                arch = (platform.machine() or "amd64").lower()
                alias_map = {
                    "requests": "python-requests",
                    "urllib3": "urllib3",
                    "starlette": "starlette",
                    "h11": "h11",
                }
                seen = set()
                for dist in importlib_metadata.distributions():
                    name = (dist.metadata.get("Name") or "").strip()
                    ver = (dist.version or "").strip()
                    if not name or not ver:
                        continue
                    key = (name.lower(), ver)
                    if key in seen:
                        continue
                    seen.add(key)
                    pkg_entry = {
                        "packageName": name.lower(),
                        "installedVersion": ver,
                        "architecture": arch,
                    }
                    if name.lower() in alias_map:
                        pkg_entry["cveProduct"] = alias_map[name.lower()]
                    packages.append(pkg_entry)
                print(f"[+] Discovered {len(packages)} real installed Python runtime packages on {platform.system()}.")
            except Exception as e:
                print(f"[!] Local Python package discovery error on {platform.system()}: {e}")

        if self.include_demo_packages:
            packages.extend([
                {"packageName": "openssh-server", "cveProduct": "openssh", "installedVersion": "1:8.9p1-3ubuntu0.4", "architecture": "amd64"},
                {"packageName": "sudo", "cveProduct": "sudo", "installedVersion": "1.8.31-1ubuntu1", "architecture": "amd64"},
                {"packageName": "libssl3", "cveProduct": "openssl", "installedVersion": "3.0.1-0ubuntu1", "architecture": "amd64"}
            ])
        return packages

    def sync_packages(self):
        if not self.asset_id:
            return
        packages = self.discover_packages()
        if not packages:
            return
        print(f"[*] Syncing {len(packages)} packages for asset {self.asset_id}...")
        status, resp = self.send_request(f"/api/assets/{self.asset_id}/packages", method="POST", data=packages)
        if status == 200:
            print(f"[+] Package inventory synchronized ({resp.get('syncedPackages')} packages).")

    def generate_event_id(self, dev, ino, offset):
        seed = f"{self.hostname}:{dev}:{ino}:{offset}"
        return str(uuid.uuid5(UUID_NAMESPACE, seed))

    def parse_log_line(self, line, dev, ino, offset):
        line = line.strip()
        if not line or line.startswith("#"):
            return None

        source = "SIMULATED" if line.startswith("[SIMULATED]") else self.default_source
        now_iso = datetime.now(timezone.utc).isoformat()
        event_id = self.generate_event_id(dev, ino, offset)

        m_failed = SSH_FAILED_REGEX.search(line)
        if m_failed:
            username, source_ip = m_failed.group(1), m_failed.group(2)
            return {
                "id": event_id,
                "eventType": "AUTH_LOGIN_FAILED",
                "source": source,
                "severity": "MEDIUM",
                "sourceIp": source_ip,
                "username": username,
                "hostName": self.hostname,
                "correlationKey": f"{username}@{self.hostname}",
                "eventTimestamp": now_iso,
                "rawPayload": json.dumps({"raw_line": line, "action": "failed_ssh_login"})
            }

        m_success = SSH_SUCCESS_REGEX.search(line)
        if m_success:
            username, source_ip = m_success.group(1), m_success.group(2)
            return {
                "id": event_id,
                "eventType": "AUTH_LOGIN_SUCCESS",
                "source": source,
                "severity": "INFO",
                "sourceIp": source_ip,
                "username": username,
                "hostName": self.hostname,
                "correlationKey": f"{username}@{self.hostname}",
                "eventTimestamp": now_iso,
                "rawPayload": json.dumps({"raw_line": line, "action": "successful_ssh_login"})
            }

        m_sudo = SUDO_REGEX.search(line)
        if m_sudo:
            username, command = m_sudo.group(1), m_sudo.group(2).strip()
            return {
                "id": event_id,
                "eventType": "PRIVILEGE_ELEVATION",
                "source": source,
                "severity": "HIGH",
                "sourceIp": None,
                "username": username,
                "hostName": self.hostname,
                "correlationKey": f"{username}@{self.hostname}",
                "eventTimestamp": now_iso,
                "rawPayload": json.dumps({"raw_line": line, "command": command, "action": "sudo_elevation"})
            }

        return None

    def append_spool_events(self, events):
        if not events:
            return
        with open(self.spool_file, "a", encoding="utf-8") as f:
            for ev in events:
                f.write(json.dumps(ev) + "\n")
            f.flush()
            os.fsync(f.fileno())

    def flush_spool(self):
        if not os.path.exists(self.spool_file):
            return

        with open(self.spool_file, "r", encoding="utf-8") as f:
            lines = f.readlines()

        if not lines:
            return

        slice_lines = lines[:500]
        batch = []
        valid_lines = []
        malformed_lines = []
        for line in slice_lines:
            try:
                batch.append(json.loads(line.strip()))
                valid_lines.append(line)
            except Exception:
                malformed_lines.append(line)

        if malformed_lines:
            with open(self.dead_letter_file, "a", encoding="utf-8") as dlf:
                dlf.writelines(malformed_lines)

        if not batch:
            remaining = lines[len(slice_lines):]
            tmp_spool = self.spool_file + ".tmp"
            with open(tmp_spool, "w", encoding="utf-8") as f:
                f.writelines(remaining)
            os.replace(tmp_spool, self.spool_file)
            return

        status, resp = self.send_request("/api/events/bulk", method="POST", data=batch)
        if status in (200, 201):
            remaining = lines[len(slice_lines):]
            tmp_spool = self.spool_file + ".tmp"
            with open(tmp_spool, "w", encoding="utf-8") as f:
                f.writelines(remaining)
            os.replace(tmp_spool, self.spool_file)
            print(f"[+] Flushed {len(batch)} events to SIEM backend.")
        elif 400 <= status < 500:
            with open(self.dead_letter_file, "a", encoding="utf-8") as dlf:
                dlf.writelines(valid_lines)
            remaining = lines[len(slice_lines):]
            tmp_spool = self.spool_file + ".tmp"
            with open(tmp_spool, "w", encoding="utf-8") as f:
                f.writelines(remaining)
            os.replace(tmp_spool, self.spool_file)
            print(f"[!] 4xx error ({status}) on batch flush -> moved {len(valid_lines)} events to dead_letter.jsonl.")
        else:
            print(f"[!] Backend unreachable / {status}. Preserving {len(lines)} event(s) in spool.jsonl.")

    def run(self):
        print(f"[*] Starting SentinelCore Agent tracking on {self.log_path}...")
        self.register()
        self.sync_packages()

        while True:
            try:
                self.heartbeat()

                if os.path.exists(self.log_path):
                    st = os.stat(self.log_path)
                    # Detect log rotation (device/inode change) or truncation
                    if (self.file_ino != 0 and (st.st_dev != self.file_dev or st.st_ino != self.file_ino)) or st.st_size < self.file_pos:
                        print("[*] Log rotation or truncation detected -> resetting file offset to 0.")
                        self.file_pos = 0

                    self.file_dev = st.st_dev
                    self.file_ino = st.st_ino

                    if st.st_size > self.file_pos:
                        with open(self.log_path, "rb") as f:
                            f.seek(self.file_pos)
                            raw_bytes = f.read()
                            new_offset = f.tell()

                        text = raw_bytes.decode("utf-8", errors="ignore")
                        parsed_events = []
                        curr_offset = self.file_pos
                        for line in text.splitlines(keepends=True):
                            ev = self.parse_log_line(line, self.file_dev, self.file_ino, curr_offset)
                            if ev:
                                parsed_events.append(ev)
                            curr_offset += len(line.encode("utf-8"))

                        # Persist offset state ONLY AFTER durably spooling events
                        self.append_spool_events(parsed_events)
                        self.file_pos = new_offset
                        self.save_state()

                self.flush_spool()
                time.sleep(1.5)
            except KeyboardInterrupt:
                print("\n[*] Agent stopped by user.")
                break
            except Exception as e:
                print(f"[!] Agent loop error: {e}")
                time.sleep(3)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="CloudSec Monitor Tracking Agent")
    parser.add_argument("--url", default="http://127.0.0.1:8080", help="SIEM Backend URL")
    parser.add_argument("--key", default=None, help="X-Agent-Key secret (defaults to AGENT_API_KEY env/.env)")
    parser.add_argument("--log", default=None, help="Path to log file to tail")
    parser.add_argument("--host", default=None, help="Custom hostname identity")
    parser.add_argument("--source", default="LINUX_AUTH_LOG", help="Event source tag (default: LINUX_AUTH_LOG)")
    parser.add_argument("--demo-packages", action="store_true", help="Include sample Ubuntu packages on non-Linux hosts for demo")
    args = parser.parse_args()

    agent = SentinelAgent(
        backend_url=args.url,
        agent_key=args.key,
        log_path=args.log,
        hostname=args.host,
        include_demo_packages=args.demo_packages,
        source_override=args.source,
    )
    agent.run()
