package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.Interchange
import eg.rafeeq.app.transit.MetroRoute
import eg.rafeeq.app.transit.Step

internal object MetroDesignLogic {

    const val UNPUBLISHED_TIME = "غير معلن"

    const val UNPUBLISHED_ROW = "المواعيد مش منشورة"

    data class StationRow(
        val station: String,
        val line: String?,
        val interchange: Interchange?,
        val first: Boolean,
        val last: Boolean,
        val arrival: String? = null,
        val departure: String? = null,
    )

    data class TimePresentation(
        val arrival: String?,
        val departure: String?,
        val message: String?,
    )

    fun timeText(value: String?): String {
        return value
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: UNPUBLISHED_TIME
    }

    fun times(
        arrival: String?,
        departure: String?,
        first: Boolean,
        last: Boolean,
    ): TimePresentation {
        val visibleArrival = if (!first || last) {
            arrival?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        val visibleDeparture = if (!last || first) {
            departure?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        if (visibleArrival == null && visibleDeparture == null) {
            return TimePresentation(
                arrival = null,
                departure = null,
                message = UNPUBLISHED_ROW,
            )
        }

        return TimePresentation(
            arrival = if (!first || last) {
                timeText(visibleArrival)
            } else {
                null
            },
            departure = if (!last || first) {
                timeText(visibleDeparture)
            } else {
                null
            },
            message = null,
        )
    }

    fun routeRows(route: MetroRoute): List<StationRow> {
        return stationRows(
            steps = route.steps,
            interchanges = route.interchanges,
        )
    }

    fun stationRows(
        steps: List<Step>,
        interchanges: List<Interchange>,
    ): List<StationRow> {
        return steps.mapIndexed { index, step ->
            val nextLine = steps.getOrNull(index + 1)?.line

            val interchange = if (
                index > 0 &&
                index < steps.lastIndex
            ) {
                interchanges.firstOrNull {
                    it.station == step.station &&
                        it.from == step.line &&
                        it.to == nextLine
                }
            } else {
                null
            }

            StationRow(
                station = step.station,
                line = step.line,
                interchange = interchange,
                first = index == 0,
                last = index == steps.lastIndex,
            )
        }
    }

    fun lineRows(
        stations: List<String>,
        line: String,
    ): List<StationRow> {
        return stations.mapIndexed { index, station ->
            StationRow(
                station = station,
                line = line,
                interchange = null,
                first = index == 0,
                last = index == stations.lastIndex,
            )
        }
    }

    fun lineSequences(
        main: List<String>,
        branch: List<String>,
    ): List<List<String>> {
        return buildList {
            if (main.isNotEmpty()) {
                add(main)
            }

            if (branch.isNotEmpty() && branch != main) {
                add(branch)
            }
        }
    }

    fun stationCountText(count: Int): String {
        return when (count) {
            1 -> "محطة واحدة"
            2 -> "محطتان"
            in 3..10 -> "$count محطات"
            else -> "$count محطة"
        }
    }

    fun routeLines(route: MetroRoute): List<String> {
        return route.steps.mapNotNull { it.line }.distinct()
    }

    fun includesPlannedLine(route: MetroRoute): Boolean {
        return route.steps.any { it.line == "line4" }
    }
}
