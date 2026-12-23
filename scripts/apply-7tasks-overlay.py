#!/usr/bin/env python3
"""Apply the data agent's overlay to Gemini's seven-task file.

    python3 scripts/apply-7tasks-overlay.py \
        --base /downloads/rafeeq-7-tasks-v1-91479e2b.json \
        --overlay /downloads/rafeeq-7tasks-overlay-e18c0f58.json \
        --out /tmp/rafeeq-7-tasks-v1-corrected.json

The overlay adds no figure and no paper - it classifies and cleans:
  A. six fee rows marked outdated go back to current (their prices are the official pages' own numbers);
  B. seven papers with source: null leave task1, and the three services they leave behind become noDocs gap;
  C. six gaps close with an official source;
  D. two leaked code comments (#61, #62) leave task3_translation.
Every correction is counted and a miss fails loudly, so nothing is applied silently.
"""
import argparse, json, sys, collections

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", required=True)
    ap.add_argument("--overlay", required=True)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()

    base = json.load(open(a.base, encoding="utf-8"))
    corr = json.load(open(a.overlay, encoding="utf-8"))["corrections"]
    report = collections.Counter()
    problems = []

    # A - fee rows back to current, matched on service id + label.
    by_key = {(f.get("service_id"), f.get("label")): f for f in base.get("task2_fees") or []}
    for row in corr["A_fees_back_to_current"]["rows"]:
        f = by_key.get((row["service_id"], row["label"]))
        if f is None:
            problems.append(f"fee row not found: {row['service_id']} / {row['label']}")
            continue
        if (f.get("price_correct") or f.get("price_in_app")) != row["price_correct"]:
            problems.append(f"price disagrees with the app for {row['service_id']} / {row['label']}: "
                            f"{f.get('price_correct') or f.get('price_in_app')} vs {row['price_correct']}")
            continue
        f["state"] = row["set_state"]
        f["source"] = row["evidence"]
        f["readAt"] = row["readAt"]
        report["fees_back_to_current"] += 1

    # B - unsourced papers leave; the services they leave behind say why.
    for item in corr["B_remove_unsourced_papers"]["items"]:
        svc = next((s for s in base.get("task1_papers") or [] if s.get("id") == item["service"]), None)
        if svc is None:
            problems.append(f"task1 service not found: {item['service']}")
            continue
        before = len(svc.get("papers") or [])
        svc["papers"] = [p for p in (svc.get("papers") or []) if p.get("name") != item["paper"]]
        if len(svc["papers"]) == before:
            problems.append(f"paper not found in task1: {item}")
            continue
        report["papers_removed"] += 1
    for patch in (corr["B_remove_unsourced_papers"].get("then") or []):
        svc = next((s for s in base.get("task1_papers") or [] if s.get("id") == patch["service"]), None)
        if svc is None:
            problems.append(f"task1 service not found for then: {patch['service']}")
            continue
        svc.update({k: v for k, v in patch.items() if k != "service"})
        report["services_set_to_gap"] += 1

    # C - gaps closed with a source. The overlay names the six sources and counts the closures; the base's `gaps`
    # rows are matched on the service id and marked, so a later reader can see which gap a source closed.
    sources = corr["C_close_gaps"].get("sources") or []
    gaps = base.get("gaps") or []
    for src in sources:
        # A gap row is keyed either by the service id or by "<service>: <fee label>" (the fee gaps), so the match is
        # on the part before the colon.
        hit = [
            g for g in gaps
            if isinstance(g, dict) and str(g.get("item", "")).split(":")[0].strip() == src.get("service")
        ]
        for g in hit:
            g["closedBy"] = src
        report["gaps_closed"] += len(hit)
    if report["gaps_closed"] != corr["C_close_gaps"].get("count"):
        problems.append(f"gaps closed {report['gaps_closed']} of {corr['C_close_gaps'].get('count')} the overlay names")

    # D - leaked code comments. The overlay names them as task3_translation rows (#61, #62), but the file has no such
    # rows: both are rows of `gaps` («Appendix B #61», «Appendix B #62»). They are removed there, and the count of
    # translation rows removed stays 0 rather than pretending two were found.
    drop = set(corr["D_appendix_noise"]["remove_from_task3"])
    before_t3 = len(base.get("task3_translation") or [])
    base["task3_translation"] = [
        r for r in base.get("task3_translation") or []
        if str(r.get("key") or r.get("id") or "") not in drop
    ]
    report["task3_rows_removed"] = before_t3 - len(base["task3_translation"])
    before_gaps = len(base.get("gaps") or [])
    base["gaps"] = [g for g in base.get("gaps") or [] if str(g.get("item", "")) not in {f"Appendix B {d}" for d in drop}]
    report["gaps_appendix_removed"] = before_gaps - len(base["gaps"])
    if report["task3_rows_removed"] == 0 and report["gaps_appendix_removed"] == 0:
        problems.append("the appendix rows the overlay names were not found anywhere")

    print(json.dumps(dict(report), ensure_ascii=False, indent=2))
    if problems:
        print("PROBLEMS:", *problems, sep="\n  ", file=sys.stderr)
        return 2
    json.dump(base, open(a.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("written:", a.out)
    return 0

if __name__ == "__main__":
    sys.exit(main())
