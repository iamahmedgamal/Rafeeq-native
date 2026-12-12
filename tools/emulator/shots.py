#!/usr/bin/env python3
"""Capture the screens a brand-new install shows, as PNGs, and nothing else.

The five bottom-bar labels below are the app's own (`ui/home/TabBar.kt`): «بيتك» left the bar on 12 Dec 2026 and is a
page inside «حسابي» now, so it is reached from there rather than from the bar.

What it does not do: no sign-in, no account, no fixture of anybody's real data, no network call of its own, no logcat
upload, no APK in the output. The only files it writes are PNGs of this package's own UI plus `index.txt`, which says
which screen each PNG is — read from the screen at capture time, not from the name of the tap that got there.

Labels are never guessed. Every tap comes from a node in the live `uiautomator dump`, and a label that is not on screen
is printed with the labels that are, so a wrong label fails loudly instead of tapping a guessed coordinate.
"""
import glob
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

SERIAL = "emulator-5554"
PACKAGE = "eg.rafeeq.app"
OUT = Path("shots")

# The first-run sheet's own copy, from eg.rafeeq.app.tutorial.PermsCopy — the title that proves we are still on it, and
# the two controls that leave it. «يلا نبدأ» comes after the permissions resolve, «تخطى دلوقتي» skips them.
FIRST_RUN_TITLE = "خلينا نظبط رفيق على موبايلك"
FIRST_RUN_LEAVE = ["يلا نبدأ", "تخطى دلوقتي"]

# The five bottom-bar tabs, in the order they sit on the bar, with an ASCII file slug each.
NAV = [
    ("الرئيسية", "home"),
    ("ورقك", "services"),
    ("مواصلات", "transit"),
    ("صلاتك", "worship"),
    ("حسابي", "account"),
]

# Pages that live inside «حسابي» and are worth a frame of their own, captured only if the account page actually offers
# them. Each entry is (label on the account page, slug, screen text that must be up before the frame counts).
ACCOUNT_PAGES = [
    (["بيتك"], "household", "بيتك"),
    (["برو", "Pro", "خطط", "الخطط", "اشترك", "الاشتراك"], "pro", None),
]

# A section's first visit opens its own intro sheet over the page and over the tab bar. The sheet is a real first-time
# screen and is captured as its own frame; these are the controls that close it, in the order they are tried. The sheet
# is dismissed by the label the sheet itself shows, never by a coordinate.
DISMISS = ["فهمت", "تم", "حسناً", "حسنا", "إغلاق", "متابعة"]


def adb(*args, timeout=120):
    return subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, text=True, timeout=timeout)


def fail(message):
    print("FAIL:", message)
    sys.exit(1)


def dump():
    """The live screen as XML, with a unique path per call so a failed dump cannot reuse a stale tree."""
    path = f"/sdcard/shots-{int(time.time() * 1000)}.xml"
    out = adb("shell", "uiautomator", "dump", path, timeout=120)
    if "dumped to" not in (out.stdout + out.stderr):
        return ""
    return adb("shell", "cat", path).stdout


def nodes(xml):
    if not xml.strip():
        return []
    try:
        root = ET.fromstring(xml)
    except ET.ParseError:
        return []
    found = []
    for node in root.iter("node"):
        text = (node.get("text") or "").strip()
        bounds = node.get("bounds") or ""
        if not text or not bounds:
            continue
        try:
            left_top, right_bottom = bounds.split("][")
            left, top = [int(v) for v in left_top.lstrip("[").split(",")]
            right, bottom = [int(v) for v in right_bottom.rstrip("]").split(",")]
        except ValueError:
            continue
        if right <= left or bottom <= top:
            continue
        found.append({"text": text, "x": (left + right) // 2, "y": (top + bottom) // 2,
                      "clickable": node.get("clickable") == "true", "package": node.get("package") or "",
                      "desc": (node.get("content-desc") or "").strip()})
    return found


def screen_texts(xml):
    return [n["text"] for n in nodes(xml) if n["package"] == PACKAGE]


def find(xml, needle, clickable_only=True):
    for node in nodes(xml):
        if node["package"] != PACKAGE:
            continue
        if clickable_only and not node["clickable"]:
            continue
        if needle in node["text"] or needle in node["desc"]:
            return node
    return None


def assert_tabs_visible(where):
    """Every tab label on screen means the page is not covered by a sheet. A covered page is not evidence."""
    xml = dump()
    missing = [label for label, _ in NAV if not find(xml, label, clickable_only=False)]
    if missing:
        fail(f"{where}: the tab bar is covered, «{missing[0]}» is not on screen; the frame would not be the page")
    return xml


def dismiss_sheet(slug, index):
    """Capture a section's intro sheet as its own frame, then close it so the page behind and the tab bar come back.

    Returns True when a sheet was there. A section that opens without one is left alone.
    """
    xml = dump()
    control = next((find(xml, label, clickable_only=False) for label in DISMISS if find(xml, label, clickable_only=False)), None)
    if not control:
        return False
    index.append(capture(f"{len(index) + 1:02d}-{slug}-intro"))
    adb("shell", "input", "tap", str(control["x"]), str(control["y"]))
    deadline = time.time() + 10
    while time.time() < deadline:
        time.sleep(1)
        if not find(dump(), control["text"], clickable_only=False):
            print(f"closed the «{slug}» intro sheet with «{control['text']}»")
            return True
    print(f"the «{slug}» intro sheet did not close on «{control['text']}»; the frame after it may still be covered")
    return True


