#!/usr/bin/env python3
"""Apply the data agent's overlay to the Gemini catalogue and write the app's papers source.

    python3 scripts/apply-gemini-overlay.py \
        --base /downloads/rafeeq-services-papers-v1-958186ad.json \
        --overlay /downloads/rafeeq-gemini-overlay-480b152c.json \
        --out app/src/main/assets/data/services-papers-v1.json

The overlay is classification only - no new paper, no new number:
  1. papers whose kind is "data" are not documents a person submits: they move to the case's dataFields;
  2. the 37 services with no papers get noDocs (reference / gap) so the screen says why instead of going blank;
  3. ration-card-service is a duplicate of ration-card and is dropped;
  4. id-card's «مستند إثبات محل الإقامة» belongs to «تغيير بيانات», not «أول مرة»;
  5. id-card's «تجديد» loses the four first-issue fees: the renewal fee is not published, and showing 50/125/175/305
     there would be a wrong price.
Every correction is counted, and the script fails loudly if the base does not contain what the overlay names.
"""
import argparse, json, sys, collections

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", required=True)
    ap.add_argument("--overlay", required=True)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()

    base = json.load(open(a.base, encoding="utf-8"))
    overlay = json.load(open(a.overlay, encoding="utf-8"))["corrections"]
    services = base["services"]
    by_id = {s["id"]: s for s in services}
    report = collections.Counter()
    problems = []

    def case_of(service_id, case_id):
        s = by_id.get(service_id)
        if not s:
            problems.append(f"service {service_id} missing")
            return None
        for c in s.get("cases") or []:
            if c.get("id") == case_id:
                return c
        problems.append(f"case {service_id}/{case_id} missing")
        return None

    # 1 - kind == "data" leaves the papers list.
    for item in overlay["1_dataFieldsNotPapers"]["items"]:
        c = case_of(item["service"], item["case"])
        if c is None:
            continue
        papers = c.get("papers") or []
        keep, moved = [], []
        for p in papers:
            if p.get("name") == item["paper"] and p.get("kind") == "data":
                moved.append(p)
            else:
                keep.append(p)
        if not moved:
            problems.append(f"paper not found for data-move: {item}")
            continue
        c["papers"] = keep
        c.setdefault("dataFields", []).extend({"name": p.get("name"), "what": p.get("what", "")} for p in moved)
        report["data_fields_moved"] += len(moved)

    # 2 - noDocs
    for sid, patch in overlay["2_noDocs"].items():
        s = by_id.get(sid)
        if s is None:
            problems.append(f"noDocs: service {sid} missing")
            continue
        s.update(patch)
        report["noDocs_set"] += 1

    # 3 - duplicate
    for sid, patch in overlay["3_duplicateOf"].items():
        s = by_id.get(sid)
        if s is None:
            problems.append(f"duplicate: service {sid} missing")
            continue
        s.update(patch)
        report["duplicate_marked"] += 1

    # 4 - a paper moves between two cases of the same service.
    mv = overlay["4_idCard_addressPaper"]
    src = case_of(mv["service"], mv["move"]["from"])
    dst = case_of(mv["service"], mv["move"]["to"])
    if src is not None and dst is not None:
        moved = [p for p in (src.get("papers") or []) if p.get("name") == mv["move"]["paper"]]
        if not moved:
            problems.append(f"paper to move not found: {mv['move']['paper']}")
        else:
            src["papers"] = [p for p in src["papers"] if p.get("name") != mv["move"]["paper"]]
            dst.setdefault("papers", []).extend(moved)
            report["paper_moved_between_cases"] += len(moved)

    # 5 - a case's fees are replaced (an empty list means: nothing published, say so).
    fees = overlay["5_idCard_renewFees"]
    c = case_of(fees["service"], fees["case"])
    if c is not None:
        c["fees"] = fees["setFees"]
        c["feesNote"] = fees["note"]
        if fees.get("source"):
            c["feesSource"] = fees["source"]
        report["fees_replaced"] += 1

    # The duplicate leaves the shipped list.
    services = [s for s in services if not s.get("duplicateOf")]
    base["services"] = services

    # Counts, for the report and as a guard against a silent no-op.
    report["services"] = len(services)
    report["cases"] = sum(len(s.get("cases") or []) for s in services)
    report["papers"] = sum(len(c.get("papers") or []) for s in services for c in (s.get("cases") or []))
    report["conditions"] = sum(len(c.get("conditions") or []) for s in services for c in (s.get("cases") or []))
    report["fees"] = sum(len(c.get("fees") or []) for s in services for c in (s.get("cases") or []))
    report["cases_without_papers"] = sum(
        1 for s in services for c in (s.get("cases") or []) if not (c.get("papers") or [])
    )

    print(json.dumps(dict(report), ensure_ascii=False, indent=2))
    if problems:
        print("PROBLEMS:", *problems, sep="\n  ", file=sys.stderr)
        return 2
    json.dump(base, open(a.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("written:", a.out)
    return 0

if __name__ == "__main__":
    sys.exit(main())
