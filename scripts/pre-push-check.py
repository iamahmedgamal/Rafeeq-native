#!/usr/bin/env python3
"""Static gate that runs before every push (Ahmed's rule, 17 Dec 2026).

The two things a screenshot run has already failed on, caught here in a second instead of a
thirty-five minute build:

  1. A Roles.kt extension property (`p.brandText`, `p.goldText`, ...) used in a file
     that never imported it -> compile error (run 50089306513, and twice since).
  2. `Chrome.tr("...")` with a key that is missing from that Chrome's `en` map, or a key written
     in Latin words instead of the Arabic source string -> the English screen falls back to Arabic.
  3. ProfileSaveErrors keyed by anything but a stable server code, matching/showing raw server
     text, or pointing at a message key HomeProfileChrome does not have.
  6. Matching vocabulary (Regex/synonyms) and source data (station keys, devotional texts)
     counted as translation debt, or wrapped in tr() — those files carry an `i18n-exempt:`
     marker and are registered below; the marker and the registry must agree.

Exit code 0 = clean. Exit code 1 = the tree must not be pushed.
"""
import pathlib
import re
import subprocess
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

# 1) Roles.kt extension properties: used without their explicit import. They do NOT
# arrive via LocalRafeeq; this broke compile three times (brandText, goldText in
# WorshipScreen, MemberAvatarChip). The definition itself and KDoc mentions do not
# count, and neither do same-named members of other types (intent.action,
# Result.failure, FailureText.failureText).
ROLE_PROPS = re.findall(
    r"val RafeeqPalette\.(\w+)",
    (THEME / "Roles.kt").read_text(encoding="utf-8"),
)
# frame.action = the radio widget's own state field (RadioWidgetProvider), not the palette role.
ROLE_FALSE_FRIENDS = ("intent?.action", "intent.action", "frame.action", "Result.failure", "FailureText.failureText")
for path in SRC.rglob("*.kt"):
    if THEME in path.parents:
        continue
    text = path.read_text(encoding="utf-8")
    if "import eg.rafeeq.app.ui.theme.*" in text:
        continue
    # String literals do not count either ("...notif.action.PLAY_ADHAN").
    lines = [
        re.sub(r'"(?:[^"\\]|\\.)*"', '""', line)
        for line in text.splitlines()
        if not line.strip().startswith(("//", "*", "/*"))
    ]
    for prop in ROLE_PROPS:
        # A file that declares the name itself is using its own member, not the palette property: ReplanSteps.Attempt
        # has `val failure: String`, and `attempt(block).failure` was reported as a palette use with no import on a
        # clean head. A gate that fails before any change teaches everyone to skip it, so the rule asks the file
        # first instead of asking for an import that would never be used.
        if re.search(r"\bval " + prop + r"\s*:", text):
            continue
        used = [
            line for line in lines
            if re.search(r"\." + prop + r"\b", line)
            and not any(friend in line for friend in ROLE_FALSE_FRIENDS)
        ]
        if used and f"import eg.rafeeq.app.ui.theme.{prop}" not in text:
            problems.append(f"{path.relative_to(ROOT)}: p.{prop} بلا import")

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
#    ProfileSaveErrors is keyed by the server's stable `code` only: a key that is not a code
#    (Arabic message text, say) or any matching/reading of raw server text is a defect, because
#    a server wording change would silently break the mapping or leak untranslated text.
#    A missing map file is a problem, never a silent skip (an earlier entry pointed at a
#    path and dictionary that do not exist, and this whole check quietly did nothing).
MAPS = {
    "profile/ProfileSaveErrors.kt": "HomeProfileChrome",
}
for rel, chrome in MAPS.items():
    path = SRC / "eg" / "rafeeq" / "app" / rel
    if not path.exists():
        problems.append(f"{rel}: ملف خريطة رسائل مش موجود — حدّث MAPS في pre-push-check")
        continue
    text = path.read_text(encoding="utf-8")
    for m in re.finditer(r'"((?:[^"\\]|\\.)*)"\s+to\s+"((?:[^"\\]|\\.)*)"', text):
        code, target = m.group(1), m.group(2)
        if not re.fullmatch(r"[a-z][a-z0-9_]*", code):
            problems.append(f'{rel}: "{code[:50]}" — مفتاح الخريطة لازم كود سيرفر ثابت، مش نص رسالة')
        if target not in CHROME.get(chrome, set()):
            problems.append(f"{rel}: \"{target[:50]}\" — مفيش ترجمة في {chrome}")
    for pat, why in (
        (r"\.startsWith\(", "مطابقة بداية نص"),
        (r'optString\("(?:error|message|msg)"\)', "قراءة نص رسالة السيرفر"),
    ):
        if re.search(pat, text):
            problems.append(f"{rel}: {why} — الأكواد الثابتة بس، نص السيرفر ما يتماتش ولا يتعرض")


