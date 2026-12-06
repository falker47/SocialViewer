#!/usr/bin/env python3
"""Temporary emulator QA for SocialViewer PR 50 (base 46afc45 vs candidate). Not part of the app.

Usage: run.py --api 35 --apk base=path --apk cand=path --out dir
"""
import argparse
import json
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ADB = os.environ.get("ADB", "adb")
SERIAL = os.environ.get("ANDROID_SERIAL", "emulator-5554")
PKG = "io.github.falker47.socialviewer"
BOUNDS = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")

PROVIDERS = [
    ("YouTube", "https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
    ("TikTok", "https://www.tiktok.com/@scout2015/video/6718335390845095173"),
    ("Instagram", "https://www.instagram.com/reel/DfNMUcrBOxp/"),
    ("X", "https://x.com/Interior/status/463440424141459456"),
    ("Threads", "https://www.threads.com/@zuck/post/CuP48CiS5sx"),
    ("Bluesky", "https://bsky.app/profile/bsky.app/post/3l6oveex3ii2l"),
    ("Pinterest", "https://www.pinterest.com/pin/677721443976433349/"),
    ("Reddit", "https://www.reddit.com/r/AskReddit/comments/53scc5/what_video_game/"),
]
ERROR_TITLES = [
    "Content not supported", "Provider not configured", "Content unavailable", "Can’t open content",
    "Connection failed", "Unsupported link", "Post not available", "Can’t load this content",
]
LOADING_PREFIXES = ["Opening content…", "Opening from "]

OUT = Path("out")
TAG = ""


def adb(*args, check=True, timeout=300):
    r = subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True, timeout=timeout)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} -> {r.returncode}: {r.stderr.strip()} {r.stdout.strip()}")
    return r.stdout


def sh(cmd, check=True, timeout=300):
    return adb("shell", cmd, check=check, timeout=timeout)


def save(name, text):
    (OUT / "raw").mkdir(parents=True, exist_ok=True)
    (OUT / "raw" / name).write_text(text)


def dump(name=None):
    for _ in range(4):
        out = sh("uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; cat /sdcard/ui.xml", check=False)
        if "<hierarchy" in out:
            xml = out[out.index("<hierarchy"):]
            if name:
                save(name + ".xml", xml)
            nodes = []
            for n in ET.fromstring(xml).iter("node"):
                m = BOUNDS.match(n.get("bounds", ""))
                nodes.append({
                    "text": n.get("text", ""), "desc": n.get("content-desc", ""), "cls": n.get("class", ""),
                    "pkg": n.get("package", ""), "focused": n.get("focused") == "true",
                    "bounds": tuple(map(int, m.groups())) if m else (0, 0, 0, 0),
                })
            return nodes
        time.sleep(2)
    return []


def find(nodes, label, prefix=False):
    for n in nodes:
        for v in (n["text"], n["desc"]):
            if v and (v.startswith(label) if prefix else v == label):
                return n
    return None


def wait_for(label, timeout=60, gone=False):
    end = time.time() + timeout
    nodes = []
    while time.time() < end:
        nodes = dump()
        hit = find(nodes, label)
        if (hit is None) == gone:
            return hit, nodes
        time.sleep(1.5)
    return (find(nodes, label) if gone else None), nodes


def tap(node):
    x0, y0, x1, y1 = node["bounds"]
    sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}")


def shot(name):
    OUT.mkdir(parents=True, exist_ok=True)
    data = subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True, timeout=120).stdout
    (OUT / f"{TAG}-{name}.png").write_bytes(data)
    return f"{TAG}-{name}.png"


def log(result):
    OUT.mkdir(parents=True, exist_ok=True)
    with open(OUT / "results.jsonl", "a") as f:
        f.write(json.dumps(result) + "\n")
    print(json.dumps(result), flush=True)


def window_dump():
    return sh("dumpsys window", timeout=120)


