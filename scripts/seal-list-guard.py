#!/usr/bin/env python3
"""Static gate: the seal's list of preferences files matches the files the code actually uses.

Why this exists (19 Dec 2026): the list said `transport_prices` while the store's own constant says
`transportPrices`. The list looked complete, the test repeated the same wrong string, and
`seal-guard.py` passed — it counts the sides of a file, not whether the file is in the list. The real
file was outside the sweep (old plain values would never be sealed) and a device holding only that file
would look new instead of locked out.

So the check is mechanical, in both directions:

  * every preferences file the app writes through `SealedPrefs.of(...)` or `PrefsStore(...)` must be in
    the list, or its values are never swept and a locked-out device is not recognised;
  * every name in the list must be a file the code actually uses, or the list claims coverage it does
    not have.

File names are resolved the way the compiler would: a string literal as itself, `PREFS` as the
`const val PREFS = "..."` in the same file, `Owner.PREFS` as the constant in `Owner.kt`.

Exit code 0 = clean. Exit code 1 = the tree must not be pushed.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app" / "src" / "main"
SEAL_DIR = SRC / "java" / "eg" / "rafeeq" / "app" / "storage" / "seal"

CONST = re.compile(r'\b(?:const\s+)?val\s+([A-Za-z_]\w*)\s*=\s*"([^"]*)"')
SEALED = re.compile(r'SealedPrefs\.of\(\s*[^,]+,\s*([A-Za-z_][\w.]*|"[^"]*")\s*\)')
STORE = re.compile(r'\bPrefsStore\(\s*([A-Za-z_][\w.]*|"[^"]*")\s*(,|\))')
LIST_STRING = re.compile(r'"([^"]*)"')


def list_literal(text, marker):
    """The strings inside the `listOf(...)` that starts on the line holding [marker].

    Line-based on purpose: a comment inside the list may hold parentheses ("the prayer snapshot
    (place, times)"), which a regex would take for the end of the list and then report names as missing.
    """
    lines = text.splitlines()
    start = next((i for i, line in enumerate(lines) if marker in line and "listOf(" in line), None)
    if start is None:
        return None
    out = []
    for line in lines[start:]:
        code = line.split("//", 1)[0]
        out.extend(LIST_STRING.findall(code))
        if code.strip().endswith(")"):
            break
    return set(out)


def resolve(path, arg, consts):
    if arg.startswith('"'):
        return arg[1:-1]
    if "." in arg:
        owner, name = arg.rsplit(".", 1)
        for candidate, table in consts.items():
            if candidate.stem == owner:
                return table.get(name)
        return None
    return consts[path].get(arg)


def main():
    files = [p for p in SRC.rglob("*.kt")]
    consts = {p: dict(CONST.findall(p.read_text(encoding="utf-8", errors="ignore"))) for p in files}

    # What the code seals. PrefsStore's default name counts: every lane that builds one writes it.
    used = set()
    for path in files:
        text = path.read_text(encoding="utf-8", errors="ignore")
        for arg in SEALED.findall(text):
            name = resolve(path, arg, consts)
            if name:
                used.add(name)
        for arg in STORE.findall(text):
            arg = arg[0]
            if arg.startswith('"'):
                used.add(arg[1:-1])
            elif arg == "applicationContext" or arg == "context" or arg == "app" or arg == "ctx":
                # PrefsStore(context) with no name argument: the class default.
                used.add("rafeeq_local")

    # The one list, and both files that point at it.
    lists = {}
    for name in ("SealMigration.kt", "SealPresence.kt"):
        path = SEAL_DIR / name
        text = path.read_text(encoding="utf-8", errors="ignore")
        lists[name] = list_literal(text, "val PREF_FILES")

    single = (SEAL_DIR / "SealedPrefsFiles.kt")
    if not single.exists():
        print("seal-list-guard: SealedPrefsFiles.kt is missing; the list must have one home")
        return 1
    listed = list_literal(single.read_text(encoding="utf-8"), "val ALL")
    if listed is None:
        print("seal-list-guard: SealedPrefsFiles.ALL is not a listOf(...) this script can read")
        return 1

    problems = []
    for name, own in lists.items():
        if own is not None and own != listed:
            problems.append(f"{name} carries its own list, which has drifted from SealedPrefsFiles.ALL")
    for name in sorted(used - listed):
        problems.append(f"the code seals preferences '{name}' but SealedPrefsFiles.ALL does not list it")
    for name in sorted(listed - used):
        problems.append(f"SealedPrefsFiles.ALL lists '{name}' but no code seals a preferences file by that name")
    if not listed:
        problems.append("SealedPrefsFiles.ALL is empty")

    if problems:
        print("seal-list-guard: the sweep's list and the code disagree:")
        for problem in problems:
            print("  " + problem)
        print("A file outside the list is never swept, and a device holding only it looks new, not locked out.")
        return 1
    print(f"seal-list-guard: {len(listed)} preferences files sealed in code, all listed, none invented")
    return 0


if __name__ == "__main__":
    sys.exit(main())
