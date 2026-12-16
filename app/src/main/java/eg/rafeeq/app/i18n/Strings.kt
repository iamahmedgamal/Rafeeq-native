package eg.rafeeq.app.i18n

/** Lookup: remote label override, then DictData for the chosen language, then caller fallback.
 * Language is persisted as rfq_lang (ar default, en explicit) and drives layout direction in RafeeqTheme. */
object Strings {
    @Volatile var remote: Map<String, String> = emptyMap()
    @Volatile var lang: String = "ar"
    fun t(key: String, fallback: String = key): String =
        remote[key]?.takeIf { it.isNotBlank() }
            ?: (if (lang == "en") DictData.en[key] else DictData.ar[key])
            ?: DictData.ar[key] ?: fallback
}
