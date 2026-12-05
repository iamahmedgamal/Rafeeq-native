package eg.rafeeq.app.family

/**
 * Family.jsx:716. A guide's text can arrive edited, and an edit that has not been checked yet must not borrow
 * the original source's name. The bundled guides carry no edit at all; this is the branch that renders if one
 * ever does, and it stays out of the generated data file so regeneration cannot drop it.
 */
object FamilyGuidesEdit {

    fun isUnconfirmed(guide: QaGuide): Boolean = guide.edit?.verification == "unconfirmed"

    /** utils/dateFormat.js dmy: Egyptian day/month/year order whatever the phone language is. */
    fun dmy(value: String): String =
        Regex("(?<![\\d-])(\\d{4})-(\\d{2})-(\\d{2})(?![\\dT])").replace(value) {
            it.groupValues[3] + "/" + it.groupValues[2] + "/" + it.groupValues[1]
        }

    /** Only an https source is offered as a link; anything else is shown as text with no link. */
    fun sourceUrl(guide: QaGuide): String? = guide.edit?.sourceUrl?.takeIf { it.startsWith("https://") }
}