def tap_label(label, timeout=15):
    """Tap the node carrying this label, from the live dump. A label that is not there is a loud failure."""
    deadline = time.time() + timeout
    seen = []
    while time.time() < deadline:
        xml = dump()
        node = find(xml, label) or find(xml, label, clickable_only=False)
        if node:
            adb("shell", "input", "tap", str(node["x"]), str(node["y"]))
            return node
        seen = screen_texts(xml)
        time.sleep(1)
    fail(f"«{label}» is not on screen; the screen says: {seen[:12]}")


def capture(name):
    """One PNG of whatever is on the emulator's screen right now, with the screen's own words in the index."""
    xml = dump()
    texts = screen_texts(xml)
    if not texts:
        fail(f"nothing from {PACKAGE} is on screen, so {name}.png would not be evidence")
    path = OUT / f"{name}.png"
    shot = subprocess.run(["adb", "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True, timeout=120)
    data = shot.stdout
    if len(data) < 10_000 or not data.startswith(b"\x89PNG"):
        fail(f"{name}.png is not a PNG ({len(data)} bytes) — screencap did not return an image")
    path.write_bytes(data)
    print(f"{path}  <-  {texts[0][:60]!r}  ({len(texts)} text nodes)")
    return f"{path.name} | {texts[0]} | {len(texts)} nodes"


def launch():
    start = adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity", timeout=180)
    if "Status: ok" not in (start.stdout or "") + (start.stderr or ""):
        fail("am start did not report Status: ok")


def main():
    OUT.mkdir(exist_ok=True)
    index = []

    apks = glob.glob("app/build/outputs/apk/website/debug/**/*.apk", recursive=True)
    if not apks:
        fail("no website debug APK was built, so there is nothing to capture")
    apk = apks[0]
    print("apk:", apk)
    install = adb("install", "-r", apk, timeout=300)
    print((install.stdout + install.stderr).strip()[:400])
    if "Success" not in (install.stdout + install.stderr):
        fail("the APK did not install")
    if f"package:{PACKAGE}" not in adb("shell", "pm", "list", "packages").stdout:
        fail(f"{PACKAGE} is not installed after the install reported Success")

    # A first-run state, on purpose: the point is what a new user sees, so any data a previous run left is cleared and
    # nothing is ever signed in.
    adb("shell", "pm", "clear", PACKAGE)
    for scale in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        adb("shell", "settings", "put", "global", scale, "0")

    launch()
    time.sleep(10)

    if FIRST_RUN_TITLE not in " ".join(screen_texts(dump())):
        fail(f"the first-run sheet «{FIRST_RUN_TITLE}» did not appear after a clear, so there is no first screen to review")
    index.append(capture("01-first-run"))

    leave = next((label for label in FIRST_RUN_LEAVE if find(dump(), label, clickable_only=False)), None)
    if not leave:
        seen = screen_texts(dump())
        fail(f"neither «{FIRST_RUN_LEAVE[0]}» nor «{FIRST_RUN_LEAVE[1]}» is on the first-run sheet; it says: {seen[:12]}")
    print("leaving the first-run sheet with:", leave)
    tap_label(leave)
    time.sleep(3)

    # The tabs are captured in the order a person would visit them, each named for the screen that is actually up.
    for position, (label, slug) in enumerate(NAV, start=2):
        tap_label(label)
        time.sleep(3)
        dismiss_sheet(slug, index)
        time.sleep(2)
        assert_tabs_visible(slug)
        index.append(capture(f"{len(index) + 1:02d}-{slug}"))

    # Pages inside «حسابي». Captured only when the account page offers the label; a page that is not reachable is
    # written into the index as missing rather than silently skipped.
    for labels, slug, must_say in ACCOUNT_PAGES:
        tap_label("حسابي")
        time.sleep(2)
        dismiss_sheet(slug, index)
        xml = dump()
        offered = [n["text"] for n in nodes(xml) if n["package"] == PACKAGE and n["clickable"]]
        index.append(f"(account page) | {slug} | offers: {' · '.join(offered[:14])}")
        label = next((candidate for candidate in labels if find(xml, candidate, clickable_only=False)), None)
        if not label:
            print(f"not reachable from «حسابي»: tried {labels}; the page offers {offered[:14]}")
            index.append(f"(no frame) | {slug} | not reachable from «حسابي»")
            continue
        tap_label(label)
        time.sleep(3)
        dismiss_sheet(slug, index)
        if must_say and must_say not in " ".join(screen_texts(dump())):
            index.append(f"(no frame) | {slug} | opened but the screen never says «{must_say}»")
            print(f"«{label}» opened without «{must_say}» on screen; no frame taken")
            continue
        index.append(capture(f"{len(index) + 1:02d}-{slug}"))

    # An offline frame, from the same install and still signed into nothing: airplane-mode states are what a user with
    # no connection actually sees, and they are the reachable error states this build can produce without any account.
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    adb("shell", "am", "force-stop", PACKAGE)
    time.sleep(2)
    launch()
    time.sleep(8)
    tap_label("الرئيسية")
    time.sleep(4)
    assert_tabs_visible("offline-home")
    index.append(capture(f"{len(index) + 1:02d}-offline-home"))
    adb("shell", "svc", "wifi", "enable")
    adb("shell", "svc", "data", "enable")

    (OUT / "index.txt").write_text("\n".join(index) + "\n", encoding="utf-8")
    print(f"\n{len(index)} entries, index written to {OUT / 'index.txt'}")
    print("NOT PROVEN HERE: that these screens look right. This captures pixels; judging them is a separate read.")


if __name__ == "__main__":
    main()
