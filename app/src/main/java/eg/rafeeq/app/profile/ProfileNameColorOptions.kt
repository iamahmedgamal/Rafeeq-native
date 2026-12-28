package eg.rafeeq.app.profile

import eg.rafeeq.app.i18n.HomeProfileChrome

/**
 * Translate only while rendering. The generated AppThemes registry owns the stable Arabic keys,
 * IDs and hex values; caching translated strings once would freeze English labels after an EN→AR
 * switch in the same process. Profile edits still save the same hex value as before.
 */
fun profileNameColorOptions(): List<NameColorDef> =
    AppThemes.nameColors.map { it.copy(label = HomeProfileChrome.tr(it.label)) }
