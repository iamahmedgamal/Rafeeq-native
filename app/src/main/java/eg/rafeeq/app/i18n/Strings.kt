package eg.rafeeq.app.i18n

/** Lookup order the user sees: remote label override, then i18nData.js DICT.ar, then the fallback passed by the caller (the App.jsx literal). The app is Arabic only (getSavedLang returns 'ar'). */
object Strings {
    @Volatile var remote: Map<String, String> = emptyMap()
    fun t(key: String, fallback: String = key): String = remote[key]?.takeIf { it.isNotBlank() } ?: DictData.ar[key] ?: fallback
}
