package eg.rafeeq.app.transit.busdata

import eg.rafeeq.app.i18n.TransitServicesChrome

/**
 * Microbus fare suggestions (Ahmed fare rule, 2026-12-12).
 *
 * Microbus lines carry NO price in app data or display. The only fare a
 * microbus line may ever show is one a registered user suggested and a
 * reviewer approved, labelled user-suggested with the review date and
 * never presented as official. Pending and rejected suggestions are
 * never shown publicly; the suggester sees their own state.
 *
 * Review queue lives server-side (dashboard moderates); this model is
 * the client contract: submit payload, validation, display labels.
 * Approved amounts are data, editable/removable from the dashboard
 * without an app rebuild.
 */

enum class FareReviewState { PENDING, APPROVED, REJECTED }

data class MicrobusFareSuggestion(
    val lineId: String,
    val lineLabel: String?,
    val amountEgp: Double,
    /** Registered user required; uid never displayed. */
    val suggestedByUid: String,
    val suggestedByName: String?,
    val createdAtIso: String,
    val state: FareReviewState = FareReviewState.PENDING,
    val reviewedAtIso: String? = null,
) {
    /**
     * Public label: approved only, always user-suggested + review date,
     * never official. Pending/rejected return null (not shown).
     */
    fun publicLabelAr(): String? {
        if (state != FareReviewState.APPROVED) return null
        val amount = if (amountEgp % 1.0 == 0.0) amountEgp.toInt().toString() else amountEgp.toString()
        val parts = mutableListOf(
            TransitServicesChrome.tr("{amount} جنيه", mapOf("amount" to amount)),
            TransitServicesChrome.tr("أجرة مقترحة من مستخدم"),
            TransitServicesChrome.tr("مش رسمية"),
        )
        reviewedAtIso?.take(10)?.takeIf { it.isNotBlank() }?.let {
            parts += TransitServicesChrome.tr("اتراجعت بتاريخ {date}", mapOf("date" to it))
        }
        return parts.joinToString(" · ")
    }

    /** What the suggester sees about their own suggestion. */
    fun ownStateLabelAr(): String = when (state) {
        FareReviewState.PENDING -> TransitServicesChrome.tr("اقتراحك قيد المراجعة")
        FareReviewState.APPROVED -> TransitServicesChrome.tr("اقتراحك اتقبل وبيظهر للمستخدمين")
        FareReviewState.REJECTED -> TransitServicesChrome.tr("اقتراحك ما اتقبلش")
    }

    /** Document a submit writes; review fields are server/dashboard owned. */
    fun submitPayload(): Map<String, Any?> = linkedMapOf(
        "lineId" to lineId,
        "lineLabel" to lineLabel,
        "amountEgp" to amountEgp,
        "createdBy" to suggestedByUid,
        "createdByName" to suggestedByName,
        "createdAt" to createdAtIso,
        "status" to "pending",
    )
}

object MicrobusFareSuggest {
    /** Sanity cap against typos/abuse; dashboard review is the real gate. */
    const val MAX_AMOUNT_EGP = 200.0

    sealed interface Result {
        data class Ok(val suggestion: MicrobusFareSuggestion) : Result
        data class Error(val messageAr: String) : Result
    }

    fun validate(
        lineId: String?,
        lineLabel: String?,
        amountEgp: Double?,
        uid: String?,
        displayName: String?,
        createdAtIso: String,
    ): Result {
        if (uid.isNullOrBlank()) {
            return Result.Error(TransitServicesChrome.tr("سجّل دخولك الأول عشان تقترح أجرة"))
        }
        if (lineId.isNullOrBlank()) return Result.Error(TransitServicesChrome.tr("اختار الخط الأول"))
        if (amountEgp == null || amountEgp.isNaN() || amountEgp <= 0.0) {
            return Result.Error(TransitServicesChrome.tr("اكتب أجرة صحيحة أكبر من صفر"))
        }
        if (amountEgp > MAX_AMOUNT_EGP) {
            return Result.Error(TransitServicesChrome.tr("الأجرة دي كبيرة قوي، اتأكد من الرقم"))
        }
        return Result.Ok(
            MicrobusFareSuggestion(
                lineId = lineId,
                lineLabel = lineLabel,
                amountEgp = amountEgp,
                suggestedByUid = uid,
                suggestedByName = displayName,
                createdAtIso = createdAtIso,
            ),
        )
    }

    fun stateOf(status: String?): FareReviewState = when (status) {
        "approved" -> FareReviewState.APPROVED
        "rejected" -> FareReviewState.REJECTED
        else -> FareReviewState.PENDING
    }
}
