#!/usr/bin/env python3
"""Static gate: a preferences file is either sealed on both sides or raw on both sides.

The bug this exists for (19 Dec 2026): a hand-resolved merge left `PrayerWidgetProvider`
reading its snapshot with `getSharedPreferences` while `PrayerWidgetPush` wrote the same
file through `SealedPrefs`. The widget then parsed ciphertext as JSON, the parse failed, and
it drew its default state over a snapshot that was there. Nothing in the build or the tests
noticed: both sides compiled, and the failure only shows on a device.

So the rule is mechanical: resolve the preferences file name on every `getSharedPreferences`
call and on every `SealedPrefs.of` call, and refuse the tree when one file name appears on
both sides. Deliberate raw reads (the migration reads the old plain file on purpose) are
listed in `scripts/seal-guard-allow.txt`, one `file  reason` line each.

Exit code 0 = clean. Exit code 1 = the tree must not be pushed.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app" / "src" / "main"
ALLOW = ROOT / "scripts" / "seal-guard-allow.txt"

CONST = re.compile(r'\b(?:const\s+)?val\s+([A-Za-z_]\w*)\s*=\s*"([^"]*)"')
RAW = re.compile(r'getSharedPreferences\(\s*([A-Za-z_][\w.]*|"[^"]*")\s*,')
SEALED = re.compile(r'SealedPrefs\.of\(\s*[^,]+,\s*([A-Za-z_][\w.]*|"[^"]*")\s*\)')


def literal(arg):
    return arg[1:-1] if arg.startswith('"') else None


def main():
    files = [p for p in SRC.rglob("*.kt")]
    consts = {}
    for path in files:
        text = path.read_text(encoding="utf-8", errors="ignore")
        consts[path] = dict(CONST.findall(text))

    def resolve(path, arg):
        value = literal(arg)
        if value is not None:
            return value
        if "." in arg:
            owner, name = arg.rsplit(".", 1)
            for candidate, table in consts.items():
                if candidate.stem == owner:
                    return table.get(name)
            return None
        return consts[path].get(arg)

    raw, sealed = {}, {}
    for path in files:
        text = path.read_text(encoding="utf-8", errors="ignore")
        for arg in RAW.findall(text):
            name = resolve(path, arg)
            if name:
                raw.setdefault(name, set()).add(path)
        for arg in SEALED.findall(text):
            name = resolve(path, arg)
            if name:
                sealed.setdefault(name, set()).add(path)

    allowed = set()
    if ALLOW.exists():
        for line in ALLOW.read_text(encoding="utf-8").splitlines():
            line = line.split("#", 1)[0].strip()
            if line:
                allowed.add(line)

    problems = []
    for name in sorted(set(raw) & set(sealed)):
        for path in sorted(raw[name]):
            rel = path.relative_to(ROOT).as_posix()
            if rel in allowed:
                continue
            writers = ", ".join(sorted(p.relative_to(ROOT).as_posix() for p in sealed[name]))
            problems.append(f"{rel}: reads preferences '{name}' raw, but {writers} writes it sealed")

    if problems:
        print("seal-guard: the same preferences file is sealed on one side and raw on the other:")
        for problem in problems:
            print("  " + problem)
        print("A sealed value read raw is ciphertext, not data: the screen draws its default over it.")
        return 1
    print(f"seal-guard: {len(raw)} preferences files read raw, {len(sealed)} written sealed, 0 crossed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
