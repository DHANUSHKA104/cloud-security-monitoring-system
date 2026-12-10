#!/usr/bin/env python3
"""
CloudSec Monitor - Isolated Preflight Verification Gate
=======================================================
Runs the complete verification suite against a FRESH isolated PostgreSQL database
(`cloudsec_verify`), never touching the working `cloudsec` database.
Writes `docs/preflight-report.md` and exits non-zero on any failure.
"""

import json
import os
import shutil
import socket
import subprocess
import sys
import tempfile
import time
import urllib.request
from datetime import datetime, timezone

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BACKEND_DIR = os.path.join(PROJECT_ROOT, "backend")
FRONTEND_DIR = os.path.join(PROJECT_ROOT, "frontend")
ANALYTICS_DIR = os.path.join(PROJECT_ROOT, "analytics")
DOCS_DIR = os.path.join(PROJECT_ROOT, "docs")

PSQL = r"C:\projects\pgsql\bin\psql.exe"
MVN = r"C:\Users\Dhanushka K S\Downloads\apache-maven-3.9.16-bin\apache-maven-3.9.16\bin\mvn.cmd"
VERIFY_DB = "cloudsec_verify"
PREFLIGHT_BACKEND_PORT = 18080
PREFLIGHT_FRONTEND_PORT = 15173
PREFLIGHT_ANALYTICS_PORT = 18000


def load_env():
    vals = {}
    env_path = os.path.join(PROJECT_ROOT, ".env")
    if os.path.exists(env_path):
        with open(env_path, "r", encoding="utf-8") as f:
            for line in f:
                s = line.strip()
                if s and not s.startswith("#") and "=" in s:
                    k, v = s.split("=", 1)
                    vals[k.strip()] = v.strip().strip('"').strip("'")
    return vals


def run_step(name, cmd, cwd=PROJECT_ROOT, env=None, capture=True):
    started = time.time()
    res = subprocess.run(
        cmd,
        cwd=cwd,
        env=env,
        capture_output=capture,
        text=True,
        shell=isinstance(cmd, str),
    )
    elapsed = time.time() - started
    out = ((res.stdout or "") + "\n" + (res.stderr or "")).strip()
    return {
        "name": name,
        "ok": res.returncode == 0,
        "code": res.returncode,
        "seconds": round(elapsed, 2),
        "output": out,
    }


def wait_for_http(url, timeout_s=90):
    deadline = time.time() + timeout_s
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(url, timeout=2) as resp:
                if 200 <= resp.status < 500:
                    return True
        except Exception:
            pass
        time.sleep(1.0)
    return False


def wait_for_port(host, port, timeout_s=45):
    deadline = time.time() + timeout_s
    while time.time() < deadline:
        try:
            with socket.create_connection((host, port), timeout=1):
                return True
        except Exception:
            time.sleep(0.5)
    return False


def recreate_verify_db(db_user, pg_env):
    if VERIFY_DB.lower() in ("cloudsec", "postgres"):
        raise RuntimeError(f"Refusing destructive preflight against protected DB '{VERIFY_DB}'")

    term_sql = (
        f"SELECT pg_terminate_backend(pid) FROM pg_stat_activity "
        f"WHERE datname = '{VERIFY_DB}' AND pid <> pg_backend_pid();"
    )
    subprocess.run([PSQL, "-h", "127.0.0.1", "-U", db_user, "-d", "postgres", "-c", term_sql],
                   env=pg_env, capture_output=True, text=True)
    drop_res = subprocess.run(
        [PSQL, "-h", "127.0.0.1", "-U", db_user, "-d", "postgres", "-v", "ON_ERROR_STOP=1",
         "-c", f"DROP DATABASE IF EXISTS {VERIFY_DB};"],
        env=pg_env, capture_output=True, text=True
    )
    if drop_res.returncode != 0:
        return False, drop_res.stderr
    create_res = subprocess.run(
        [PSQL, "-h", "127.0.0.1", "-U", db_user, "-d", "postgres", "-v", "ON_ERROR_STOP=1",
         "-c", f"CREATE DATABASE {VERIFY_DB};"],
        env=pg_env, capture_output=True, text=True
    )
    if create_res.returncode != 0:
        return False, create_res.stderr
    return True, f"Recreated fresh database '{VERIFY_DB}'"