def insets(text=None):
    """Visible inset source frames by type, from WindowManager (all lines naming an InsetsSource)."""
    text = text or window_dump()
    frames = {}
    for line in text.splitlines():
        if "InsetsSource" not in line:
            continue
        t = re.search(r"type=(\w+)", line)
        f = re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", line)
        v = re.search(r"\bvisible=(true|false)", line)
        if t and f and v and v.group(1) == "true":
            rect = tuple(map(int, f.groups()))
            if rect[2] > rect[0] and rect[3] > rect[1]:
                frames.setdefault(t.group(1), set()).add(rect)
    return {k: sorted(v) for k, v in frames.items()}


def ime_state(label):
    text = window_dump()
    im = sh("dumpsys input_method", timeout=120)
    save(f"{TAG}-{label}-insets.txt", "\n".join(l for l in text.splitlines() if "InsetsSource" in l or "ime" in l.lower()))
    save(f"{TAG}-{label}-input_method.txt", im)
    fr = insets(text).get("ime", [])
    top = min((r[1] for r in fr), default=None)
    shown_im = bool(re.search(r"mInputShown=true|isInputViewShown=true|mIsInputViewShown=true", im))
    return {"ime_insets_visible": bool(fr), "ime_top": top, "ime_shown_imms": shown_im, "ime_shown": bool(fr) or shown_im}


def display_size():
    """Current framebuffer size (width, height) from the PNG header of a screencap."""
    data = subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True, timeout=120).stdout
    return int.from_bytes(data[16:20], "big"), int.from_bytes(data[20:24], "big")


def orientation():
    w, h = display_size()
    return "landscape" if w > h else "portrait"


def intersects(a, b):
    return a[0] < b[2] and b[0] < a[2] and a[1] < b[3] and b[1] < a[3]


def reachable(node, frames, size):
    w, h = size
    x0, y0, x1, y1 = node["bounds"]
    inside = x0 >= 0 and y0 >= 0 and x1 <= w and y1 <= h and x1 > x0 and y1 > y0
    hits = sorted(k for k, rects in frames.items()
                  if k in ("navigationBars", "statusBars", "displayCutout", "ime", "mandatorySystemGestures_skip")
                  and any(intersects(node["bounds"], r) for r in rects))
    return inside and not hits, hits


# ---------- device configuration ----------

def nav(mode):
    pkgs = {"threebutton": "com.android.internal.systemui.navbar.threebutton",
            "gestural": "com.android.internal.systemui.navbar.gestural"}
    sh(f"cmd overlay enable-exclusive --category {pkgs[mode]}", check=False)


def cutout(on):
    listing = sh("cmd overlay list", check=False)
    for line in listing.splitlines():
        if "cutout.emulation" in line and line.strip().startswith("[x]"):
            sh("cmd overlay disable " + line.split()[-1], check=False)
    if on:
        sh("cmd overlay enable-exclusive --category com.android.internal.display.cutout.emulation.tall", check=False)


def rotate(rot):
    want = "landscape" if rot in (1, 3) else "portrait"
    sh("settings put system accelerometer_rotation 0")
    for _ in range(4):
        sh(f"wm user-rotation lock {rot}", check=False)
        sh(f"settings put system user_rotation {rot}")
        time.sleep(3)
        if orientation() == want:
            return True
    # A portrait-locked activity on top (the launcher) wins over user rotation.
    print(f"WARNING: rotation {rot} not applied; top activity may lock orientation", flush=True)
    return False


def configure(compact_landscape, nav_mode, font):
    if compact_landscape:
        sh("wm size 1080x1720")
        sh("wm density 480")
        cutout(True)
    else:
        sh("wm size reset")
        sh("wm density reset")
        cutout(False)
    nav(nav_mode)
    sh(f"settings put system font_scale {font}")
    time.sleep(5)
    return rotate(1 if compact_landscape else 0)


def launch(clear=False):
    if clear:
        sh(f"pm clear {PKG}")
    sh(f"am start -W -n {PKG}/.MainActivity", timeout=120)
    time.sleep(2)


def edit_text(nodes):
    return next((n for n in nodes if n["cls"].endswith("EditText") and n["pkg"] == PKG), None)


def hide_keyboard():
    if ime_state("hide")["ime_shown"]:
        sh("input keyevent KEYCODE_BACK")
        time.sleep(1.5)


