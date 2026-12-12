#!/usr/bin/env python3
"""Install the debug website APK on the running emulator, launch it, and assert the facts this stage can prove.

No uploaded artifact: every check prints here and the job's colour carries the verdict. No signing key, no Play, no
network call from the app's own code path, and no fixture of anybody's real data.

What this proves today: the APK installs, the package is the one the store serves (eg.rafeeq.app), the version the
build claims is the version the package manager reports, the app reaches a resumed activity, and nothing fatal lands
in the log while it starts. Screen-level assertions for the Plans entry, the updater wall, the vault PIN field and the
flavour difference are the next increment, and are deliberately not faked here.
"""
import glob
import subprocess
import sys
import time

SERIAL = "emulator-5554"
PACKAGE = "eg.rafeeq.app"
EXPECTED_VERSION = "2.11.0"


def adb(*args, timeout=120):
    return subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, text=True, timeout=timeout)


def fail(message):
    print("FAIL:", message)
    sys.exit(1)


def main():
    apks = glob.glob("app/build/outputs/apk/website/debug/**/*.apk", recursive=True)
    if not apks:
        fail("no website debug APK was built")
    apk = apks[0]
    print("apk:", apk)

    install = adb("install", "-r", apk, timeout=300)
    print(install.stdout.strip() or install.stderr.strip())
    if install.returncode != 0 or "Success" not in (install.stdout + install.stderr):
        fail("the APK did not install")

    packages = adb("shell", "pm", "list", "packages").stdout
    if f"package:{PACKAGE}" not in packages:
        fail(f"{PACKAGE} is not installed")

    dump = adb("shell", "dumpsys", "package", PACKAGE).stdout
    version = ""
    for line in dump.splitlines():
        if "versionName=" in line:
            version = line.split("versionName=")[1].split()[0]
            break
    print("versionName:", version)
    if version != EXPECTED_VERSION:
        fail(f"the package reports {version or 'no version'}, the build claims {EXPECTED_VERSION}")

    adb("logcat", "-c")
    start = adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity", timeout=180)
    print((start.stdout or start.stderr).strip()[:400])
    if "Status: ok" not in (start.stdout or "") and "Status: ok" not in (start.stderr or ""):
        fail("am start did not report Status: ok")
    time.sleep(12)

    # `mResumedActivity` is the older field name; API 34 prints `ResumedActivity:` and `topResumedActivity`. Both are
    # read here rather than assuming one, and the line is printed so a failure shows what was actually in front.
    resumed = adb("shell", "dumpsys", "activity", "activities").stdout
    lines = [l.strip() for l in resumed.splitlines() if "ResumedActivity" in l]
    print("resumed lines:", lines[:2])
    if not any(PACKAGE in l for l in lines):
        fail("the app is not the resumed activity")

    # A launched activity is not a drawn screen. The dump says the UI actually rendered, and that what is on screen
    # belongs to this package: an empty or foreign tree fails here instead of passing as a green smoke test.
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", timeout=120)
    dump_xml = adb("shell", "cat", "/sdcard/ui.xml").stdout
    if f'package="{PACKAGE}"' not in dump_xml:
        fail("the UI dump carries no node from this package")
    texts = [t for t in __import__("re").findall(r'text="([^"]*)"', dump_xml) if t.strip()]
    print("rendered text nodes:", len(texts), "| first:", texts[:3])
    if not texts:
        fail("the screen rendered no text at all")

    # Only a crash in this package counts. The buffer also carries other processes, and failing on one of those would
    # report a system process's crash as this app's.
    log = adb("logcat", "-d").stdout
    lines = log.splitlines()
    crashes = []
    for i, line in enumerate(lines):
        if "FATAL EXCEPTION" in line:
            block = "\n".join(lines[i:i + 8])
            if PACKAGE in block:
                crashes.append(block)
    if crashes:
        print("\n---\n".join(crashes[:2]))
        fail(f"{len(crashes)} fatal exception(s) from {PACKAGE} while starting")

    print("OK: installed, version matches, activity resumed, screen rendered, no fatal exception")
    print("NOT PROVEN HERE: tapping the Plans entry, the updater wall, the vault PIN field and the flavour difference.")


if __name__ == "__main__":
    main()
