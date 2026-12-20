#!/usr/bin/env python3
"""Every `when` over an enum must name every constant, or say `else` - checked before the value that breaks it ships.

A patch that adds a constant to an enum changes the meaning of every `when` over it. Where the `when` is used as an
expression and names no `else`, Kotlin stops the build; where it is used as a statement it does not, and the new value
falls through silently - the worse of the two, because nothing reports it. Both cases are the same defect from here: a
value the code never decided about. So this prints, per block, how many branches it names against how many the enum
has, and fails only when a block is short and carries no `else`.

Only a block whose branches ARE the enum's constants is a `when` over the enum. A block that merely compares
`Enum.X ==` inside some other subject is not exhaustive-checked - counting it reports a defect that is not there
(the first version of this check did exactly that on TrainsScreens.kt:1370).

Usage:
  python3 scripts/kt-enum-audit.py ClassAvailability=AVAILABLE,SOLD_OUT,COUNTER_ZERO,UNCERTAIN
  python3 scripts/kt-enum-audit.py AvailabilityState=Available,SoldOut,Uncertain --tree ../Rafeeq-native

Exit 1 when a `when` is short and has no `else`.
"""
import argparse, pathlib, re, sys

SKIP = {".git", "build", ".gradle", "node_modules"}


def when_blocks(source: str):
    """Yield (offset, body) for every `when (...)` block, matching braces."""
    for match in re.finditer(r"\bwhen\s*\(", source):
        start = match.end() - 1
        depth = 0
        for i in range(start, len(source)):
            char = source[i]
            if char == "{":
                depth += 1
            elif char == "}":
                depth -= 1
                if depth == 0:
                    yield match.start(), source[start:i + 1]
                    break


def main() -> int:
    parser = argparse.ArgumentParser(description="Check every `when` over an enum covers its constants.")
    parser.add_argument("spec", help="EnumName=CONST1,CONST2,...")
    parser.add_argument("--tree", default=str(pathlib.Path(__file__).resolve().parent.parent),
                        help="tree to search (default: this repo)")
    args = parser.parse_args()
    if "=" not in args.spec:
        print("expected EnumName=CONST1,CONST2,...", file=sys.stderr)
        return 2
    enum, raw = args.spec.split("=", 1)
    consts = [c for c in raw.split(",") if c]
    tree = pathlib.Path(args.tree).resolve()

    bad = 0
    seen = 0
    for path in sorted(tree.rglob("*.kt")):
        if any(part in SKIP for part in path.parts):
            continue
        source = path.read_text(encoding="utf-8", errors="ignore")
        for offset, body in when_blocks(source):
            if not re.search(rf"{enum}\.\w+\s*->", body):
                continue
            seen += 1
            named = {c for c in consts if re.search(rf"\b{enum}\.{c}\b", body)}
            has_else = re.search(r"\belse\s*->", body) is not None
            line = source[:offset].count("\n") + 1
            missing = [c for c in consts if c not in named]
            verdict = "exhaustive" if not missing else ("else" if has_else else "MISSING")
            if verdict == "MISSING":
                bad += 1
            print(f"  {path.relative_to(tree)}:{line}: {len(named)}/{len(consts)} branches, "
                  f"else={'yes' if has_else else 'no'} -> {verdict}"
                  + (f" {missing}" if missing else ""))
    print(f"\n{enum}: {seen} when-block(s) over it, {bad} short with no else")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
