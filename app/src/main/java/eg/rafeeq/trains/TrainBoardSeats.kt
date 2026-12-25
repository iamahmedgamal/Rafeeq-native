package eg.rafeeq.trains

import java.time.Instant

/** A display and filter must make the same decision about the exact same booking reply. */
internal enum class TrainBoardSeatKind { AVAILABLE, SOLD_OUT, COUNTER_ZERO, UNKNOWN }

internal data class TrainBoardSeats(val kind: TrainBoardSeatKind, val count: Int? = null)

internal fun bookingSeatsFresh(readAt: Instant, now: Instant): Boolean =
    !now.isBefore(readAt) && now.epochSecond - readAt.epochSecond < 120

internal fun boardSeats(train: Train, selectedClass: String, availabilityKnown: Boolean): TrainBoardSeats {
    if (!train.onSale || !availabilityKnown) return TrainBoardSeats(TrainBoardSeatKind.UNKNOWN)
    val rows = classesForFilter(train.classes, selectedClass)
    if (rows.isEmpty()) {
        // A total for the train cannot answer a particular class.
        if (selectedClass.isNotEmpty()) return TrainBoardSeats(TrainBoardSeatKind.UNKNOWN)
        val count = train.aggregateSeats
        return when {
            train.aggregateSoldOut && (count == null || count == 0) -> TrainBoardSeats(TrainBoardSeatKind.SOLD_OUT, count)
            train.aggregateSoldOut -> TrainBoardSeats(TrainBoardSeatKind.UNKNOWN)
            count != null && count > 0 -> TrainBoardSeats(TrainBoardSeatKind.AVAILABLE, count)
            count == 0 -> TrainBoardSeats(TrainBoardSeatKind.COUNTER_ZERO, 0)
            else -> TrainBoardSeats(TrainBoardSeatKind.UNKNOWN)
        }
    }
    val count = rows.sumOf { it.seatsRemaining.toLong() }.takeIf { it in 0..Int.MAX_VALUE }?.toInt()
        ?: return TrainBoardSeats(TrainBoardSeatKind.UNKNOWN)
    return when {
        count > 0 -> TrainBoardSeats(TrainBoardSeatKind.AVAILABLE, count)
        rows.all { it.availability() == ClassAvailability.SOLD_OUT } -> TrainBoardSeats(TrainBoardSeatKind.SOLD_OUT, 0)
        else -> TrainBoardSeats(TrainBoardSeatKind.COUNTER_ZERO, 0)
    }
}

internal fun matchesBoardAvailability(train: Train, selectedClass: String, availableOnly: Boolean,
                                      availabilityKnown: Boolean): Boolean {
    if (selectedClass.isNotEmpty() && classesForFilter(train.classes, selectedClass).isEmpty()) return false
    return !availableOnly || boardSeats(train, selectedClass, availabilityKnown).kind == TrainBoardSeatKind.AVAILABLE
}

/** A zero-result availability filter is not evidence that the trains or their seats do not exist. */
internal enum class AvailabilityFilterEmpty { NO_MATCHING_TRIPS, UNCONFIRMED, EXPLICITLY_SOLD_OUT, HAS_AVAILABLE }

internal fun availabilityFilterResult(
    candidates: List<Train>, selectedClass: String, availabilityKnown: Boolean,
): AvailabilityFilterEmpty {
    val applicable = candidates.filter { train ->
        // An unknown breakdown/timetable row cannot tell us a class is unavailable.
        selectedClass.isEmpty() || train.classes.isEmpty() || classesForFilter(train.classes, selectedClass).isNotEmpty()
    }
    if (applicable.isEmpty()) return AvailabilityFilterEmpty.NO_MATCHING_TRIPS
    val kinds = applicable.map { boardSeats(it, selectedClass, availabilityKnown).kind }
    return when {
        TrainBoardSeatKind.AVAILABLE in kinds -> AvailabilityFilterEmpty.HAS_AVAILABLE
        kinds.all { it == TrainBoardSeatKind.SOLD_OUT } -> AvailabilityFilterEmpty.EXPLICITLY_SOLD_OUT
        else -> AvailabilityFilterEmpty.UNCONFIRMED
    }
}
