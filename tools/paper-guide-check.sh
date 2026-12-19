#!/usr/bin/env bash
# Compiles the paper rules on their own and runs their checks (19 Dec 2026).
#
# PaperGuide.kt is deliberately plain Kotlin — no Android, no Compose — so the table that decides which service
# issues a paper, and the three answers the paper page may give, can be compiled and exercised without an Android
# SDK or a device. The same cases exist as a JUnit test for the gradle run (app/src/test/.../PaperGuideTest.kt);
# this script is the version that runs anywhere, on any machine with a Kotlin compiler.
#
#   KOTLINC=/path/to/kotlinc tools/paper-guide-check.sh
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
kotlinc="${KOTLINC:-kotlinc}"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

cat > "$work/PaperGuideCheck.kt" <<'KT'
import eg.rafeeq.app.services.PaperFee
import eg.rafeeq.app.services.PaperGuide

private var failures = 0
private fun check(name: String, ok: Boolean, detail: String = "") {
    if (ok) println("ok   $name") else { failures += 1; println("FAIL $name ${detail}") }
}

fun main() {
    // A paper names the service that issues it.
    check("birth certificate", PaperGuide.issuerId("شهادة الميلاد (الرقم القومي المميكنة)", "passport") == "birth-cert")
    check("national id", PaperGuide.issuerId("بطاقة رقم قومي سارية وبياناتها محدّثة", "passport") == "id-card")
    check("criminal record", PaperGuide.issuerId("صحيفة الحالة الجنائية (فيش) حديثة", "passport") == "criminal-record")

    // A service never issues the paper it asks for.
    check("no self-reference", PaperGuide.issuerId("شهادة الميلاد المختومة", "birth-cert") == null)
    check("the other service still answers", PaperGuide.issuerId("شهادة الميلاد المختومة", "id-card") == "birth-cert")

    // A paper the catalogue has no issuing record for resolves to nothing.
    check("photos have no issuer", PaperGuide.issuerId("3 صور ملونة 4×6 خلفية بيضاء حديثة", "passport") == null)
    check("empty text", PaperGuide.issuerId("", "passport") == null)

    // The page answers all three questions from the issuing record.
    val full = PaperGuide.of(
        id = "birth-cert", name = "شهادة الميلاد المميكنة", office = "السجل المدني",
        online = "الطلب أونلاين على مصر الرقمية.", steps = listOf("جهّز النموذج", "قدّم الطلب"),
        fees = listOf(PaperFee("رسم الشهادة", "50 ج.م", "current")),
    )
    val facts = PaperGuide.facts(full)
    check("where", facts.where == "السجل المدني")
    check("how", facts.online.isNotBlank() && facts.steps.size == 2)
    check("how much", facts.fees.size == 1)
    check("no gaps", !facts.gapWhere && !facts.gapHow && !facts.gapFee)

    // Each question is admitted separately when the record does not answer it.
    val none = PaperGuide.facts(null)
    check("all gaps", none.gapWhere && none.gapHow && none.gapFee)
    val half = PaperGuide.facts(PaperGuide.of("x", "x", "السجل المدني", "", emptyList(), emptyList()))
    check("an office and no fee keeps the office", !half.gapWhere && half.gapFee && half.gapHow)

    // The route the row pushes comes back as the three parts the screen needs.
    val route = PaperGuide.route("passport", "adult", 3)
    check("route round-trip", PaperGuide.parseRoute(route) == Triple("passport", "adult", 3))
    check("no case", PaperGuide.parseRoute(PaperGuide.route("passport", null, 0)) == Triple("passport", null, 0))
    check("other routes are not papers", PaperGuide.parseRoute("service:passport") == null)
    check("bad index", PaperGuide.parseRoute("paper:passport|adult|x") == null)

    if (failures > 0) { println("$failures failed"); kotlin.system.exitProcess(1) }
    println("all paper rules hold")
}
KT

"$kotlinc" -nowarn -include-runtime -d "$work/check.jar" \
    "$root/app/src/main/java/eg/rafeeq/app/services/PaperGuide.kt" "$work/PaperGuideCheck.kt"
java -jar "$work/check.jar"