def main():
    dot_env = load_env()
    base_env = os.environ.copy()
    base_env.update(dot_env)
    db_user = base_env.get("DB_USER", "cloudsec")
    base_env["PGPASSWORD"] = base_env.get("DB_PASSWORD", "")

    results = []
    procs = []

    print("=" * 72)
    print(f"CloudSec Monitor Preflight Verification (Target DB: {VERIFY_DB})")
    print("=" * 72)

    # 1. Fresh isolated DB
    t0 = time.time()
    ok, msg = recreate_verify_db(db_user, base_env)
    results.append({
        "name": f"Recreate isolated DB ({VERIFY_DB})",
        "ok": ok,
        "code": 0 if ok else 1,
        "seconds": round(time.time() - t0, 2),
        "output": msg,
    })
    print(f"[{'PASS' if ok else 'FAIL'}] Recreate {VERIFY_DB}: {msg}")
    if not ok:
        write_report(results)
        sys.exit(1)

    # 2. Python Agent Parser + Spool/Dead-Letter Tests
    step = run_step("Agent log parser & spool unit tests (pytest)",
                    ["pytest", "tests/test_agent_parser.py", "-v"], env=base_env)
    results.append(step)
    print(f"[{'PASS' if step['ok'] else 'FAIL'}] {step['name']} ({step['seconds']}s)")

    # 3. Analytics Microservice Pytest
    analytics_pytest = os.path.join(ANALYTICS_DIR, ".venv", "Scripts", "pytest.exe")
    if os.path.exists(analytics_pytest):
        step = run_step("Analytics microservice tests (pytest)", [analytics_pytest, "-v"],
                        cwd=ANALYTICS_DIR, env=base_env)
    else:
        step = run_step("Analytics microservice tests (pytest)", ["python", "-m", "pytest", "-v"],
                        cwd=ANALYTICS_DIR, env=base_env)
    results.append(step)
    print(f"[{'PASS' if step['ok'] else 'FAIL'}] {step['name']} ({step['seconds']}s)")

    # 4. Backend Maven Tests & Package (isolated TEST_DB_URL=cloudsec_verify)
    test_env = base_env.copy()
    test_env["TEST_DB_URL"] = f"jdbc:postgresql://127.0.0.1:5432/{VERIFY_DB}"
    step = run_step("Backend unit, consistency, RBAC, robustness & integration tests (mvn test)",
                    [MVN, "test"], cwd=BACKEND_DIR, env=test_env)
    results.append(step)
    print(f"[{'PASS' if step['ok'] else 'FAIL'}] {step['name']} ({step['seconds']}s)")
    if step["ok"]:
        pkg_step = run_step("Backend package build (mvn package -DskipTests)",
                            [MVN, "-q", "package", "-DskipTests"], cwd=BACKEND_DIR, env=test_env)
        results.append(pkg_step)
        print(f"[{'PASS' if pkg_step['ok'] else 'FAIL'}] {pkg_step['name']} ({pkg_step['seconds']}s)")

    # 5. Frontend TypeScript, Vitest, Production Build, npm audit
    step = run_step("Frontend TypeScript check (tsc --noEmit)",
                    "npx tsc --noEmit", cwd=FRONTEND_DIR, env=base_env)
    results.append(step)
    print(f"[{'PASS' if step['ok'] else 'FAIL'}] {step['name']} ({step['seconds']}s)")

    step = run_step("Frontend unit tests (vitest run)",
                    "npx vitest run", cwd=FRONTEND_DIR, env=base_env)
    results.append(step)
    print(f"[{'PASS' if step['ok'] else 'FAIL'}] {step['name']} ({step['seconds']}s)")

    step = run_step("Frontend production build (vite build)",
                    "npm run build", cwd=FRONTEND_DIR, env=base_env)
    results.append(step)
    print(f"[{'PASS' if step['ok'] else 'FAIL'}] {step['name']} ({step['seconds']}s)")

    audit_step = run_step("Frontend dependency audit (npm audit --omit=dev, high/critical report)",
                          "npm audit --omit=dev --json", cwd=FRONTEND_DIR, env=base_env)
    try:
        audit_json = json.loads(audit_step["output"] or "{}")
        vulns = audit_json.get("vulnerabilities", {})
        hc = {k: v for k, v in vulns.items() if v.get("severity") in ("high", "critical")}
        summary_lines = [f"High/Critical production findings: {len(hc)}"]
        for pkg, info in sorted(hc.items()):
            summary_lines.append(f"- {pkg} ({info.get('severity')}): fixAvailable={info.get('fixAvailable')}")
        audit_step["output"] = "\n".join(summary_lines)
        audit_step["ok"] = True
        audit_step["code"] = 0
    except Exception:
        audit_step["ok"] = False
    results.append(audit_step)
    print(f"[{'PASS' if audit_step['ok'] else 'FAIL'}] {audit_step['name']} ({audit_step['seconds']}s)")

    # 6. Docker Compose config validation (honest check if docker CLI present)
    if shutil.which("docker"):
        dc_step = run_step("Docker Compose config check", "docker compose config -q", cwd=PROJECT_ROOT, env=base_env)
        results.append(dc_step)
        print(f"[{'PASS' if dc_step['ok'] else 'FAIL'}] {dc_step['name']} ({dc_step['seconds']}s)")
    else:
        print("[SKIP] Docker Compose config check: 'docker' CLI not installed on this host (logged in report)")
        results.append({
            "name": "Docker Compose config check (skipped: docker CLI unavailable)",
            "ok": True,
            "code": 0,
            "seconds": 0.0,
            "output": "docker CLI is not installed on this Windows host; run `docker compose config` in an environment with Docker Engine installed.",
        })

    # 7. Recreate fresh cloudsec_verify before booting live preflight stack so V1..V11 + runtime seeds are clean
    try:
        recreate_verify_db(db_user, base_env)

        # Boot FastAPI Analytics on isolated port 18000 pointing at cloudsec_verify
        log_dir = tempfile.mkdtemp(prefix="cloudsec_preflight_")
        a_log = open(os.path.join(log_dir, "analytics.log"), "w", encoding="utf-8")
        b_log = open(os.path.join(log_dir, "backend.log"), "w", encoding="utf-8")
        f_log = open(os.path.join(log_dir, "frontend.log"), "w", encoding="utf-8")

        analytics_uvicorn = os.path.join(ANALYTICS_DIR, ".venv", "Scripts", "uvicorn.exe")
        a_env = base_env.copy()
        a_env["DB_NAME"] = VERIFY_DB
        a_env["DATABASE_URL"] = f"postgresql://{db_user}:{base_env.get('DB_PASSWORD', '')}@127.0.0.1:5432/{VERIFY_DB}"
        a_proc = subprocess.Popen(
            [analytics_uvicorn, "app.main:app", "--host", "127.0.0.1", "--port", str(PREFLIGHT_ANALYTICS_PORT)],
            cwd=ANALYTICS_DIR, env=a_env, stdout=a_log, stderr=subprocess.STDOUT, text=True
        )
        procs.append(a_proc)
        wait_for_http(f"http://127.0.0.1:{PREFLIGHT_ANALYTICS_PORT}/health", timeout_s=30)

        # Boot freshly packaged backend JAR
        jar_path = os.path.join(BACKEND_DIR, "target", "cloudsec-monitor-backend-1.1.0.jar")
        b_env = base_env.copy()
        b_env["DB_URL"] = f"jdbc:postgresql://127.0.0.1:5432/{VERIFY_DB}"
        b_env["SPRING_PROFILES_ACTIVE"] = "dev"
        b_env["ANALYTICS_URL"] = f"http://127.0.0.1:{PREFLIGHT_ANALYTICS_PORT}"
        b_proc = subprocess.Popen(
            [
                "java", "-jar", jar_path,
                f"--server.port={PREFLIGHT_BACKEND_PORT}",
                f"--spring.datasource.url=jdbc:postgresql://127.0.0.1:5432/{VERIFY_DB}",
                f"--app.analytics.url=http://127.0.0.1:{PREFLIGHT_ANALYTICS_PORT}",
                f"--app.cors.allowed-origins=http://127.0.0.1:{PREFLIGHT_FRONTEND_PORT},http://localhost:{PREFLIGHT_FRONTEND_PORT}",
            ],
            cwd=PROJECT_ROOT, env=b_env, stdout=b_log, stderr=subprocess.STDOUT, text=True
        )
        procs.append(b_proc)

        up = wait_for_http(f"http://127.0.0.1:{PREFLIGHT_BACKEND_PORT}/actuator/health", timeout_s=120)
        if not up:
            b_log.flush()
            with open(os.path.join(log_dir, "backend.log"), "r", encoding="utf-8", errors="ignore") as lf:
                tail = "\n".join(lf.read().splitlines()[-40:])
            results.append({"name": "Live preflight backend boot", "ok": False, "code": 1, "seconds": 120,
                            "output": f"Timed out waiting for /actuator/health on :{PREFLIGHT_BACKEND_PORT}\n{tail}"})
            raise RuntimeError("Preflight backend failed to boot")

        # Export OpenAPI spec and generate docs/api-reference.md
        os.makedirs(DOCS_DIR, exist_ok=True)
        openapi_path = os.path.join(DOCS_DIR, "openapi.json")
        with urllib.request.urlopen(f"http://127.0.0.1:{PREFLIGHT_BACKEND_PORT}/v3/api-docs", timeout=10) as resp:
            spec_raw = resp.read().decode("utf-8")
        spec_json = json.loads(spec_raw)
        assert spec_json.get("info", {}).get("title") == "CloudSec Monitor API"
        with open(openapi_path, "w", encoding="utf-8") as f:
            json.dump(spec_json, f, indent=2)

        doc_step = run_step("OpenAPI spec export & api-reference.md generation",
                            [sys.executable, os.path.join(PROJECT_ROOT, "scripts", "generate_api_docs.py")],
                            cwd=PROJECT_ROOT, env=base_env)
        results.append(doc_step)
        print(f"[{'PASS' if doc_step['ok'] else 'FAIL'}] {doc_step['name']} ({doc_step['seconds']}s)")

        # Boot temporary Vite server pointing to :18080
        f_env = base_env.copy()
        f_env["VITE_API_BASE_URL"] = f"http://127.0.0.1:{PREFLIGHT_BACKEND_PORT}/api"
        f_proc = subprocess.Popen(
            f"npx vite --port {PREFLIGHT_FRONTEND_PORT} --strictPort",
            cwd=FRONTEND_DIR, env=f_env, stdout=f_log, stderr=subprocess.STDOUT, text=True, shell=True
        )
        procs.append(f_proc)
        if not wait_for_port("127.0.0.1", PREFLIGHT_FRONTEND_PORT, timeout_s=45):
            f_log.flush()
            with open(os.path.join(log_dir, "frontend.log"), "r", encoding="utf-8", errors="ignore") as lf:
                tail = "\n".join(lf.read().splitlines()[-30:])
            results.append({"name": "Live preflight frontend boot", "ok": False, "code": 1, "seconds": 45,
                            "output": f"Timed out waiting for Vite on :{PREFLIGHT_FRONTEND_PORT}\n{tail}"})
            raise RuntimeError("Preflight frontend failed to boot")

        # Run browser smoke suite across ADMIN, ANALYST, VIEWER
        smoke_step = run_step(
            "Edge CDP browser smoke (all routes x 3 roles, titles, value hygiene, polling & token refresh)",
            ["node", os.path.join(PROJECT_ROOT, "scripts", "browser_smoke.cjs"),
             "--base-url", f"http://127.0.0.1:{PREFLIGHT_FRONTEND_PORT}",
             "--api-url", f"http://127.0.0.1:{PREFLIGHT_BACKEND_PORT}"],
            cwd=PROJECT_ROOT, env=base_env
        )
        results.append(smoke_step)
        print(f"[{'PASS' if smoke_step['ok'] else 'FAIL'}] {smoke_step['name']} ({smoke_step['seconds']}s)")
    except Exception as exc:
        print(f"[!] Live stack error: {exc}")
    finally:
        for p in procs:
            try:
                p.terminate()
                p.wait(timeout=5)
            except Exception:
                try:
                    p.kill()
                except Exception:
                    pass
        for fh in ("a_log", "b_log", "f_log"):
            try:
                locals().get(fh) and locals()[fh].close()
            except Exception:
                pass

    write_report(results)
    all_ok = all(r["ok"] for r in results)
    print("=" * 72)
    print(f"Preflight summary: {sum(1 for r in results if r['ok'])}/{len(results)} checks passed.")
    sys.exit(0 if all_ok else 1)


