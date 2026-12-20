package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalUriHandler
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard

private fun JMap.s(k: String) = T.strOr(this[k])
@Composable fun SuperJetSampleCard(repo: TransitRepo, todayCairoIso: String) {
    val s1 = T.jmap(repo.extra["SUPERJET_SAMPLE"])
    val s24 = T.jmap(repo.extra["SUPERJET_SAMPLE_24"])
    var open by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    RfCard {
        SmallButton((if (open) "▲ " else "▼ ") + TransitServicesChrome.tr("عينة مواعيد من القاهرة ليوم 22/11/2026"), { open = !open })
        if (open) {
            Muted((if (todayCairoIso > "2026-11-22") TransitServicesChrome.tr("التاريخ ده عدّى، فالعينة للمرجعية بس. ") else "") + TransitServicesChrome.tr("سوبر جيت، موقع الحجز الرسمي: دي عينة من نتيجة بحث يوم واحد في موقع الحجز الرسمي (تم الاستعلام 21/11/2026 حوالي 8:15 م)، اتجاه واحد بس: من القاهرة. الأسعار بالجنيه المصري. مش بيانات مباشرة ولا جدول دائم ولا أسعار حالية ولا مقاعد متاحة، ومش كل خطوط سوبر جيت. اتأكد من الموعد والسعر الحالي من موقع الحجز الرسمي قبل السفر."))
            T.jmaps(s1["routes"]).forEach { r -> Inner {
                val to = r.s("to")
                Bold(TransitServicesChrome.tr("القاهرة ← {to}", mapOf("to" to (ROUTE_AR[to] ?: to))), 12)
                Muted(TransitServicesChrome.tr("{trips} نتيجة في العينة (بتتعد لكل نقطة ركوب، مش عدد الأتوبيسات)، من {first} إلى {last} · {fare}",
                    mapOf("trips" to r.s("trips"), "first" to r.s("firstDeparture"), "last" to r.s("lastDeparture"), "fare" to egp(r["priceMinEgp"], r["priceMaxEgp"]))))
                T.jmaps(s24["routes"]).firstOrNull { it["to"] == to }?.let { d ->
                    val m = T.jmap(s24["meta"])
                    Muted(TransitServicesChrome.tr("قراءة تانية يوم {date}: {rides} رحلة، من {first} إلى {last} · {fare}. عينة يوم واحد، مش سعر ثابت.",
                        mapOf("date" to DateFormat.dmy(T.strOr(m["travelDate"])), "rides" to d.s("rides"), "first" to d.s("firstDeparture"), "last" to d.s("lastDeparture"), "fare" to egp(d["priceMinEgp"], d["priceMaxEgp"]))))
                }
            } }
            SmallButton(TransitServicesChrome.tr("موقع سوبر جيت الرسمي للحجز"), { uri.openUri("https://superjet.com.eg") })
        }
    }
}
