package eg.rafeeq.app.services

/**
 * One paper, three answers — where it comes from, how it is issued, and what it costs (19 Dec 2026).
 *
 * A paper row on the service page used to be a tick box and nothing else: how a paper is obtained was only
 * reachable through «محتاج ورق تاني الأول؟», and only for the papers that fold happened to list. This file holds
 * the answers as data, so the checklist row, the gathered «قائمة الأوراق» screen and the paper page itself read
 * one table instead of three. Nothing here writes a fact of its own: the issuing record is a service in the same
 * catalogue (a national ID card, a birth certificate, a criminal record…), and every line the page shows is read
 * out of that record. Where the record publishes nothing, the page says so — it never fills the gap with a guess.
 *
 * Pure Kotlin on purpose: no Android, no Compose, so the rules can be compiled and run on their own
 * (tools/paper-guide-check.sh) and proven against the web's utils/paperGuide.js case for case.
 */
data class PaperFee(val label: String, val price: String?, val state: String)

/** The issuing service, as the paper page needs it. Built from a catalogue row by [of]. */
data class PaperIssuer(
    val id: String,
    val name: String,
    val office: String,
    val online: String,
    val steps: List<String>,
    val fees: List<PaperFee>,
)

/**
 * What the page can say, and what it has to admit it does not have. The three gaps are separate on purpose: an
 * issuing record can publish its office and its steps and still publish no fee, and one collapsed sentence would
 * hide the part it does know.
 */
data class PaperFacts(
    val where: String,
    val online: String,
    val steps: List<String>,
    val fees: List<PaperFee>,
    val gapWhere: Boolean,
    val gapHow: Boolean,
    val gapFee: Boolean,
)

object PaperGuide {
    /**
     * Which paper is issued by which service. The same table the screen has always used to add a missing paper's
     * fee to the trip estimate and to offer «إزاي أطلعها؟»; it lives here now so the three places cannot disagree.
     */
    val ISSUERS: List<Pair<String, String>> = listOf(
        "ميلاد" to "birth-cert", "بطاقة" to "id-card", "قيد عائلي" to "family-record", "زواج" to "marriage-doc",
        "وفاة" to "death-cert", "فيش" to "criminal-record", "تجنيد" to "military-cert", "جيش" to "military-cert",
        "تأمين" to "insurance", "جواز" to "passport", "رخصة" to "driving", "تموين" to "ration-card",
        "إقامة" to "address-change",
    )

    /**
     * A service never issues the paper it asks for: the birth-certificate service asks for a national ID, and the
     * national ID service asks for a birth certificate, so the current service is skipped rather than matched.
     */
    fun issuerId(text: String, currentServiceId: String): String? =
        ISSUERS.firstOrNull { (keyword, id) -> id != currentServiceId && text.contains(keyword) }?.second

    fun of(id: String, name: String, office: String, online: String, steps: List<String>, fees: List<PaperFee>) =
        PaperIssuer(id = id, name = name, office = office.trim(), online = online.trim(), steps = steps, fees = fees)

    fun facts(issuer: PaperIssuer?): PaperFacts {
        val where = issuer?.office.orEmpty()
        val online = issuer?.online.orEmpty()
        val steps = issuer?.steps.orEmpty()
        val fees = issuer?.fees.orEmpty()
        return PaperFacts(
            where = where,
            online = online,
            steps = steps,
            fees = fees,
            gapWhere = where.isBlank(),
            gapHow = online.isBlank() && steps.isEmpty(),
            gapFee = fees.isEmpty(),
        )
    }

    // Said when the catalogue holds no issuing record for the paper. The wording stays inside what is known: the
    // app has no published source for this paper, and the authority that asks for it is where the reader should look.
    const val WHERE_UNKNOWN = "مفيش عندنا مصدر منشور لمكان استخراج الورقة دي؛ اسأل الجهة اللي بتطلبها."
    const val HOW_UNKNOWN = "مفيش خطوات منشورة عندنا لاستخراج الورقة دي؛ اسأل الجهة اللي بتطلبها."
    const val FEE_UNKNOWN = "مفيش رسم منشور عندنا للورقة دي؛ اسأل الجهة اللي بتطلبها."

    /** The route the checklist row pushes: service id, the case it belongs to (empty when none), and the row. */
    fun route(serviceId: String, caseId: String?, index: Int) = "paper:$serviceId|${caseId ?: ""}|$index"

    /** A route back into its three parts, or null when the route is not a paper route. */
    fun parseRoute(route: String?): Triple<String, String?, Int>? {
        val body = route?.takeIf { it.startsWith("paper:") }?.removePrefix("paper:") ?: return null
        val parts = body.split("|")
        if (parts.size != 3) return null
        val index = parts[2].toIntOrNull() ?: return null
        return Triple(parts[0], parts[1].ifBlank { null }, index)
    }
}