def ensure_home():
    for _ in range(8):
        nodes = dump()
        if find(nodes, "Open a link") and find(nodes, "Next"):
            tap(find(nodes, "Next"))
            time.sleep(1.5)
            continue
        if find(nodes, "Open links with one tap") and find(nodes, "Not now"):
            tap(find(nodes, "Not now"))
            time.sleep(1.5)
            continue
        if find(nodes, "Paste a public link…") or (edit_text(nodes) and not find(nodes, "Open a link")):
            return True
        if not any(n["pkg"] == PKG for n in nodes):
            launch()
            continue
        sh("input keyevent KEYCODE_BACK")
        time.sleep(1.5)
    return False


# ---------- scenarios ----------

def scroll_card(anchor, size):
    x = (anchor["bounds"][0] + anchor["bounds"][2]) // 2
    y_from = min(anchor["bounds"][3] + 250, size[1] - 40)
    sh(f"input swipe {x} {y_from} {x} {max(anchor['bounds'][1], 40)} 500")
    time.sleep(1.5)


def scenario_onboarding():
    # Rotate with the app on top: the portrait-locked launcher would otherwise keep the display portrait.
    configure(False, "threebutton", 1.0)
    launch(clear=True)
    wait_for("Open a link", timeout=60)
    configure(True, "threebutton", 1.5)
    mode = "cold start in landscape"
    launch(clear=True)
    step1, nodes = wait_for("Open a link", timeout=60)
    if orientation() != "landscape":
        mode = "rotated to landscape during onboarding"
        rotate(1)
        time.sleep(2)
        step1, nodes = wait_for("Open a link", timeout=60)
    size = display_size()
    orient = "landscape" if size[0] > size[1] else "portrait"
    frames = insets()
    dump("onboarding-step1-" + TAG)
    shot("onboarding-step1")
    nxt = find(nodes, "Next")
    scrolled_next = False
    if step1 and nxt is None:
        scroll_card(step1, size)
        nodes = dump()
        nxt = find(nodes, "Next")
        scrolled_next = nxt is not None
    ok_next, hits_next = reachable(nxt, frames, size) if nxt else (False, ["not visible"])
    res = {"tag": TAG, "scenario": "onboarding (1720x1080 480dpi landscape, font 1.5, cutout, 3-button)",
           "display": size, "orientation": orient, "mode": mode, "valid": orient == "landscape",
           "insets": frames, "step1": step1 is not None,
           "next_bounds": nxt and nxt["bounds"], "next_reachable": ok_next, "next_overlaps": hits_next,
           "next_needed_scroll": scrolled_next}
    step2 = notnow = None
    home = False
    if nxt:
        tap(nxt)
        step2, nodes = wait_for("Open links with one tap", timeout=30)
        shot("onboarding-step2")
        notnow = find(nodes, "Not now")
        scrolled_nn = False
        if step2 and notnow is None:
            scroll_card(step2, size)
            nodes = dump()
            notnow = find(nodes, "Not now")
            scrolled_nn = notnow is not None
        frames2 = insets()
        ok_nn, hits_nn = reachable(notnow, frames2, size) if notnow else (False, ["not visible"])
        res.update({"step2": step2 is not None, "not_now_bounds": notnow and notnow["bounds"],
                    "not_now_reachable": ok_nn, "not_now_overlaps": hits_nn, "not_now_needed_scroll": scrolled_nn})
        if notnow:
            tap(notnow)
            gone, nodes = wait_for("Open links with one tap", timeout=30, gone=True)
            home = gone is None and edit_text(nodes) is not None
            shot("onboarding-home")
    res["home_after_not_now"] = home
    res["pass"] = bool(res["valid"] and res.get("step1") and res.get("next_reachable") and res.get("step2")
                       and res.get("not_now_reachable") and home)
    log(res)


def focus_check(label):
    time.sleep(2.5)
    nodes = dump()
    field = edit_text(nodes)
    st = ime_state(label)
    return {"step": label, "orientation": orientation(), "field_focused": bool(field and field["focused"]),
            "field_text": field and field["text"], **st}


