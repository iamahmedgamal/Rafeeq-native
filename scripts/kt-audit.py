#!/usr/bin/env python3
"""Find what a Kotlin patch removed but the tree still names - the failures a compile reports, found without one.

Why this exists (20 Dec 2026): a patch removed the train-fare pack and left two imports and one function behind. The
tests passed and the compile stopped:

    e: LiveSeatsCards.kt:38:30 Unresolved reference: trainfares
    e: LiveSeatsCards.kt:279:27 Unresolved reference: TrainFareLookup
    e: TransitLiveWiring.kt:11:30 Unresolved reference: trainfares

The grep that was supposed to catch it looked for `TrainFares.` - so it saw the class and missed the lowercase package
`eg.rafeeq.app.transit.trainfares`, which is where two of the three errors were. This script matches the bare token,
case-insensitively, at word boundaries, over the whole tree.

Usage:
  python3 scripts/kt-audit.py trainfares,TrainFareLookup,TrainFareLine
  python3 scripts/kt-audit.py TrainFareTable --tree ../Rafeeq-native

Exit 1 when a line of CODE still names a symbol. A hit inside a comment or in scripts/muse-merge-allow.txt is
reported as such and does not fail the run: those are notes about the removal, not references to it.
"""
import argparse, pathlib, re, sys

TEXT = {".kt", ".kts", ".java", ".xml", ".json", ".py", ".txt", ".md", ".pro"}
SKIP = {".git", "build", ".gradle", "node_modules"}
# The published price chunks name hundreds of origins; a symbol search there is noise, not a reference.
SKIP_PATH = ("assets/data/transportPrices",)
# This file and its sibling quote the symbols they search for, in their own usage notes. Searching themselves turns
# every example into a hit, so they are the one place excluded by name.
SKIP_FILE = ("scripts/kt-audit.py", "scripts/kt-enum-audit.py")


def hits(tree: pathlib.Path, symbol: str):
    pattern = re.compile(r"(?<![A-Za-z0-9_])" + re.escape(symbol) + r"(?![A-Za-z0-9_])", re.I)
    for path in sorted(tree.rglob("*")):
        if not path.is_file() or path.suffix.lower() not in TEXT:
            continue
        if any(part in SKIP for part in path.parts):
            continue
        rel = str(path.relative_to(tree))
        if any(s in rel for s in SKIP_PATH) or rel in SKIP_FILE:
            continue
        try:
            lines = path.read_text(encoding="utf-8", errors="ignore").splitlines()
        except OSError:
            continue
        for number, line in enumerate(lines, 1):
            if pattern.search(line):
                yield rel, number, line.strip()


def kind(rel: str, line: str) -> str:
    if line.lstrip().startswith(("//", "*", "/*")):
        return "comment"
    if "muse-merge-allow" in rel:
        return "allowlist"
    return "CODE"


def main() -> int:
    parser = argparse.ArgumentParser(description="Find references a Kotlin patch left behind.")
    parser.add_argument("symbols", help="comma-separated names, e.g. trainfares,TrainFareLine")
    parser.add_argument("--tree", default=str(pathlib.Path(__file__).resolve().parent.parent),
                        help="tree to search (default: this repo)")
    args = parser.parse_args()
    tree = pathlib.Path(args.tree).resolve()
    hard = soft = 0
    for symbol in [s for s in args.symbols.split(",") if s]:
        found = list(hits(tree, symbol))
        print(f"\n== {symbol}: {len(found)} hit(s)")
        for rel, number, line in found:
            k = kind(rel, line)
            hard += k == "CODE"
            soft += k != "CODE"
            print(f"  [{k}] {rel}:{number}: {line[:160]}")
    print(f"\nCODE hits (a compiler stops here): {hard} | comment/allowlist hits: {soft}")
    return 1 if hard else 0


if __name__ == "__main__":
    sys.exit(main())
