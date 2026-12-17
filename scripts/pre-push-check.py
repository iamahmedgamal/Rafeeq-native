#!/usr/bin/env python3
"""Static gate that runs before every push (Ahmed's rule, 17 Dec 2026).

The two things a screenshot run has already failed on, caught here in a second instead of a
thirty-five minute build:

  1. `p.brandText` used in a file that never imported it -> compile error (run 50089306513).
  2. `Chrome.tr("...")` with a key that is missing from that Chrome's `en` map, or a key written
     in Latin words instead of the Arabic source string -> the English screen falls back to Arabic.

Exit code 0 = clean. Exit code 1 = the tree must not be pushed.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app" / "src" / "main" / "java"
THEME = SRC / "eg" / "rafeeq" / "app" / "ui" / "theme"

# Each i18n object: `val en: Map<String, String> = mapOf(...)` plus `fun tr(...)`.
CHROME = {}
for path in (SRC / "eg" / "rafeeq" / "app" / "i18n").glob("*.kt"):
    text = path.read_text(encoding="utf-8")
    if "fun tr(" not in text:
        continue
    body = text.split("val en: Map<String, String> = mapOf(", 1)
    keys = set()
    if len(body) == 2:
        for m in re.finditer(r'^\s*"((?:[^"\\]|\\.)*)"\s+to\s', body[1], re.M):
            keys.add(m.group(1))
    CHROME[path.stem] = keys

problems = []

# 1) brandText: used without its import. The definition itself and KDoc mentions do not count.
for path in SRC.rglob("*.kt"):
    text = path.read_text(encoding="utf-8")
    used = [
        line for line in text.splitlines()
        if re.search(r"\.brandText\b", line) and not line.strip().startswith(("//", "*", "/*"))
    ]
    if used and "import eg.rafeeq.app.ui.theme.brandText" not in text and THEME not in path.parents:
        problems.append(f"{path.relative_to(ROOT)}: p.brandText بلا import")

# 2) tr() keys: present in that Chrome's map, and written as the Arabic source (placeholders such
# as "{from} ← {to}" are not Latin words).
ARABIC = re.compile(r"[\u0600-\u06FF]")


def latin_only(key: str) -> bool:
    # An Arabic source key may carry a brand name ("رفيق Pro", "ملف PDF") and stays valid; a key
    # with no Arabic letter at all is written in Latin and has lost its Arabic source.
    plain = re.sub(r"\{[^}]*\}", "", key)  # a pure placeholder template ("{from} ← {to}") is fine
    return not ARABIC.search(key) and bool(re.search(r"[A-Za-z]", plain))

# A Kotlin string may be concatenated across lines ("..." + "..." ), so a key is read to its end.
CALL = re.compile(r'\b([A-Z][A-Za-z0-9]*)\.tr\(\s*')
checked = 0
for path in SRC.rglob("*.kt"):
    text = path.read_text(encoding="utf-8")
    for m in CALL.finditer(text):
        obj = m.group(1)
        if obj not in CHROME:
            continue
        rest = text[m.end():]
        parts, pos = [], 0
        while True:
            lit = re.match(r'"((?:[^"\\]|\\.)*)"\s*', rest[pos:])
            if not lit:
                break
            parts.append(lit.group(1))
            pos += lit.end()
            plus = re.match(r"\+\s*", rest[pos:])
            if not plus:
                break
            pos += plus.end()
        if not parts:
            continue  # a variable key: nothing to look up
        key = "".join(parts)
        checked += 1
        where = f"{path.relative_to(ROOT)}"
        if key not in CHROME[obj]:
            problems.append(f'{where}: {obj}.tr("{key[:60]}") — المفتاح مش في قاموس {obj}')
        elif latin_only(key):
            problems.append(f'{where}: {obj}.tr("{key}") — مفتاح لاتيني بلا نص عربي، لازم النص العربي المصدر')

# 3) A message map that points at a key the dictionary does not have shows Arabic in English mode.
MAPS = {
    "lanes/ProfileSaveErrors.kt": "LanesChrome",
}
for rel, chrome in MAPS.items():
    path = SRC / "eg" / "rafeeq" / "app" / rel
    if not path.exists():
        continue
    for m in re.finditer(r'"((?:[^"\\]|\\.)*)"\s+to\s+"((?:[^"\\]|\\.)*)"', path.read_text(encoding="utf-8")):
        target = m.group(2)
        if target not in CHROME.get(chrome, set()):
            problems.append(f"{rel}: \"{target[:50]}\" — مفيش ترجمة في {chrome}")

# 4) A Kotlin file whose `package` line comes after an `import` does not parse at all: the whole
# module stops at "Expecting a top level declaration" (run 50178012150, SchoolsScreen.kt:4:1 —
# a @file:OptIn block and one import landed above package). Only @file: annotations may sit
# above the package line; imports never may.
imports_before_package = 0
for path in list(SRC.rglob("*.kt")):
    lines = path.read_text(encoding="utf-8").split("\n")
    pkg = next((i for i, l in enumerate(lines) if l.startswith("package ")), None)
    if pkg is None:
        continue
    for l in lines[:pkg]:
        if l.startswith("import "):
            imports_before_package += 1
            problems.append(f"{path.relative_to(ROOT)}: import فوق سطر package — الملف ما بيتفسّرش")
            break

print(f"chrome objects: {len(CHROME)} | tr() keys checked: {checked} | files with import above package: {imports_before_package}")
if problems:
    print(f"FAILED: {len(problems)} مشكلة")
    for p in problems:
        print("  " + p)
    sys.exit(1)
print("ok")