def clear_field():
    nodes = dump()
    f = edit_text(nodes)
    if f and f["text"] and f["text"] != "Paste a public link…":
        tap(f)
        sh("input keyevent KEYCODE_MOVE_END")
        for _ in range(3):
            sh("input keyevent " + " ".join(["KEYCODE_DEL"] * 20), check=False)
    hide_keyboard()


def scenario_focus(compact_landscape, nav_mode, font):
    # Dismiss onboarding in default portrait first, so a build whose coach mark is unusable
    # in compact landscape can still be measured on the focus behaviour itself.
    configure(False, nav_mode, 1.0)
    launch()
    ensure_home()
    configure(compact_landscape, nav_mode, font)
    launch()
    ensure_home()
    start_orient = orientation()
    nodes = dump()
    field = edit_text(nodes)
    kind = "landscape" if compact_landscape else "portrait"
    checks = []
    if field:
        tap(field)
        checks.append(focus_check(f"{kind}-tap"))
        sh("input text https://example.com/qa")
        checks.append(focus_check(f"{kind}-typed"))
        shot(f"focus-{kind}-typed")
        rotate(0 if compact_landscape else 1)
        checks.append(focus_check(f"{kind}-rotated"))
        shot(f"focus-{kind}-rotated")
        rotate(1 if compact_landscape else 0)
        checks.append(focus_check(f"{kind}-rotated-back"))
        shot(f"focus-{kind}-back")
    clear_field()
    ok = bool(checks) and all(c["field_focused"] and c["ime_shown"] for c in checks)
    log({"tag": TAG, "scenario": f"focus {kind} ({'1720x1080 480dpi' if compact_landscape else 'default size'}, "
                                 f"font {font}, {nav_mode}); keyboard height changed by opening it and by rotation",
         "field_found": field is not None, "start_orientation": start_orient,
         "valid": start_orient == ("landscape" if compact_landscape else "portrait"),
         "checks": checks, "pass": ok and start_orient == ("landscape" if compact_landscape else "portrait")})


def scenario_privacy(nav_mode, font=1.0):
    configure(False, nav_mode, font)
    launch()
    ensure_home()
    nodes = dump()
    field = edit_text(nodes)
    res = {"tag": TAG, "scenario": f"privacy link with keyboard (portrait default size, font {font}, {nav_mode})",
           "field_found": field is not None, "orientation": orientation()}
    if field:
        tap(field)
        time.sleep(3)
        st = ime_state(f"privacy-{nav_mode}")
        nodes = dump(f"privacy-{nav_mode}-{TAG}")
        privacy = find(nodes, "Privacy Policy")
        scrolled = False
        size = display_size()
        if (privacy is None or (st["ime_top"] and privacy["bounds"][3] > st["ime_top"])) and st["ime_top"]:
            # Scroll the Home column above the keyboard, as a user would.
            for _ in range(3):
                sh(f"input swipe {size[0] // 2} {st['ime_top'] - 60} {size[0] // 2} {max(st['ime_top'] - 700, 150)} 400")
                time.sleep(1.2)
                nodes = dump()
                privacy = find(nodes, "Privacy Policy")
                if privacy and privacy["bounds"][3] <= st["ime_top"]:
                    scrolled = True
                    break
        st2 = ime_state(f"privacy-{nav_mode}-after")
        f2 = edit_text(nodes)
        shot(f"privacy-{nav_mode}")
        above = bool(privacy and st2["ime_top"] and privacy["bounds"][3] <= st2["ime_top"])
        res.update({"ime": st2, "privacy_bounds": privacy and privacy["bounds"], "privacy_visible": privacy is not None,
                    "needed_scroll": scrolled, "privacy_above_ime": above,
                    "field_still_focused": bool(f2 and f2["focused"]), "pass": above and st2["ime_shown"]})
        hide_keyboard()
    else:
        res["pass"] = False
    log(res)


def classify(nodes):
    for t in ERROR_TITLES:
        if find(nodes, t):
            return "error: " + t
    if find(nodes, "Load X post"):
        return "x-consent"
    if any(find(nodes, p, prefix=True) for p in LOADING_PREFIXES):
        return "loading"
    if find(nodes, "Copy link") or find(nodes, "Share"):
        return "ready"
    return "unknown"


