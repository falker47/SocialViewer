#!/usr/bin/env python3
"""Markdown summary of results.jsonl files (one per API level)."""
import json
import sys
from pathlib import Path

rows = []
for path in sys.argv[1:]:
    for line in Path(path).read_text().splitlines():
        if line.strip():
            rows.append(json.loads(line))

out = ["## SocialViewer emulator QA (temporary, PR 50 vs base 46afc45)", ""]
for r in rows:
    if r.get("scenario") == "device":
        out.append(f"- {r['tag']}: Android {r.get('ro.build.version.release')} (SDK {r.get('ro.build.version.sdk')}), "
                   f"WebView {r.get('webview')}, IME {r.get('ime')}")
out += ["", "| Build | Scenario | Result | Details |", "| --- | --- | --- | --- |"]
for r in rows:
    s = r.get("scenario", "")
    if s in ("device", "install") or s.startswith("provider "):
        continue
    detail = {k: v for k, v in r.items() if k not in ("tag", "scenario", "pass", "insets", "checks", "ime")}
    if "checks" in r:
        detail["checks"] = [f"{c['step']} ({c.get('orientation')}): focused={c['field_focused']} ime={c['ime_shown']}"
                            for c in r["checks"]]
    verdict = "INVALID (wrong orientation)" if r.get("valid") is False else ("PASS" if r.get("pass") else "FAIL")
    out.append(f"| {r['tag']} | {s} | {verdict} | `{json.dumps(detail)[:500]}` |")
out += ["", "| Build | Provider | Final state | First terminal | s | WebView | Upstream notice |",
        "| --- | --- | --- | --- | ---: | --- | --- |"]
for r in rows:
    s = r.get("scenario", "")
    if s.startswith("provider "):
        out.append(f"| {r['tag']} | {s[9:]} | {r.get('state')} | {r.get('first_terminal')} | "
                   f"{r.get('seconds_to_terminal')} | {r.get('webview_seen')} | {(r.get('upstream_notice') or '')[:60]} |")
print("\n".join(out))
