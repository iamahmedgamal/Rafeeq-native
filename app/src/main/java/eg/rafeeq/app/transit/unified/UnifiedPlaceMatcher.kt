package eg.rafeeq.app.transit.unified

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.app.transit.bus.normaliseBusPlaceName
import eg.rafeeq.trains.EnrStation
import eg.rafeeq.trains.EnrStations

enum class MatchConfidence {
    EXACT_NAME,
    VERIFIED_ALIAS,
    VERIFIED_CITY_MEMBERSHIP,
}

sealed interface PlaceMatch<out T> {

    data class Matched<T>(
        val places: List<T>,
        val confidence: MatchConfidence,
    ) : PlaceMatch<T>

    data class Refused(
        val issue: UnifiedIssue,
    ) : PlaceMatch<Nothing>
}

object UnifiedPlaceMatcher {

    private fun key(value: String): String =
        normaliseBusPlaceName(value)

    private fun railKey(value: String): String =
        EnrStations.searchKey(value)

    /**
     * Matching data, not UI copy.
     *
     * Aliases supported by the supplied EnrStations.kt
     * and the existing TripPlanner city groups.
     */
    private val railAliases = mapOf(
        railKey("رمسيس") to railKey("القاهره"),
        railKey("الشهداء") to railKey("القاهره"),
        railKey("القاهرة (رمسيس)") to railKey("القاهره"),
        railKey("بشتيل") to railKey("صعيد مصر"),
        railKey("بشتيل الجديدة") to railKey("صعيد مصر"),
        railKey("القاهرة (بشتيل)") to railKey("صعيد مصر"),
        railKey("الإسكندرية (سيدي جابر)") to railKey("سيدي جابر"),
    )

    /**
     * Directional widening, matching the supplied TripPlanner.
     * Only a CITY may expand.
     */
    private val railCityGroups = mapOf(
        railKey("القاهرة") to listOf(
            railKey("القاهره"),
            railKey("صعيد مصر"),
        ),
        railKey("الإسكندرية") to listOf(
            railKey("الاسكندريه"),
            railKey("سيدي جابر"),
        ),
    )

    private fun refusal(
        kind: UnifiedIssueKind,
        message: String,
    ): PlaceMatch.Refused =
        PlaceMatch.Refused(UnifiedIssue(kind, message))

    fun matchRail(
        wanted: UnifiedPlace,
        stations: List<EnrStation> = EnrStations.ALL,
    ): PlaceMatch<EnrStation> {

        val wantedKey = railKey(wanted.name)

        if (wantedKey.isEmpty()) {
            return refusal(
                UnifiedIssueKind.NO_MATCH,
                "اسم المحطة مش واضح.",
            )
        }

        val candidates = stations.filterNot {
            EnrStations.isEnrServicePoint(it)
        }

        val group = if (wanted.kind == UnifiedPlaceKind.CITY) {
            railCityGroups[wantedKey]
        } else {
            null
        }

        if (group != null) {
            val matches = candidates.filter {
                railKey(it.ar) in group
            }.distinctBy { it.id }

            if (matches.isNotEmpty()) {
                return PlaceMatch.Matched(
                    matches,
                    MatchConfidence.VERIFIED_CITY_MEMBERSHIP,
                )
            }
        }

        val alias = railAliases[wantedKey]

        val exact = candidates.filter { station ->
            val ar = railKey(station.ar)
            val en = railKey(station.en)

            ar == wantedKey ||
                en == wantedKey ||
                (alias != null && ar == alias)
        }.distinctBy { it.id }

        return when {
            exact.size == 1 -> PlaceMatch.Matched(
                exact,
                if (alias != null) {
                    MatchConfidence.VERIFIED_ALIAS
                } else {
                    MatchConfidence.EXACT_NAME
                },
            )

            exact.size > 1 -> refusal(
                UnifiedIssueKind.AMBIGUOUS_MATCH,
                "لقينا أكتر من محطة قطار بنفس الاسم، ومش هنختار واحدة من غير تأكيد.",
            )

            else -> refusal(
                UnifiedIssueKind.NO_MATCH,
                "«${wanted.name}» مش مربوطة بمحطة في الحجز الرسمي للقطارات.",
            )
        }
    }

