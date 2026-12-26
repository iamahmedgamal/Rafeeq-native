package eg.rafeeq.app.services

/**
 * The one-line facts about a service that more than one surface needs: what it costs, how many papers it asks for,
 * and which channel it is done in.
 *
 * It exists because the office card and the request-type card both summarise a service, and two summaries written
 * twice drift. The rules below are the ones the service page already follows, so a summary never claims more than the
 * page it opens:
 *
 * - A fee is shown only where its price is a published figure. `ServiceFee.price` is prose that can carry
 *   «غير مؤكد»; a number read out of that sentence would be an invented price, which is the one thing the app does
 *   not do. A row with no price, or an unsure one, is skipped and the caller says the fee is not published instead.
 * - Nothing is parsed. The label and the price are printed as the source wrote them, never summed, never averaged
 *   and never turned into a «تبدأ من» figure by arithmetic the source does not support.
 * - Papers are counted from the service's own list, and a service with no list says zero rather than a guess.
 */
object ServiceFacts {

    /** The marker the catalogue uses for a price nobody could confirm. */
    private const val UNSURE = "غير مؤكد"

    /** The fee rows whose price is a figure we may print, in the source's own order. */
    fun priced(fees: List<ServiceFee>): List<ServiceFee> = fees.filter { fee ->
        val price = fee.price?.trim()
        !price.isNullOrBlank() && !price.contains(UNSURE)
    }

    /** «{label}: {price}» of the first published fee row, or null when the service publishes no figure. */
    fun feeLine(fees: List<ServiceFee>): String? {
        val first = priced(fees).firstOrNull() ?: return null
        val price = first.price?.trim().orEmpty()
        val label = first.label.trim()
        return if (label.isEmpty()) price else "$label: $price"
    }

    /** How many further published fee rows the card is not showing. Zero when the one row is all there is. */
    fun moreFees(fees: List<ServiceFee>): Int = (priced(fees).size - 1).coerceAtLeast(0)

    /** How many papers the service asks for, from its own list. Zero when it publishes none. */
    fun papersCount(service: GovernmentService): Int =
        service.papers.size.takeIf { it > 0 } ?: service.documents.size
}
