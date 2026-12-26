package eg.rafeeq.app.transit

/**
 * «متاح مؤكد» — one rule for the whole app (review, 25 Dec).
 *
 * The unified search counted a row as confirmed available when the operator answered "available" without a
 * count (`UnifiedSeats.AvailableWithoutCount`), while the live bus board dropped the very same trip because it
 * carried no count (`LiveSeatsCards` filtered on `seatsLeft > 0`). One trip therefore appeared under
 * «المتاح بس» on the unified screen and vanished on the bus board.
 *
 * The truth rule the live sources already carry decides it, and it is the conservative one: a count above zero
 * is a confirmed seat, zero with standing places left is still a place on the bus, and a missing count is
 * unknown - never a guess (Ahmed, 11 Dec: a number that is not certain is dropped, not invented).
 */
object SeatAvailabilityRule {
    fun confirmed(seatsLeft: Int?, standingLeft: Int? = null): Boolean = when {
        seatsLeft == null || seatsLeft < 0 -> false
        seatsLeft > 0 -> true
        else -> (standingLeft ?: 0) > 0
    }
}
