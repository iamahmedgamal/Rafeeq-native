#!/usr/bin/env python3
"""حارس الدمج: أي ملف لمسته ميوز ولازم نسختها تكسب.

بيرفض الرن لو فيه ملف مشترك بين شجرة ميوز وشجرتنا ومحتواه مختلف، إلا اللي
مسجّل في scripts/muse-merge-allow.txt بسبب مكتوب. السبب: ست تسريبات دمج في
يوم واحد (١٨ ديسمبر) كلها بنفس الشكل — تعديل ميوز يضيع في حل تعارض يدوي.
"""
import subprocess, sys, pathlib, fnmatch

MUSE = "refs/remotes/upstream/muse"
ALLOW = pathlib.Path("scripts/muse-merge-allow.txt")


def sh(*a):
    # errors="replace": الملفات اللي بتوصل هنا مش كلها نص (assets صور) — قراءة webp كنص utf-8
    # كانت بتوقّع الحارس بـUnicodeDecodeError فيمنع أي دفع فيه أصل ثنائي (21 Dec).
    return subprocess.run(a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout.strip()


def main():
    if not sh("git", "rev-parse", "--verify", MUSE):
        print(f"muse-merge-guard: {MUSE} مش موجود — بنتخطى (مش فشل)")
        return 0
    muse_sha = sh("git", "rev-parse", "--short", MUSE)
    # كل فرق بين شجرتنا وشجرة ميوز في كود التطبيق = مشتبه. مش بس اللي اتغيّر من الـmerge-base،
    # لأن التسريبات الستة كانت ملفات ميوز لمستهم من أيام وشجرتنا رجعت لنسخة قديمة.
    files = [f for f in sh("git", "diff", "--name-only", "HEAD", MUSE, "--", "app/src").splitlines() if f]
    allow = []
    if ALLOW.exists():
        allow = [l.split("#")[0].strip() for l in ALLOW.read_text(encoding="utf-8").splitlines()]
        allow = [a for a in allow if a]
    leaks, allowed = [], []
    for f in files:
        theirs = sh("git", "show", f"{MUSE}:{f}")
        ours_p = pathlib.Path(f)
        ours = ours_p.read_text(encoding="utf-8", errors="replace") if ours_p.exists() else ""
        if ours == theirs:
            continue
        if any(fnmatch.fnmatch(f, pat) for pat in allow):
            allowed.append(f)
        else:
            leaks.append(f)
    print(f"muse-merge-guard: {len(files)} ملف لمستهم ميوز حتى {muse_sha} · مسموح {len(allowed)} · تسريب {len(leaks)}")
    for f in allowed:
        print(f"  allowed: {f}")
    for f in leaks:
        print(f"  LEAK: {f} — نسختنا مختلفة عن ميوز بلا سبب مسجّل")
    return 1 if leaks else 0


if __name__ == "__main__":
    sys.exit(main())
