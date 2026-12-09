package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard

private fun JMap.s(k: String) = T.strOr(this[k])
private val MODE = mapOf("metro" to "مترو", "microbus" to "ميكروباص", "walk" to "مشي", "bus" to "أتوبيس")
private val CONF = mapOf("medium" to "ثقة متوسطة", "high" to "ثقة عالية", "low" to "ثقة ضعيفة")

/** Port of TransferTips.jsx. */
@Composable fun TransferTips(repo: TransitRepo) {
    @Suppress("UNCHECKED_CAST") val tips = repo.extra["TRANSFER_TIPS"] as List<JMap>
    var q by remember { mutableStateOf("") }
    val key = T.trim(q); val uri = LocalUriHandler.current
    val rows = tips.filter { t -> key.isEmpty() || listOf("from", "to", "summary").any { T.str(t[it]).contains(key) } }
    RfCard {
        Bold("اروح ازاي؟ نصايح تحويل من تجارب ناس", 14)
        Muted("دي مشاوير مفيش لها خط واحد. الإجابات من تجارب مستخدمين اتفق عليها أكتر من تعليق، مش جدول رسمي ومن غير أسعار. اتأكد من الموقف قبل ما تتحرك.")
        SearchField(q, { q = it }, "ابحث باسم المكان...")
        rows.forEach { t -> Inner {
            Bold("${t.s("from")} ← ${t.s("to")}", 12); Body(t.s("summary"))
            @Suppress("UNCHECKED_CAST") (t["steps"] as List<JMap>).forEachIndexed { i, s -> Muted("${i + 1}. ${MODE[s.s("mode")] ?: s.s("mode")}: ${s.s("detail")}") }
            if (T.truthy(t["caveats"])) Amber(t.s("caveats"))
            Muted((CONF[t.s("confidence")] ?: t.s("confidence")) + " · آخر مراجعة " + DateFormat.dmy(t.s("checkedAt")))
            // Item 13 (2026-12-09): the per-tip source buttons are gone — sources live only in
            // «مصادر المعلومات». The tip text and its confidence stay.
        } }
        if (rows.isEmpty()) Muted("مفيش نصيحة مسجلة للمشوار ده لسه.")
    }
}

/** Port of NileBusCard.jsx. */
@Composable fun NileBusCard(repo: TransitRepo) {
    @Suppress("UNCHECKED_CAST") val n = repo.extra["NILE_BUS"] as JMap
    RfCard {
        Bold(n.s("mode"), 14); Muted(n.s("note"))
        @Suppress("UNCHECKED_CAST") Muted("المراسي: " + (n["landings"] as List<JMap>).joinToString(" · ") { it.s("name") + (if (T.truthy(it["detail"])) " (${it.s("detail")})" else "") })
        @Suppress("UNCHECKED_CAST") (n["routes"] as List<JMap>).forEach { r -> Inner {
            Bold("${r.s("from")} ← ${r.s("to")}", 12)
            Muted("الانطلاق: ${r.s("departs")}")
            if (T.truthy(r["returns"])) Muted("العودة: ${r.s("returns")}")
            Muted("المدة: ${r.s("duration")}")
            // Item 13 (2026-12-09): the per-route source buttons are gone — sources live only in
            // «مصادر المعلومات». The route, the review date and the caveats stay.
        } }
        Amber(n.s("caveats")); Muted("آخر مراجعة " + DateFormat.dmy(n.s("verifiedAt")))
    }
}