def scenario_providers():
    configure(False, "gestural", 1.0)
    launch()
    ensure_home()
    for name, url in PROVIDERS:
        sh("logcat -c", check=False)
        start = time.time()
        sh(f"am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{url}' "
           f"-n {PKG}/.MainActivity", timeout=60)
        state, consent_tapped, webview = "unknown", False, False
        deadline = start + 75
        while time.time() < deadline:
            time.sleep(3)
            nodes = dump()
            state = classify(nodes)
            webview = webview or any(n["cls"] == "android.webkit.WebView" for n in nodes)
            if state == "x-consent" and not consent_tapped:
                tap(find(nodes, "Load X post"))
                consent_tapped = True
                continue
            if state.startswith("error") or state == "ready":
                break
        settle = time.time()
        time.sleep(10 if state == "ready" else 2)
        nodes = dump(f"provider-{name}-{TAG}")
        final = classify(nodes)
        webview = webview or any(n["cls"] == "android.webkit.WebView" for n in nodes)
        texts = [n["text"] or n["desc"] for n in nodes if n["pkg"] == PKG and (n["text"] or n["desc"])][:40]
        png = shot(f"provider-{name}")
        save(f"{TAG}-provider-{name}-logcat.txt", sh("logcat -d -t 400", check=False))
        notice = next((t for t in texts if "returned HTTP" in t), None)
        log({"tag": TAG, "scenario": f"provider {name}", "url": url, "state": final, "first_terminal": state,
             "upstream_notice": notice,
             "seconds_to_terminal": round(settle - start, 1), "x_consent_tapped": consent_tapped,
             "webview_seen": webview, "texts": texts, "screenshot": png})
        ensure_home()


def device_info():
    info = {k: sh(f"getprop {k}", check=False).strip() for k in
            ("ro.build.version.release", "ro.build.version.sdk", "ro.build.fingerprint")}
    wv = sh("dumpsys webviewupdate", check=False)
    m = re.search(r"Current WebView package \(name, version\): \(([^)]*)\)", wv)
    info["webview"] = m.group(1) if m else wv[:200]
    ime = sh("settings get secure default_input_method", check=False).strip()
    info["ime"] = ime
    return info


def main():
    global OUT, TAG
    p = argparse.ArgumentParser()
    p.add_argument("--api", required=True)
    p.add_argument("--apk", action="append", required=True, help="label=path")
    p.add_argument("--out", default="out")
    args = p.parse_args()
    OUT = Path(args.out)
    OUT.mkdir(parents=True, exist_ok=True)
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {k} 0", check=False)
    sh("settings put secure show_ime_with_hard_keyboard 1", check=False)
    log({"tag": f"api{args.api}", "scenario": "device", **device_info()})
    for spec in args.apk:
        label, path = spec.split("=", 1)
        TAG = f"api{args.api}-{label}"
        adb("install", "-r", "-d", path, timeout=300)
        sha = subprocess.run(["sha256sum", path], capture_output=True, text=True).stdout.split()[0]
        log({"tag": TAG, "scenario": "install", "apk": os.path.basename(path), "sha256": sha})
        steps = [
            ("onboarding", scenario_onboarding),
            ("focus-landscape", lambda: scenario_focus(True, "threebutton", 1.5)),
            ("focus-portrait", lambda: scenario_focus(False, "threebutton", 1.0)),
            ("privacy-threebutton", lambda: scenario_privacy("threebutton")),
            ("privacy-gestural", lambda: scenario_privacy("gestural")),
            ("providers", scenario_providers),
        ]
        only = [x for x in os.environ.get("QA_SCENARIOS", "").split(",") if x]
        for name, fn in steps:
            if only and name not in only:
                continue
            try:
                fn()
            except Exception as e:  # keep going; record the failure
                log({"tag": TAG, "scenario": name, "exception": repr(e), "pass": False})
                try:
                    shot(f"exception-{name}")
                except Exception:
                    pass
    sh("wm size reset", check=False)
    sh("wm density reset", check=False)


if __name__ == "__main__":
    main()
