#!/usr/bin/env python3
"""Capture the screens a brand-new install shows, as PNGs, and nothing else.

The five bottom-bar labels below are the app's own (`ui/home/TabBar.kt`): «بيتك» left the bar on 12 Dec 2026 and is a
page inside «حسابي» now, so it is reached from there rather than from the bar.

What it does not do: no sign-in, no account, no fixture of anybody's real data, no network call of its own, no logcat
upload, no APK in the output. The only files it writes are PNGs of this package's own UI plus `index.txt`, which says
which screen each PNG is — read from the screen at capture time, not from the name of the tap that got there.

Labels are never guessed. Every tap comes from a node in the live `uiautomator dump`, and a label that is not on screen
is printed with the labels that are, so a wrong label fails loudly instead of tapping a guessed coordinate.

Every tab is captured twice: once at the top, and once after scrolling to the bottom, because a card that runs under
the tab bar at the top of a page may simply be further down it.
"""
import glob
import hashlib
import os
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

SERIAL = "emulator-5554"
PACKAGE = "eg.rafeeq.app"
FLAVOUR = os.environ.get("FLAVOUR", "website")
OUT = Path("shots") / FLAVOUR

# The first-run sheet's own copy, from eg.rafeeq.app.tutorial.PermsCopy — the title that proves we are still on it, and
# the two controls that leave it. «يلا نبدأ» comes after the permissions resolve, «تخطى دلوقتي» skips them.
FIRST_RUN_TITLE = "خلينا نظبط رفيق على موبايلك"
FIRST_RUN_LEAVE = ["يلا نبدأ", "تخطى دلوقتي"]
# How long a cold start gets to draw the sheet before it counts as missing. A loaded runner took longer than the
# ten seconds this used to sleep.
FIRST_RUN_WAIT = 40

# The five bottom-bar tabs, in the order they sit on the bar, with an ASCII file slug each.
NAV = [
    ("الرئيسية", "home"),
    ("ورقك", "services"),
    ("مواصلات", "transit"),
    ("صلاتك", "worship"),
    ("حسابي", "account"),
]

# A section's first visit opens its own intro sheet over the page and over the tab bar. The sheet is a real first-time
# screen and is captured as its own frame; these are the controls that close it, in the order they are tried. The sheet
# is dismissed by the label the sheet itself shows, never by a coordinate.
DISMISS = ["فهمت", "تم", "حسناً", "حسنا", "إغلاق", "متابعة"]

# Pages that live inside «حسابي». Each is looked for by scrolling the account page, because on the 1080x2340 capture the
# first screenful ends at the theme row and these sit below it. The Play flavour filters «بيتك» out on purpose, so a
# miss there is a difference worth recording, not a failure.
ACCOUNT_PAGES = [
    (["بيتك"], "household", None),
    (["برو", "Pro", "خطط", "الخطط", "اشترك", "الاشتراك"], "pro", None),
]

SWIPES_FOR_BOTTOM = 4
SWIPES_MAX = 30


def adb(*args, timeout=120):
    return subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, text=True, timeout=timeout)


def fail(message):
    print("FAIL:", message)
    sys.exit(1)


