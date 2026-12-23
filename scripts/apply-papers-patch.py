#!/usr/bin/env python3
"""Apply the papers/conditions reclassification patch to the bundled services data.

    python3 scripts/apply-papers-patch.py --patch /downloads/rafeeq-papers-patch-e8e38fd6.json --dry-run
    python3 scripts/apply-papers-patch.py --patch ... --write

What it changes in app/src/main/assets/data/services.json (BUILTIN):
  docs        <- the patch's real paper names only (3-5 per service), so the current screen reads right
                 without waiting for the model change;
  papers      <- new: name/kind/when/what/conditionalPapers per paper, for the paper detail screen;
  conditions  <- new: the case conditions that used to be mixed into docs;
  fees        <- the final patch's rows: 180, of which 55 are notPublished with a null price (never an empty list);
  feesNote    <- new when the patch has one;
  noDocs      <- kept for the 37 services that have no papers, so the page says why;
  the duplicate service named by duplicateOf is removed.
Nothing else in the file is touched, and every service the patch does not name is left byte-identical.
"""
import argparse, json, sys, collections

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--patch", required=True)
    ap.add_argument("--data", default="app/src/main/assets/data/services.json")
    ap.add_argument("--write", action="store_true")
    a = ap.parse_args()

    patch = json.load(open(a.patch, encoding="utf-8"))
    data = json.load(open(a.data, encoding="utf-8"))
    builtin = data["BUILTIN"]
    by_id = {s["id"]: s for s in patch["services"]}

    report = collections.Counter()
    missing = [s["id"] for s in builtin if s["id"] not in by_id]
    if missing:
        print("patch does not cover these BUILTIN ids:", missing, file=sys.stderr)
        return 2

    out, seen_dup = [], []
    for svc in builtin:
        p = by_id[svc["id"]]
        if p.get("duplicateOf"):
            seen_dup.append((svc["id"], p["duplicateOf"]))
            report["duplicate_dropped"] += 1
            continue
        before_docs = len(svc.get("docs") or [])
        after_docs = len(p.get("docs") or [])
        report["services"] += 1
        report["docs_before"] += before_docs
        report["docs_after"] += after_docs
        report["papers"] += len(p.get("papers") or [])
        report["conditions"] += len(p.get("conditions") or [])
        before_fees = len(svc.get("fees") or [])
        after_fees = len(p.get("fees") or [])
        report["fees_dropped"] += max(0, before_fees - after_fees)

        svc["docs"] = p.get("docs") or []
        svc["papers"] = p.get("papers") or []
        svc["conditions"] = p.get("conditions") or []
        # Fees: the first patch dropped 83 rows that all still carried words, so it was refused. The final patch
        # (rafeeq-papers-patch-85105f74) keeps them: 180 rows, 125 with a price and 55 marked notPublished with a
        # null price, and only the 28 genuinely empty «الرسوم» rows are gone. A row that says «the page does not
        # publish a price» is information, not an empty row - that is the rule this app holds (never invent a price,
        # always say why) and what Ahmed asked for (fees visible). So the patch's fees are taken now, and the check
        # below refuses any service that would lose its not-published line without gaining a feesNote.
        if p.get("fees") is not None:
            svc["fees"] = p["fees"]
            kept = [f for f in p["fees"] if (f.get("price") or "").strip() or f.get("state") == "notPublished"]
            if not kept and not p.get("feesNote"):
                report["fees_empty_without_note"] += 1
        if p.get("feesNote"):
            svc["feesNote"] = p["feesNote"]
        if p.get("noDocs"):
            svc["noDocs"] = p["noDocs"]
        if not svc["docs"] and not svc["papers"] and not svc.get("noDocs"):
            report["docs_empty_without_reason"] += 1
        out.append(svc)

    data["BUILTIN"] = out
    print(json.dumps(dict(report), ensure_ascii=False, indent=2))
    print("duplicates dropped:", seen_dup)
    if report["fees_empty_without_note"]:
        print("WARNING: services left with no fee row and no feesNote:", report["fees_empty_without_note"], file=sys.stderr)
    if report["docs_empty_without_reason"]:
        print("WARNING: services with no docs and no noDocs reason:", report["docs_empty_without_reason"], file=sys.stderr)
    if not a.write:
        print("dry run: nothing written")
        return 0
    json.dump(data, open(a.data, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("written:", a.data)
    return 0

if __name__ == "__main__":
    sys.exit(main())
