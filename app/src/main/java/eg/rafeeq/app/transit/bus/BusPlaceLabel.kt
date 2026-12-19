package eg.rafeeq.app.transit.bus

/**
 * The title a picker row (and the picker field itself) shows for a place: the operator's own spelling, plus the
 * English name in brackets in English mode only.
 *
 * A null suffix must never be concatenated. `displayName + null` compiles, because Kotlin has
 * `String.plus(Any?)`, and it prints the literal word "null": that is what put «الجيزةnull» and «الإسكندريةnull»
 * on screen in Arabic mode (19 Dec), from `displayName + (if (en) … else null) ?: ""` — the `?:` binds to the
 * whole sum, so the empty string only replaced the result when `displayName` itself was null, which it never is.
 *
 * Kept in its own file, with no Compose and no network, so the rule is unit-tested on the JVM.
 */
fun busPlaceLabel(displayName: String, nameEn: String?, lang: String): String {
    if (lang != "en") return displayName
    // Trim before stripping the country suffix, so " EG " and "Alexandria EG" both reduce to the name alone;
    // a bare "EG" left over is the country code, not a name, and is dropped rather than printed in brackets.
    val en = nameEn?.trim()?.removeSuffix(" EG")?.trim()
    return if (en.isNullOrEmpty() || en == "EG" || en == displayName) displayName else "$displayName ($en)"
}