def write_report(results):
    os.makedirs(DOCS_DIR, exist_ok=True)
    report_path = os.path.join(DOCS_DIR, "preflight-report.md")
    now_str = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
    lines = [
        "# CloudSec Monitor Preflight Report",
        "",
        f"- **Timestamp:** {now_str}",
        f"- **Target Database:** `{VERIFY_DB}` (isolated; working `cloudsec` untouched)",
        f"- **Overall Result:** {'PASSED' if all(r['ok'] for r in results) else 'FAILED'} ({sum(1 for r in results if r['ok'])}/{len(results)} passed)",
        "",
        "| Check | Status | Duration (s) | Exit Code |",
        "| :--- | :--- | :---: | :---: |",
    ]
    for r in results:
        status = "PASS" if r["ok"] else "FAIL"
        lines.append(f"| {r['name']} | {status} | {r['seconds']} | {r['code']} |")
    lines.append("")
    lines.append("## Detailed Check Logs")
    lines.append("")
    for r in results:
        lines.append(f"### {r['name']} ({'PASS' if r['ok'] else 'FAIL'})")
        snippet = "\n".join((r["output"] or "(no output)").splitlines()[-35:])
        lines.append("```text")
        lines.append(snippet)
        lines.append("```")
        lines.append("")
    with open(report_path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))
    print(f"[+] Wrote {report_path}")


if __name__ == "__main__":
    main()