    fun matchBus(
        wanted: UnifiedPlace,
        operatorId: String,
        operatorPlaces: List<BusPlace>,
        departure: Boolean,
    ): PlaceMatch<BusPlace> {

        val wantedKey = key(wanted.name)

        if (wantedKey.isEmpty()) {
            return refusal(
                UnifiedIssueKind.NO_MATCH,
                "اسم المكان مش واضح.",
            )
        }

        // Never take a stop published by another operator.
        val own = operatorPlaces.filter {
            it.operator == operatorId && it.id.isNotBlank()
        }

        fun permitted(place: BusPlace): Boolean =
            if (departure) place.sellsFrom else place.sellsTo

        val requestedRegion = wanted.region
            ?.let(::key)
            ?.takeIf { it.isNotEmpty() }

        fun regionCompatible(place: BusPlace): Boolean {
            if (requestedRegion == null) return true

            // A city code is a city, not a station with an unknown region.
            if (place.cityCode != null) {
                return key(place.name) == requestedRegion
            }

            return place.region?.let(::key) == requestedRegion
        }

        val exactAll = own.filter { place ->
            key(place.name) == wantedKey ||
                place.nameEn?.let(::key) == wantedKey
        }

        val exact = exactAll.filter(::regionCompatible)

        /*
         * A city selection may expand through a published region.
         *
         * This is how a Go Bus city reaches all its real stations.
         * A High Jet stop with region == null cannot enter this branch.
         */
        if (wanted.kind == UnifiedPlaceKind.CITY) {

            val byRegion = own.filter { place ->
                place.region?.let(::key) == wantedKey &&
                    regionCompatible(place)
            }

            /*
             * Distribusion city codes are searchable endpoints.
             * Keep a city-level search as one city-level request.
             */
            val cityEndpoints = exact.filter {
                !it.cityCode.isNullOrBlank()
            }.distinctBy { it.id }

            if (cityEndpoints.isNotEmpty()) {

                val usable = cityEndpoints.filter(::permitted)

                if (usable.size > 1) {
                    return refusal(
                        UnifiedIssueKind.AMBIGUOUS_MATCH,
                        "الشركة عندها أكتر من كود للمدينة دي، ومش واضح أنهي واحد نستخدمه.",
                    )
                }

                if (usable.size == 1) {
                    return PlaceMatch.Matched(
                        usable,
                        MatchConfidence.EXACT_NAME,
                    )
                }

                return directionRefusal(wanted, departure)
            }

            if (byRegion.isNotEmpty()) {
                val usable = byRegion
                    .filter(::permitted)
                    .distinctBy { it.id }

                if (usable.isEmpty()) {
                    return directionRefusal(wanted, departure)
                }

                return PlaceMatch.Matched(
                    usable,
                    MatchConfidence.VERIFIED_CITY_MEMBERSHIP,
                )
            }
        }

        /*
         * A station pick never silently widens to an entire city.
         * For a city pick, a station published in a different region
         * is not evidence that it belongs to the requested city.
         */
        val compatibleExact = exact.filter { place ->
            when (wanted.kind) {
                UnifiedPlaceKind.STOP ->
                    place.cityCode == null

                UnifiedPlaceKind.CITY ->
                    place.region.isNullOrBlank() ||
                        place.region.let(::key) == wantedKey
            }
        }

        val usable = compatibleExact
            .filter(::permitted)
            .distinctBy { it.id }

        if (usable.size == 1) {
            return PlaceMatch.Matched(
                usable,
                MatchConfidence.EXACT_NAME,
            )
        }

        if (usable.size > 1) {
            return refusal(
                UnifiedIssueKind.AMBIGUOUS_MATCH,
                "في أكتر من محطة باسم «${wanted.name}» عند الشركة. اختار محطة محددة.",
            )
        }

        if (compatibleExact.isNotEmpty()) {
            return directionRefusal(wanted, departure)
        }

        if (exactAll.isNotEmpty() && requestedRegion != null) {
            return refusal(
                UnifiedIssueKind.UNVERIFIED_REGION,
                "مش قادرين نأكد إن محطة «${wanted.name}» تبع المدينة اللي اخترتها.",
            )
        }

        if (
            operatorId == BusOperatorIds.HIGHJET &&
            wanted.kind == UnifiedPlaceKind.CITY &&
            own.any { it.region.isNullOrBlank() }
        ) {
            return refusal(
                UnifiedIssueKind.UNVERIFIED_REGION,
                "هاي جيت ناشرة أسماء المحطات من غير المدينة التابعة ليها، ومقدرناش نطابق «${wanted.name}» بثقة.",
            )
        }

        return refusal(
            UnifiedIssueKind.NO_MATCH,
            "ملقيناش «${wanted.name}» بنفس الاسم في محطات الشركة، فمش هنسألها عن محطة مختلفة.",
        )
    }

    private fun directionRefusal(
        wanted: UnifiedPlace,
        departure: Boolean,
    ): PlaceMatch.Refused {
        return if (departure) {
            refusal(
                UnifiedIssueKind.WRONG_DIRECTION,
                "الشركة مش بتعرض ركوب من «${wanted.name}» في قائمة المحطات.",
            )
        } else {
            refusal(
                UnifiedIssueKind.WRONG_DIRECTION,
                "الشركة مش بتعرض نزول في «${wanted.name}» في قائمة المحطات.",
            )
        }
    }
}
