# Real Linux Host Agent Runbook (Ubuntu 22.04 / WSL2 / Docker)

This runbook connects `agent.py` to a genuine Linux host's `/var/log/auth.log` and `dpkg-query` package inventory so telemetry and vulnerability findings are real rather than `[SIMULATED]`.

## 1. Prerequisites

1. CloudSec Monitor backend running on the host (default port `8080`) and reachable from the Linux host (`http://<HOST_IP>:8080`).
2. `AGENT_API_KEY` copied from your root `.env` file (`X-Agent-Key` authentication header).
3. On Ubuntu 22.04 (WSL2 or Docker `ubuntu:22.04` container with `openssh-server`, `rsyslog`, and `sudo` installed):
   - Start syslog + SSH inside the container/WSL2:
     ```bash
     apt-get update && apt-get install -y openssh-server rsyslog sudo python3
     service rsyslog start
     service ssh start
     ```

## 2. Configure and Run `agent.py`

Copy `agent.py` onto the Ubuntu host (or mount the repo read-only) and run:

```bash
export AGENT_API_KEY="<value-from-.env>"
python3 agent.py \
  --url http://<BACKEND_HOST>:8080 \
  --log /var/log/auth.log \
  --host ubuntu-prod-01
```

Notes:
- `--demo-packages` is **omitted** on Linux so `agent.py` calls real `dpkg-query -W` directly against installed `.deb` packages.
- Do **not** pass `--source SIMULATED`; `agent.py` sends `"source": "LINUX_AUTH_LOG"` by default so events appear in Log Explorer and Alert Workbench **without** any `SIMULATED` badge.
- Events are persisted to `agent_spool/spool.jsonl` before HTTP flush (`os.replace` + `os.fsync`). Transient 5xx errors stay spooled; malformed/4xx batches are quarantined in `agent_spool/dead_letter.jsonl`.

## 3. Trigger Genuine Authentication Events

On the Ubuntu host or from another terminal:

1. Generate failed SSH login attempts against an invalid or real user:
   ```bash
   ssh -o PubkeyAuthentication=no -o ConnectTimeout=3 invaliduser@127.0.0.1
   ```
   Wait for `/var/log/auth.log` to record lines matching:
   `Failed password for invalid user invaliduser from 127.0.0.1 port ... ssh2`
   Note: ensure `127.0.0.1/32` or test IPs follow your `ip_allowlist` configuration before triggering 5+ attempts in 120s (`BRUTE_FORCE` threshold).

2. Generate a legitimate SSH session + `sudo` command:
   ```bash
   ssh <ubuntu-user>@127.0.0.1
   sudo /usr/bin/id
   ```

## 4. Verify in CloudSec Monitor

- Open **Log Explorer** (`/events`): filter by Host `ubuntu-prod-01` and confirm events show `LINUX_AUTH_LOG` with **no** `SIMULATED` badge.
- Open **Asset Inventory** (`/assets`): select `ubuntu-prod-01` and verify synced `.deb` packages and `Scanned` timestamps in the detail drawer.
- Open **Vulnerabilities** (`/vulnerabilities`): review any CVE findings matched against real `dpkg-query` package versions using the NVD/Debian comparator.
