#!/usr/bin/env python3
"""Generate app/src/main/assets/data/services.json from the web's src/data/services.js.

The app used to carry its own copy of the service catalogue, hand-edited, and the two drifted: the web removed
the four health services and the app kept selling them, while every correction made on the web since November
stopped at the deployment. This generator makes the web file the source and the app file the output, so the next
correction cannot stop halfway.

Usage:
  gen-services.py <path to services.js> [--out app/src/main/assets/data/services.json] [--check]

--check regenerates in memory and exits 1 when the committed file differs (the CI drift gate).

Two rules, both deliberate:
  * PRESERVED_APP_ONLY keeps four rows the web no longer has. Whether they belong in the app is an open decision
    (Ahmed's 11:22 voice note keeps «بيتك»/family/health out; a later note suggests health is only out of the Play
    build). Deleting rows a user may be relying on is not something a generator gets to decide, so they are kept
    BY NAME and the list says so.
  * Any other app-only row stops the run with the ids printed. A silent delete is the failure this file exists to
    prevent; a loud stop is a decision for a person.
"""
import json
import re
import sys

PRESERVED_APP_ONLY = [
    # Health rows the web removed and the app still ships. Kept by name until the health-scope decision is made —
    # NOT part of the web file, and not generated from it.
    "marriage-health-cert",
    "poison-centers",
    "state-treatment",
    "universal-health",
]


def load_web(path):
    raw = open(path, encoding="utf-8").read()
    body = raw.split("export const BUILTIN=", 1)[1]
    body = body.split("export const EMERGENCY", 1)[0].strip().rstrip(";")
    body = re.sub(r",(\s*[}\]])", r"\1", body)  # the web file carries trailing commas
    return json.loads(body)


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    src = argv[1]
    out = "app/src/main/assets/data/services.json"
    check = "--check" in argv
    if "--out" in argv:
        out = argv[argv.index("--out") + 1]

    web = load_web(src)
    # The output carries the sections this generator does not own (EMERGENCY, and any key added later), so the
    # template is the existing app file. A brand-new path reads the committed file instead.
    import os
    template = out if os.path.exists(out) else "app/src/main/assets/data/services.json"
    current = json.load(open(template, encoding="utf-8"))
    app_rows = current["BUILTIN"]
    app_by_id = {r["id"]: r for r in app_rows}
    web_ids = {r["id"] for r in web}

    app_only = [r["id"] for r in app_rows if r["id"] not in web_ids]
    unexpected = [i for i in app_only if i not in PRESERVED_APP_ONLY]
    if unexpected:
        print("REFUSED: the app has rows the web does not, and they are not in PRESERVED_APP_ONLY:")
        for i in unexpected:
            print("  " + i)
        print("Decide what happens to them, add them to PRESERVED_APP_ONLY with a reason, or remove them by hand.")
        return 1

    preserved = [app_by_id[i] for i in PRESERVED_APP_ONLY if i in app_by_id]
    merged = list(web) + preserved
    result = dict(current)
    result["BUILTIN"] = merged

    text = json.dumps(result, ensure_ascii=False, separators=(",", ":"))
    if check:
        committed = open(out, encoding="utf-8").read()
        if committed.strip() != text.strip():
            print(f"DRIFT: {out} does not match {src} ({len(merged)} rows would be written, {len(app_rows)} committed)")
            return 1
        print(f"in sync: {len(merged)} rows")
        return 0

    open(out, "w", encoding="utf-8").write(text)
    print(f"wrote {out}: {len(web)} from the web + {len(preserved)} preserved = {len(merged)} rows")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
