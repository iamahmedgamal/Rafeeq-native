package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.TransportPriceSource
import eg.rafeeq.trains.SourceEntry
import eg.rafeeq.trains.TrainsSourcesProvider

/**
 * Sources-tab entries for buses (Ahmed's rule, 2026-12-09 19:40 EET:
 * ALL sources live ONLY in Profile > «مصادر المعلومات»).
 *
 * This module only SUPPLIES the facts; the Profile tab owns the
 * rendering. The bus screens themselves never render a source name,
 * URL or "last read" line — the only dates on a bus screen are the
 * price-date lines under snapshot price cards (Instinct answer 4).
 *
 * WIRING (follow-up, one call, deliberately NOT done here): the trains
 * owner is active in `DefaultTrainsSourcesProvider`
 * (trains/TrainsSources.kt), so this file does not touch it. The
 * coordinator adds one line there — collect this provider's entries
 * next to the trains ones:
 *
 *     entries += BusSourcesProvider(busRepository, priceSource).collectSourceEntries()
 *
 * Until that line lands, the bus entries below are complete and
 * waiting; nothing else needs to change.
 */
class BusSourcesProvider(
    private val repository: BusRepository,
    private val priceSource: TransportPriceSource?,
) : TrainsSourcesProvider {

    override suspend fun collectSourceEntries(): List<SourceEntry> {
        val entries = ArrayList<SourceEntry>()
        for (read in repository.lastReads()) {
            entries += SourceEntry(
                titleAr = read.titleAr,
                detailAr = read.detailAr,
                url = read.url,
                readAt = read.readAt,
                datasetCheckedAt = read.datasetCheckedAt,
            )
        }
        priceSource?.let { BusFallback.snapshotMeta(it) }?.let { (travelDate, fetchedAt) ->
            entries += SourceEntry(
                titleAr = TransitServicesChrome.tr("أتوبيسات بين المدن — عينة أسعار محفوظة"),
                detailAr = TransitServicesChrome.tr("عينة ليوم {date}، اتقرت {read} — أسعار بداية مش ثابتة، ومش مقاعد حية", mapOf("date" to travelDate, "read" to fetchedAt)),
                url = null,
                readAt = null,
                datasetCheckedAt = fetchedAt,
            )
        }
        // Handoff operators: the booking site IS the source the user can verify on.
        entries += SourceEntry(
            titleAr = TransitServicesChrome.tr("وايت باص — الحجز"),
            detailAr = TransitServicesChrome.tr("الحجز من موقع الشركة؛ مفيش واجهة عامة للمقاعد والأسعار"),
            url = "https://whitebusegypt.com",
            readAt = null,
        )
        entries += SourceEntry(
            titleAr = TransitServicesChrome.tr("شركات القطاع العام — الحجز"),
            detailAr = TransitServicesChrome.tr("الحجز من تطبيق «سهل» أو الخط الساخن 5900؛ مفيش حجز أونلاين هنا"),
            url = null,
            readAt = null,
        )
        return entries
    }
}
