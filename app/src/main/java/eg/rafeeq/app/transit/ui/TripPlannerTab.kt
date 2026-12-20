package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.T
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.TripPlanner
import eg.rafeeq.app.ui.kit.RfCard

private fun tr(ar: String) = TransitServicesChrome.tr(ar)

/**
 * Trip planner (Ahmed, 17 Dec 2026): pick where you are going and when, and
 * every recorded way to get there sits on one screen — trains, coaches by
 * company, microbus stands, metro. Times and prices print exactly as the
 * data recorded them, with the day they were read; a mode with nothing
 * recorded for the route says so instead of disappearing. Logic lives in
 * transit/TripPlanner.kt, mirrored by web src/utils/tripPlanner.js.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun TripPlannerTab(repo: TransitRepo, initialFrom: String = "", initialTo: String = "") {
    // No city is written in this screen (Ahmed, 19 Dec: «جرجا» was an example, not the goal). Both ends start
    // EMPTY, so the screen never plans a trip nobody asked for, and the quick picks below come from the published
    // city table instead of a list typed into the code.
    var from by rememberSaveable { mutableStateOf(initialFrom) }
    var to by rememberSaveable { mutableStateOf(initialTo) }
    val quickPickContext = androidx.compose.ui.platform.LocalContext.current
    val quickPickCities = remember(quickPickContext) {
        eg.rafeeq.app.transit.bus.quickCities(eg.rafeeq.app.transit.bus.GovernoratePickData.load(quickPickContext).cityTable)
    }
    var timeText by rememberSaveable { mutableStateOf("") }
    val atMinutes = remember(timeText) {
        val latin = timeText.trim().map { ch ->
            when (ch) { in '٠'..'٩' -> '0' + (ch - '٠'); in '۰'..'۹' -> '0' + (ch - '۰'); else -> ch }
        }.joinToString("")
        TripPlanner.depMinutes(latin.takeIf { Regex("^\\d{1,2}:\\d{2}\\s*(ص|م)?$").matches(it) })
    }
    val plan = remember(repo, from, to, atMinutes) { TripPlanner.plan(repo, from, to, atMinutes) }
    val metro = remember(repo, plan.metroFrom, plan.metroTo) {
        val f = plan.metroFrom; val t = plan.metroTo
        if (f != null && t != null) repo.data.solveMetroRoute(f, t) else null
    }
    val asked = from.isNotBlank() && to.isNotBlank() && from.trim() != to.trim()
    val stops = remember(repo, from, to) {
        T.jmaps(repo.root["INTERCITY_STATIONS"]).filter { row ->
            val town = T.strOr(row["town"])
            town.isNotBlank() && (town == from.trim() || town == to.trim()) &&
                T.hasCatalogCoordinates(row["lat"], row["lng"]) && T.strOr(row["sourceUrl"]).startsWith("https://")
        }
    }
    val nothing = asked && plan.trains.isEmpty() && plan.coaches.isEmpty() &&
        plan.microbus.isEmpty() && metro == null
    val uri = LocalUriHandler.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Bold(tr("مخطط رحلة"), 15)
                Muted(tr("قول رايح فين وإمتى، وهنوريك كل الطرق المسجلة: قطار وأتوبيس سفر وميكروباص ومترو."))
                Bold(tr("منين؟"))
                SearchField(from, { from = it }, tr("مدينة أو محطة"))
                Bold(tr("رايح فين؟"))
                SearchField(to, { to = it }, tr("مدينة أو محطة"))
                if (quickPickCities.isNotEmpty()) {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickPickCities.forEach { city ->
                            TChip(tr(city), to == city) { to = city }
                        }
                    }
                }
                Bold(tr("عايز تتحرك حوالين الساعة كام؟"))
                SearchField(timeText, { timeText = it }, "10:00")
                if (timeText.isNotBlank() && atMinutes == null)
                    Muted(tr("اكتب الوقت زي 10:00 أو 7:30 م، وهنرتّب القطارات على أساسه."))
                SmallButton(tr("بدّل الاتجاه"), onClick = { val f = from; from = to; to = f })
                if (asked && (timeText.isBlank() || atMinutes != null)) UnifiedDepartures(repo, from.trim(), to.trim(), atMinutes)
                Muted(tr("المواعيد والأسعار زي ما اتسجلت من مصادرها وبيوم قراءتها، ومش تأكيد إنها شغالة في يوم سفرك. اتأكد قبل ما تتحرك."))
            }
        }

        if (asked && stops.isNotEmpty()) {
            Inner {
                Bold(tr("محطات السفر"), 14)
                stops.forEach { stop ->
                    SmallButton(T.strOr(stop["name"]) + " · " + T.strOr(stop["town"]), onClick = {
                        runCatching { uri.openUri("https://www.google.com/maps/dir/?api=1&destination=${stop["lat"]},${stop["lng"]}") }
                            .onFailure { android.widget.Toast.makeText(quickPickContext, tr("تعذر فتح الرابط"), android.widget.Toast.LENGTH_SHORT).show() }
                    })
                }
            }
        }
        if (nothing) Inner { Body(tr("مفيش طريق مسجل عندنا بين المكانين دول لسه. جرّب اسم مدينة أقرب أو محطة رئيسية.")) }

        if (asked && !nothing) {
            Bold("${tr("القطارات")} (${plan.trains.size})", 14)
            if (plan.trains.isEmpty()) Inner { Body(tr("مفيش قطار مسجل بيعدي على المكانين دول بالترتيب ده.")) }
            plan.trains.forEach { t ->
                val row = t.row
                Inner {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Bold("${tr("قطار")} ${T.strOr(row["no"])} · ${T.strOr(row["type"])}", 13)
                        if (t.nextAfterDesired) SoftPill(tr("أقرب قيام بعد وقتك"))
                        else if (T.truthy(row["unconfirmed"])) SoftPill(tr("راجع المحطة"))
                    }
                    Body("${t.boardAt} ${routeArrow()} ${t.alightAt}", bold = true)
                    Muted("${tr(if (t.boardIsOrigin) "قيام" else "قيام أول الخط")} ${T.strOr(row["dep"])} · ${tr(if (t.alightIsTerminus) "وصول" else "وصول آخر الخط")} ${T.strOr(row["arr"])}")
                    val price = T.strOr(row["price"])
                    if (price.isNotEmpty() && t.boardIsOrigin && t.alightIsTerminus && !T.truthy(row["unconfirmed"]) &&
                    T.strOr(row["source"]).startsWith("https://obs.enr.gov.eg/") && T.strOr(row["checkedAt"]).isNotBlank()) Body(price)
                    val sample = T.strOr(row["sampleDate"]).ifEmpty { T.strOr(row["checkedAt"]) }
                    if (sample.isNotEmpty()) Muted("${tr("اتسجل ليوم")} $sample")
                }
            }

            Bold("${tr("أتوبيسات السفر")} (${plan.coaches.size})", 14)
            if (plan.coaches.isEmpty()) Inner { Body(tr("مفيش شركة أتوبيس مسجلة على الخط ده.")) }
            plan.coaches.forEach { c ->
                Inner {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Bold(T.strOr(c["company"]), 13)
                        val badge = T.strOr(c["badge"])
                        if (badge.isNotEmpty()) SoftPill(badge)
                    }
                    Body(T.strOr(c["route"]).ifEmpty { "${T.strOr(c["from"])} ${routeArrow()} ${T.strOr(c["to"])}" }, bold = true)
                    val schedule = T.strOr(c["schedule"])
                    if (schedule.isNotEmpty()) Body(schedule)
                    val duration = T.strOr(c["duration"])
                    if (duration.isNotEmpty()) Muted(duration)

                    val verified = T.strOr(c["scheduleVerifiedAt"])
                    if (verified.isNotEmpty()) Muted("${tr("اتسجل ليوم")} $verified")
                    val url = T.strOr(c["url"])
                    if (url.startsWith("https://")) {
                        SmallButton(tr("موقع الشركة والحجز"), onClick = { runCatching { uri.openUri(url) } })
                    }
                }
            }

            Bold("${tr("مواقف وميكروباص")} (${plan.microbus.size})", 14)
            if (plan.microbus.isEmpty()) Inner { Body(tr("مفيش موقف ميكروباص مسجل بيطلع للوجهة دي من هنا.")) }
            plan.microbus.forEach { h ->
                Inner {
                    Bold(h.hub, 13)
                    Body(h.routes.joinToString(" · "))
                    if (h.unofficial) Muted(tr("مصدر مجتمعي غير رسمي — اتأكد من التشغيل قبل ما تتحرك"))
                }
            }

            val m = metro
            if (m != null) {
                Bold(tr("المترو"), 14)
                Inner {
                    Bold("${m.from} ${routeArrow()} ${m.to}", 13)
                    Body(
                        "${m.count} ${tr("محطة")} · ${m.minutes} ${tr("دقيقة تقريبًا")} · ${money(m.fare)} ${tr("ج.م")}" +
                            if (m.interchanges.isNotEmpty())
                                " · ${tr("تبديل في")} ${m.interchanges.joinToString("، ") { it.station }}"
                            else ""
                    )
                }
            }
        }
    }
}