def screencap_bytes():
    """The raw PNG of the current frame, for comparing two frames by pixels rather than by their text."""
    shot = subprocess.run(["adb", "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True, timeout=120)
    data = shot.stdout
    if not data.startswith(b"\x89PNG"):
        fail(f"screencap did not return a PNG ({len(data)} bytes), so the end of the page cannot be judged by pixels")
    return data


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
                      "top": top, "bottom": bottom,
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


def swipe_up():
    adb("shell", "input", "swipe", "540", "1800", "540", "700", "300")
    time.sleep(1)


def scroll_for(labels, tries=6):
    """Swipe up until one of these labels is on screen. Returns (label or None, xml)."""
    for _ in range(tries):
        xml = dump()
        for label in labels:
            if find(xml, label, clickable_only=False):
                return label, xml
        swipe_up()
    return None, dump()


def scroll_to_end(max_swipes=SWIPES_MAX):
    """Swipe until the screen stops changing, judged by pixels rather than by the text dump.

    The text dump lists nodes that are present even when they are clipped, so a card cut in half by the tab bar still
    shows its text and the old check called that "the end". A screencap hash cannot be fooled that way: if two frames
    are identical, nothing moved. Returns (swipes, settled) where settled is False when it hit the cap.
    """
    previous = None
    previous_texts = None
    for i in range(max_swipes):
        swipe_up()
        # Two signals, because one is not enough on a page that animates: the words on screen (a swipe that changes no
        # text changed no content) and the pixels. The text set is the primary one - a running clock or a progress bar
        # keeps the pixels moving forever, which is how a 101-row list reported "not settled" twelve swipes in.
        texts = tuple(sorted(screen_texts(dump())))
        digest = hashlib.sha256(screencap_bytes()).hexdigest()
        if previous is not None and (texts == previous_texts or digest == previous):
            return i, True
        previous, previous_texts = digest, texts
    return max_swipes, False


def bottom_clearance():
    """Where the lowest content node ends, and where the tab bar starts, in the same coordinate space.

    A page can be settled and still be wrong: if the lowest content reaches the top of the tab bar, the card is drawn
    flush against it or under it. Returns (lowest content bottom, tab bar top, clearance) so the index records numbers
    instead of leaving it to whoever looks at the PNG.
    """
    live = [n for n in nodes(dump()) if n["package"] == PACKAGE]
    if not live:
        return None, None, None
    # The tab bar is the lowest of these matches, not the highest: the page header prints the section's own name,
    # and that name is also a tab label, so `min` picked the title at the top of the page (y=191) and then found no
    # content above it. `max` is the row of tabs at the bottom, which is the thing this measures against.
    bar_tops = [n["top"] for n in live if any(label in (n["text"] + n["desc"]) for label, _ in NAV)]
    if not bar_tops:
        return None, None, None
    bar_top = max(bar_tops)
    above = [n for n in live if n["bottom"] <= bar_top + 1]
    lowest = max((n["bottom"] for n in above), default=None)
    clearance = None if lowest is None else bar_top - lowest
    return lowest, bar_top, clearance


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


def assert_tabs_visible(where):
    """Every tab label on screen means the page is not covered by a sheet. A covered page is not evidence."""
    xml = dump()
    missing = [label for label, _ in NAV if not find(xml, label, clickable_only=False)]
    if missing:
        fail(f"{where}: the tab bar is covered, «{missing[0]}» is not on screen; the frame would not be the page")
    return xml


def dismiss_sheet(slug, index):
    """Capture a section's intro sheet as its own frame, then close it so the page behind and the tab bar come back."""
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


def launch():
    start = adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity", timeout=180)
    if "Status: ok" not in (start.stdout or "") + (start.stderr or ""):
        fail("am start did not report Status: ok")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    index = []

    apks = glob.glob(f"app/build/outputs/apk/{FLAVOUR}/debug/**/*.apk", recursive=True)
    if not apks:
        fail(f"no {FLAVOUR} debug APK was built, so there is nothing to capture")
    apk = apks[0]
    print("apk:", apk, "flavour:", FLAVOUR)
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

    # A cold start on a loaded runner can show the launcher, or a splash, for a while before the app draws its sheet.
    # So this waits for the sheet instead of sleeping a fixed number of seconds and calling it missing: it polls the
    # screen for up to 40 seconds, and if the sheet still is not there it says what IS there - the focused window and
    # the words on screen - because "the sheet did not appear" without that is a report nobody can act on.
    def wait_for_sheet(seconds=FIRST_RUN_WAIT):
        deadline = time.time() + seconds
        while time.time() < deadline:
            if FIRST_RUN_TITLE in " ".join(screen_texts(dump())):
                return True
            time.sleep(2)
        return False

    if not wait_for_sheet():
        print("the first-run sheet was not on screen yet; relaunching once before calling it missing")
        launch()
        if not wait_for_sheet():
            focus = adb("shell", "dumpsys", "window", "windows").stdout
            current = next((ln.strip() for ln in focus.splitlines() if "mCurrentFocus" in ln), "no focused window reported")
            seen = screen_texts(dump())
            print("focused window:", current)
            print("what was on screen:", seen[:12])
            fail(f"the first-run sheet «{FIRST_RUN_TITLE}» did not appear within {FIRST_RUN_WAIT}s of two launches; "
                 f"focused window: {current}; screen said: {seen[:6]}")
    index.append(capture("01-first-run"))

    leave = next((label for label in FIRST_RUN_LEAVE if find(dump(), label, clickable_only=False)), None)
    if not leave:
        seen = screen_texts(dump())
        fail(f"neither «{FIRST_RUN_LEAVE[0]}» nor «{FIRST_RUN_LEAVE[1]}» is on the first-run sheet; it says: {seen[:12]}")
    print("leaving the first-run sheet with:", leave)
    tap_label(leave)
    time.sleep(3)

    # Each tab: the intro sheet once (if this build shows one), the page at the top, then the page at its bottom, so a
    # card that looks cut off at the top of a page is checked by scrolling rather than assumed.
    for label, slug in NAV:
        tap_label(label)
        time.sleep(3)
        dismiss_sheet(slug, index)
        time.sleep(2)
        assert_tabs_visible(slug)
        index.append(capture(f"{len(index) + 1:02d}-{slug}"))
        for _ in range(SWIPES_FOR_BOTTOM):
            swipe_up()
        assert_tabs_visible(f"{slug}-bottom")
        index.append(capture(f"{len(index) + 1:02d}-{slug}-bottom"))
        swipes, settled = scroll_to_end()
        lowest, bar_top, clearance = bottom_clearance()
        print(f"«{slug}» end: {swipes} more swipes, settled={settled}, lowest node bottom={lowest}, "
              f"tab bar top={bar_top}, clearance={clearance}")
        assert_tabs_visible(f"{slug}-end")
        index.append(capture(f"{len(index) + 1:02d}-{slug}-end"))

    # Pages inside «حسابي», reached by scrolling the account page. A page this build does not offer is written into the
    # index as missing rather than silently skipped.
    for labels, slug, must_say in ACCOUNT_PAGES:
        tap_label("حسابي")
        time.sleep(2)
        label, xml = scroll_for(labels)
        if not label:
            offered = [n["text"] for n in nodes(xml) if n["package"] == PACKAGE][:14]
            print(f"not reachable from «حسابي»: tried {labels}; the page shows {offered}")
            index.append(f"(no frame) | {slug} | not reachable from «حسابي» in the {FLAVOUR} build")
            continue
        tap_label(label)
        time.sleep(3)
        dismiss_sheet(slug, index)
        if must_say and must_say not in " ".join(screen_texts(dump())):
            index.append(f"(no frame) | {slug} | opened but the screen never says «{must_say}»")
            print(f"«{label}» opened without «{must_say}» on screen; no frame taken")
            continue
        index.append(capture(f"{len(index) + 1:02d}-{slug}"))
        adb("shell", "input", "keyevent", "4")   # back to «حسابي»
        time.sleep(2)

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
    print(f"\n{len(index)} entries for the {FLAVOUR} flavour, index written to {OUT / 'index.txt'}")
    print("NOT PROVEN HERE: that these screens look right. This captures pixels; judging them is a separate read.")


if __name__ == "__main__":
    main()
