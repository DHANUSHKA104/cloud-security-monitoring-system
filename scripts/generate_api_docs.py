#!/usr/bin/env python3
"""
Generates docs/api-reference.md from docs/openapi.json and controller @PreAuthorize annotations.
"""

import json
import os
import re
import sys


def collect_controller_roles(backend_src_dir):
    role_map = {}
    ctrl_dir = os.path.join(backend_src_dir, "src", "main", "java")
    for root, _, files in os.walk(ctrl_dir):
        for fname in files:
            if not fname.endswith("Controller.java"):
                continue
            fpath = os.path.join(root, fname)
            with open(fpath, "r", encoding="utf-8") as f:
                lines = f.readlines()

            class_prefix = ""
            class_role = None
            pending_mapping = None
            pending_method = None
            pending_role = None

            for line in lines:
                s = line.strip()
                m_req = re.match(r'@RequestMapping\("([^"]+)"\)', s)
                if m_req:
                    class_prefix = m_req.group(1)
                    continue
                if "class " in s:
                    if pending_role:
                        class_role = pending_role
                        pending_role = None
                    continue

                m_auth = re.match(r'@PreAuthorize\("(.+)"\)', s)
                if m_auth:
                    auth_expr = m_auth.group(1)
                    if pending_mapping is not None and pending_method is not None:
                        full_path = _join_path(class_prefix, pending_mapping)
                        role_map[(pending_method, full_path)] = _humanize_preauth(auth_expr)
                        pending_mapping = None
                        pending_method = None
                    else:
                        pending_role = auth_expr
                    continue

                m_map = re.match(r'@(Get|Post|Put|Patch|Delete)Mapping(?:\("([^"]*)"\))?', s)
                if m_map:
                    method = m_map.group(1).upper()
                    sub = m_map.group(2) or ""
                    full_path = _join_path(class_prefix, sub)
                    if pending_role:
                        role_map[(method, full_path)] = _humanize_preauth(pending_role)
                        pending_role = None
                    elif class_role:
                        role_map[(method, full_path)] = _humanize_preauth(class_role)
                    pending_mapping = sub
                    pending_method = method
                    continue

                if s.startswith("public ") or s.startswith("ResponseEntity"):
                    pending_mapping = None
                    pending_method = None
                    pending_role = None
    return role_map


def _join_path(prefix, sub):
    p = "/" + "/".join(x.strip("/") for x in [prefix, sub] if x and x.strip("/"))
    return p


def _humanize_preauth(expr):
    if "hasRole('ADMIN') or #id" in expr:
        return "ADMIN or self"
    roles = re.findall(r"'(VIEWER|ANALYST|ADMIN)'", expr)
    if roles:
        ordered = [r for r in ("ADMIN", "ANALYST", "VIEWER") if r in roles]
        return ", ".join(ordered)
    if "isAuthenticated" in expr:
        return "Authenticated (ANY)"
    return expr


def infer_role(method, path, op, role_map):
    if (method, path) in role_map:
        return role_map[(method, path)]
    sec = op.get("security")
    if sec == []:
        return "Public (no auth)"
    if isinstance(sec, list):
        schemes = [list(s.keys())[0] for s in sec if s]
        if "agentKeyAuth" in schemes:
            return "Agent Key (X-Agent-Key)"
        if "simKeyAuth" in schemes:
            return "Sim Key (X-Sim-Key)"
    return "Authenticated"


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    openapi_path = os.path.join(root, "docs", "openapi.json")
    out_path = os.path.join(root, "docs", "api-reference.md")

    if not os.path.exists(openapi_path):
        print(f"[!] Missing {openapi_path}")
        sys.exit(1)

    with open(openapi_path, "r", encoding="utf-8") as f:
        spec = json.load(f)

    role_map = collect_controller_roles(os.path.join(root, "backend"))
    info = spec.get("info", {})
    servers = spec.get("servers", [])

    lines = [
        f"# {info.get('title', 'CloudSec Monitor API')} Reference",
        "",
        f"- **Version:** `{info.get('version', '1.1.0')}`",
        f"- **Description:** {info.get('description', '')}",
    ]
    if servers:
        lines.append(f"- **Server:** `{servers[0].get('url', '')}` ({servers[0].get('description', '')})")
    lines.extend([
        "- **OpenAPI Spec:** [openapi.json](openapi.json)",
        "",
        "| Method | Path | Required Role / Auth | Summary / Description |",
        "| :--- | :--- | :--- | :--- |",
    ])

    paths = spec.get("paths", {})
    for path in sorted(paths.keys()):
        path_item = paths[path]
        for method in ("get", "post", "put", "patch", "delete"):
            if method not in path_item:
                continue
            op = path_item[method]
            m_upper = method.upper()
            role = infer_role(m_upper, path, op, role_map)
            desc = (op.get("summary") or op.get("description") or op.get("operationId") or "").replace("|", "\\|").strip()
            lines.append(f"| `{m_upper}` | `{path}` | {role} | {desc} |")

    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"[+] Wrote {out_path} ({len(paths)} paths).")


if __name__ == "__main__":
    main()
