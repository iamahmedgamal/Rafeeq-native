package eg.rafeeq.app.migration

import org.json.JSONObject

/** Result of importing the one-time dump of the old WebView storage. */
data class ImportResult(val keys: Map<String, String>, val vaultDocs: Int, val problems: List<String>) {
    val ok get() = problems.isEmpty()
}

/**
 * The hidden one-shot reader produces {"ls":{key:jsonString,...},"vault":{"meta":..., "docs":[...]}}.
 * Only keys we know are kept; each JSON value must parse. Nothing is deleted from the old store here.
 */
object LegacyImport {
    val KNOWN = setOf(
        // The family keys that carry a medical record or a growth measurement (medications, labs, fevers,
        // vitals, doses, the infant log, growth) are not imported any more: the sections that showed them left
        // the app on 12 Dec 2026.
        "rfq_expenses_v1", "rfq_expenses_settings_v1", "rfq_fam_members",
        "rfq_fam_self_role", "rfq_monthly_budget_limit",
        "rfq_budget_categories", "rfq_notif_prefs", "rfq_fav_places", "rfq_metro_saved", "rfq_vault_v2"
    )

    fun parse(dump: String, parseJson: (String) -> Boolean = ::looksLikeJson): ImportResult {
        val problems = mutableListOf<String>()
        val root = try { JSONObject(dump) } catch (e: Exception) { return ImportResult(emptyMap(), 0, listOf("bad_dump")) }
        val ls = root.optJSONObject("ls") ?: JSONObject()
        val out = linkedMapOf<String, String>()
        for (k in ls.keys()) {
            if (k !in KNOWN && !k.startsWith("rfq_goals")) continue
            val v = ls.optString(k)
            if (parseJson(v)) out[k] = v else problems += "bad_json:$k"
        }
        val docs = root.optJSONObject("vault")?.optJSONArray("docs")?.length() ?: 0
        val expected = root.optInt("expectedVaultDocs", docs)
        if (expected != docs) problems += "vault_count_mismatch:$expected!=$docs"
        return ImportResult(out, docs, problems)
    }

    private fun looksLikeJson(s: String) = try { org.json.JSONTokener(s).nextValue(); true } catch (e: Exception) { false }
}
