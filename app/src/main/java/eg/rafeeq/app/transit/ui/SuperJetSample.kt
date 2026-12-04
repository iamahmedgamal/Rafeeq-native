package eg.rafeeq.app.transit.ui

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalUriHandler
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard

private fun JMap.s(k: String) = T.strOr(this[k])
@Composable fun SuperJetSampleCard(repo: TransitRepo, todayCairoIso: String) {
    @Suppress("UNCHECKED_CAST") val s1 = repo.extra["SUPERJET_SAMPLE"] as JMap
    @Suppress("UNCHECKED_CAST") val s24 = repo.extra["SUPERJET_SAMPLE_24"] as JMap
    var open by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    RfCard {
        SmallButton((if (open) "▲ " else "▼ ") + "عينة مواعيد من القاهرة ليوم 22/11/2026", { open = !open })
        if (open) {
            Muted((if (todayCairoIso > "2026-11-22") "التاريخ ده عدّى، فالعينة للمرجعية بس. " else "") + "سوبر جيت، موقع الحجز الرسمي: دي عينة من نتيجة بحث يوم واحد في موقع الحجز الرسمي (تم الاستعلام 21/11/2026 حوالي 8:15 م)، اتجاه واحد بس: من القاهرة. الأسعار بالجنيه المصري. مش بيانات مباشرة ولا جدول دائم ولا أسعار حالية ولا مقاعد متاحة، ومش كل خطوط سوبر جيت. اتأكد من الموعد والسعر الحالي من موقع الحجز الرسمي قبل السفر.")
            @Suppress("UNCHECKED_CAST") (s1["routes"] as List<JMap>).forEach { r -> Inner {
                val to = r.s("to")
                Bold("القاهرة ← ${ROUTE_AR[to] ?: to}", 12)
                Muted("${r.s("trips")} نتيجة في العينة (بتتعد لكل نقطة ركوب، مش عدد الأتوبيسات)، من ${r.s("firstDeparture")} إلى ${r.s("lastDeparture")} · ${egp(r["priceMinEgp"], r["priceMaxEgp"])}")
                @Suppress("UNCHECKED_CAST") (s24["routes"] as List<JMap>).firstOrNull { it["to"] == to }?.let { d ->
                    val m = s24["meta"] as JMap
                    Muted("قراءة تانية يوم ${DateFormat.dmy(T.strOr(m["travelDate"]))} (اتقرت ${DateFormat.dmy(T.strOr(m["observedOn"]))}): ${d.s("rides")} رحلة، من ${d.s("firstDeparture")} إلى ${d.s("lastDeparture")} · ${egp(d["priceMinEgp"], d["priceMaxEgp"])}. عينة يوم واحد، مش سعر ثابت.")
                }
            } }
            SmallButton("موقع سوبر جيت الرسمي للحجز", { uri.openUri("https://superjet.com.eg") })
        }
    }
}
