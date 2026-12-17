package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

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
    val tips = T.jmaps(repo.extra["TRANSFER_TIPS"])
    var q by remember { mutableStateOf("") }
    val key = T.trim(q); val uri = LocalUriHandler.current
    val rows = tips.filter { t -> key.isEmpty() || listOf("from", "to", "summary").any { T.str(t[it]).contains(key) } }
    RfCard {
        Bold(TransitServicesChrome.tr("اروح ازاي؟ نصايح تحويل من تجارب ناس"), 14)
        Muted(TransitServicesChrome.tr("مشاوير من غير خط واحد — من تجارب الناس، من غير أسعار. اتأكد من الموقف قبل ما تتحرك."))
        SearchField(q, { q = it }, TransitServicesChrome.tr("ابحث باسم المكان..."))
        rows.forEach { t -> Inner {
            Bold("${t.s("from")} ${routeArrow()} ${t.s("to")}", 12); Body(t.s("summary"))
            T.jmaps(t["steps"]).forEachIndexed { i, s -> Muted("${i + 1}. ${TransitServicesChrome.tr(MODE[s.s("mode")] ?: s.s("mode"))}: ${s.s("detail")}") }
            if (T.truthy(t["caveats"])) Amber(t.s("caveats"))
            // Confidence stays; the review date is source filler («حسابي» only).
            Muted(TransitServicesChrome.tr(CONF[t.s("confidence")] ?: t.s("confidence")) )
            // Item 13 (2026-12-09): the per-tip source buttons are gone — sources live only in
            // «مصادر المعلومات». The tip text and its confidence stay.
        } }
        if (rows.isEmpty()) Muted(TransitServicesChrome.tr("مفيش نصيحة مسجلة للمشوار ده لسه."))
    }
}

/** Port of NileBusCard.jsx. */
@Composable fun NileBusCard(repo: TransitRepo) {
    val n = T.jmap(repo.extra["NILE_BUS"])
    if (n.isEmpty()) return
    RfCard {
        Bold(TransitServicesChrome.tr(n.s("mode")), 14); if (n.s("note").isNotEmpty()) Muted(n.s("note"))
        Muted(TransitServicesChrome.tr("المراسي: ") + T.jmaps(n["landings"]).joinToString(" · ") { it.s("name") + (if (T.truthy(it["detail"])) " (${it.s("detail")})" else "") })
        T.jmaps(n["routes"]).forEach { r -> Inner {
            Bold("${r.s("from")} ${routeArrow()} ${r.s("to")}", 12)
            if (r.s("departs").isNotEmpty()) Muted(TransitServicesChrome.tr("الانطلاق: {v}", mapOf("v" to r.s("departs"))))
            if (T.truthy(r["returns"])) Muted(TransitServicesChrome.tr("العودة: {v}", mapOf("v" to r.s("returns"))))
            if (r.s("duration").isNotEmpty()) Muted(TransitServicesChrome.tr("المدة: {v}", mapOf("v" to r.s("duration"))))
            // Item 13 (2026-12-09): the per-route source buttons are gone — sources live only in
            // «مصادر المعلومات». The route, the review date and the caveats stay.
        } }
        if (n.s("caveats").isNotEmpty()) Amber(n.s("caveats"))
    }
}