# 4) Kotlin file order: @file: annotations first, then package, then imports.
#    An import above package does not parse at all (SchoolsScreen.kt, twice).
for path in SRC.rglob("*.kt"):
    lines = path.read_text(encoding="utf-8").splitlines()
    pkg = next((i for i, l in enumerate(lines) if l.startswith("package ")), None)
    if pkg is None:
        problems.append(f"{path.relative_to(ROOT)}: مفيش package")
        continue
    for l in lines[:pkg]:
        s = l.strip()
        if s.startswith("import "):
            problems.append(f"{path.relative_to(ROOT)}: import فوق package — الملف مش هيتفسّر")
        elif s and not s.startswith(("//", "/*", "*", "@file:")):
            problems.append(f"{path.relative_to(ROOT)}: سطر قبل package مش @file: {s[:50]}")

# 5) const val cannot call tr(); a when branch that lost its condition after
#    tr() wrapping leaves a dangling expression (SuperJetText.kt).
for path in SRC.rglob("*.kt"):
    lines = path.read_text(encoding="utf-8").splitlines()
    for i, l in enumerate(lines):
        if re.search(r"\bconst\s+val\b.*\.tr\(", l):
            problems.append(f"{path.relative_to(ROOT)}:{i+1}: const val ملفوف في tr()")
        # branch condition alone on a line, arrow never comes
        if re.match(r'^\s*"(?:[^"\\]|\\.)*"\s*$', l) and i + 1 < len(lines) and "->" not in lines[i+1]:
            prev = lines[i-1].strip() if i else ""
            if "when" in prev and prev.endswith("{"):
                problems.append(f"{path.relative_to(ROOT)}:{i+1}: فرع when فقد شرطه/سهمه")

# 6) Matching vocabulary and source data are not translation debt. Regex patterns and synonym
#    lists match the user's own words; station names in MetroMapPixels are lookup keys; the
#    daily deck is the devotional source text itself. Wrapping any of that in tr() breaks the
#    match/lookup or replaces the sourced text, and counting its Arabic literals as untranslated
#    inflates the debt with strings that must stay Arabic. Each file declares itself with an
#    `i18n-exempt: <kind>` marker; this registry and the markers must agree, the exempt literal
#    count is reported separately from the tr() count, and tr() is refused where it can only
#    mean a pattern/key/text got translated. AssistantGuidance is the one mixed file: its
#    patterns are exempt, its answer sentences are copy and stay in tr() (checked in section 2),
#    so only tr() inside a Regex is refused there.
EXEMPT = {
    "assistant/AssistantGuidance.kt": "matching-data",
    "transit/TripPlanner.kt": "matching-data",
    "search/SearchAliases.kt": "matching-data",
    "transit/MetroMapPixels.kt": "data",
    "cards/DailyCardDeck.kt": "data",
}
NO_TR = set(EXEMPT) - {"assistant/AssistantGuidance.kt"}
exempt_literals = 0
for rel, kind in EXEMPT.items():
    path = SRC / "eg" / "rafeeq" / "app" / rel
    if not path.exists():
        problems.append(f"{rel}: ملف معفى من عدّاد الترجمة مش موجود — حدّث سجل الإعفاء في pre-push-check")
        continue
    text = path.read_text(encoding="utf-8")
    if f"i18n-exempt: {kind}" not in text:
        problems.append(f"{rel}: مفيش تعليق i18n-exempt: {kind} — الإعفاء لازم يكون معلن في الملف")
    # Arabic literals that are themselves tr() keys are translation source, not exempt data
    # (AssistantGuidance's answer sentences); everything else Arabic here is matching/data.
    exempt_literals += sum(
        1 for m in re.finditer(r'(?<!\.tr\()"(?:[^"\\]|\\.)*"', text) if ARABIC.search(m.group(0))
    )
    if rel in NO_TR and re.search(r"\.tr\(", text):
        problems.append(f"{rel}: tr() في ملف داتا/مطابقة معفى — الأنماط والمفاتيح والنصوص المصدر ما تترجمش")
    for i, line in enumerate(text.splitlines(), 1):
        if "Regex(" in line and ".tr(" in line:
            problems.append(f"{rel}:{i}: tr() جوه Regex — النمط ما يترجمش")



def _in_top_level_fun(lines, idx):
    """True when idx sits inside a top-level fun (local funs live there), not a class/object."""
    for k in range(idx - 1, -1, -1):
        l = lines[k]
        if re.match(r'^(?:@Composable\s+)?(?:private |internal |public )?(?:suspend )?fun \w+', l):
            return True
        if re.match(r'^(?:private |internal |public )?(?:class|object|interface|enum class|sealed class|data class)\b', l):
            return False
    return False

COMPOSABLES = set()
for _p in SRC.rglob("*.kt"):
    for _m in re.finditer(r'@Composable\s+(?:internal |private |public )?fun (\w+)', _p.read_text(encoding="utf-8")):
        COMPOSABLES.add(_m.group(1))

# 7) Compile patterns a textual scan missed (b444e081, Instinct build):
#    a) expression-body fun (`= try {`) containing a bare `return` — Kotlin refuses it;
#       use a block body. `return@label` is fine.
#    b) a local fun called before its declaration in the same function scope
#       (openCard -> openCardById declared below it) — local funs are not hoisted.
#    c) a @Composable callee (routeArrow) invoked inside a plain local fun (label);
#       hoist the composable call into a val in the composable scope first.
for path in SRC.rglob("*.kt"):
    lines = path.read_text(encoding="utf-8").splitlines()
    for i, l in enumerate(lines):
        m = re.match(r'^(\s*)(?:private |internal |protected |public )?(?:suspend )?fun \w+\(.*\)[^=]*=\s*(?:try|run|let|also|apply|with)\b', l)
        if m:
            indent = len(m.group(1))
            depth = l.count('{') - l.count('}')
            for j in range(i + 1, min(i + 60, len(lines))):
                if depth <= 0:
                    break
                depth += lines[j].count('{') - lines[j].count('}')
                if re.search(r'(?<![\w@])return(?![@\w])', lines[j]):
                    problems.append(f"{path.relative_to(ROOT)}:{i+1}: expression body فيه return — لازم block body")
                    break
    # local funs: indent >= 4 inside a function body is approximated by declarations
    # whose name is called on an earlier line at deeper-or-equal indent in same file,
    # excluding member funs (class-level, indent 4 with a class/object header above is
    # hard to tell apart, so only flag when the call sits inside another local fun).
    decls = {}
    for i, l in enumerate(lines):
        m = re.match(r'^(\s+)fun (\w+)\(', l)
        if m and len(m.group(1)) >= 4:
            decls.setdefault(m.group(2), []).append(i)
    for name, idxs in decls.items():
        first = idxs[0]
        for i in range(first):
            if re.search(r'\bfun ' + name + r'\b', lines[i]):
                continue
            if re.search(r'(?<![\w.])' + name + r'\s*\(', lines[i]) and re.match(r'^\s+fun \w+\(', lines[i]) and _in_top_level_fun(lines, i) and _in_top_level_fun(lines, first):
                problems.append(f"{path.relative_to(ROOT)}:{i+1}: {name} متنادية قبل تعريفها المحلي سطر {first+1} — رتّب التعريف قبل النداء")
    # composable callees defined in-tree
    # (collected once below via COMPOSABLES)

for path in SRC.rglob("*.kt"):
    lines = path.read_text(encoding="utf-8").splitlines()
    for i, l in enumerate(lines):
        m = re.match(r'^(\s+)fun (\w+)\(', l)
        if not m or '@Composable' in l or (i and '@Composable' in lines[i-1]):
            continue
        # only local funs (inside a composable/function): indent >= 4 and not class member
        # approximated by requiring a @Composable fun above in the file before it
        if not _in_top_level_fun(lines, i):
            continue
        body = l
        # single-line expression body or following lines until closing at same indent
        for callee in COMPOSABLES:
            if callee != m.group(2) and re.search(r'(?<![\w.])' + callee + r'\s*\(', body):
                problems.append(f"{path.relative_to(ROOT)}:{i+1}: {m.group(2)} بتنادي @Composable {callee} وهي مش composable — ارفع النداء لـval بره")

# 7. A preferences file sealed on one side and read raw on the other. A sealed value read raw is
#    ciphertext, not data: the parse fails and the screen draws its default over it (the widget
#    snapshot, 19 Dec 2026). scripts/seal-guard.py resolves every prefs file name on both sides.
_seal = subprocess.run([sys.executable, str(ROOT / "scripts" / "seal-guard.py")], capture_output=True, text=True)
for line in _seal.stdout.splitlines():
    if line.startswith("  "):
        problems.append("seal-guard: " + line.strip())

# 8. The seal's list of preferences files against the files the code actually seals. A name spelled
#    differently from the store's own constant (`transportPrices` vs `transport_prices`) leaves the real
#    file outside the sweep while the list looks complete, and the test that repeated the same string
#    agreed with it. scripts/seal-list-guard.py compares both directions.
_list = subprocess.run([sys.executable, str(ROOT / "scripts" / "seal-list-guard.py")], capture_output=True, text=True)
for line in _list.stdout.splitlines():
    if line.startswith("  "):
        problems.append("seal-list-guard: " + line.strip())

print(f"chrome objects: {len(CHROME)} | tr() keys checked: {checked} | "
      f"exempt matching/data literals (not translation debt): {exempt_literals}")
if problems:
    print(f"FAILED: {len(problems)} مشكلة")
    for p in problems:
        print("  " + p)
    sys.exit(1)
print("ok")
