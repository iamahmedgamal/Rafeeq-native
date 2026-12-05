package eg.rafeeq.app.ui.theme

// GENERATED from index.css by gen_theme.mjs. Do not edit by hand.
import androidx.compose.ui.graphics.Color

data class RafeeqPalette(val brand: Color, val brandLight: Color, val nile: Color, val paper: Color, val line: Color, val mint: Color, val mintWash: Color, val ink: Color, val night: Color, val night2: Color, val nightLine: Color, val brass: Color) {
    /**
     * Danger and warning tokens. The legacy carried one Tailwind value each with no dark variant, and both
     * measured under 4.5:1: amber-500 (about 2:1) on the light paper surface, rose-600 (about 3.7:1) on the
     * classic night surface. They are per-palette now - amber-700 and red-700 on the light surfaces, amber-300
     * and red-300 on the dark ones - measured against each palette's own surface, not against pure white.
     * ThemeContrastTest measures every semantic text token against its palette surface and fails under 4.5:1.
     * The generator that writes this file has to carry these two sets; this edit is the same change by hand.
     */
    fun danger(dark: Boolean): Color = if (dark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
    fun dangerSoft(dark: Boolean): Color = if (dark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
    fun warning(dark: Boolean): Color = if (dark) Color(0xFFFCD34D) else Color(0xFFB45309)
}

object RafeeqThemes {
  val all: Map<String, RafeeqPalette> = mapOf(
    "classic" to RafeeqPalette(Color(0xFF0F766E), Color(0xFF7EDAC7), Color(0xFF123F46), Color(0xFFF4F7F6), Color(0xFFDCE6E3), Color(0xFFBDE5D9), Color(0xFFE4F2EE), Color(0xFF172A2E), Color(0xFF091D20), Color(0xFF0F292D), Color(0xFF2C4E54), Color(0xFFF4B942)),
    "royal_gold" to RafeeqPalette(Color(0xFF8B5E13), Color(0xFFF0C46E), Color(0xFF202A36), Color(0xFFF8F5EE), Color(0xFFDCE6E3), Color(0xFFECD8AC), Color(0xFFF6ECD6), Color(0xFF172A2E), Color(0xFF12161C), Color(0xFF1C222B), Color(0xFF323A46), Color(0xFFF4B942)),
    "emerald_night" to RafeeqPalette(Color(0xFF047857), Color(0xFF6EDCAA), Color(0xFF064E3B), Color(0xFFF0F8F4), Color(0xFFDCE6E3), Color(0xFFB4E6CD), Color(0xFFDCF4E9), Color(0xFF172A2E), Color(0xFF041A14), Color(0xFF092A21), Color(0xFF164638), Color(0xFFF4B942)),
    "midnight_indigo" to RafeeqPalette(Color(0xFF0369A1), Color(0xFF7DC8F5), Color(0xFF1E3A8A), Color(0xFFF2F6FC), Color(0xFFDCE6E3), Color(0xFFBED6F5), Color(0xFFE0ECFC), Color(0xFF172A2E), Color(0xFF0A142C), Color(0xFF112042), Color(0xFF243864), Color(0xFFF4B942)),
    "burgundy_velvet" to RafeeqPalette(Color(0xFFBE123C), Color(0xFFFA96AA), Color(0xFF4C0519), Color(0xFFFAF4F5), Color(0xFFDCE6E3), Color(0xFFF5C4CE), Color(0xFFFCE4E9), Color(0xFF172A2E), Color(0xFF1E080F), Color(0xFF300D1A), Color(0xFF501C2D), Color(0xFFF4B942)),
    "royal_violet" to RafeeqPalette(Color(0xFF6D28D9), Color(0xFFC4AAFA), Color(0xFF3B0764), Color(0xFFF6F4FC), Color(0xFFDCE6E3), Color(0xFFD6CAFA), Color(0xFFECE6FD), Color(0xFF172A2E), Color(0xFF160926), Color(0xFF240F3E), Color(0xFF3E2262), Color(0xFFF4B942)),
    "papyrus_sand" to RafeeqPalette(Color(0xFF985617), Color(0xFFF6C480), Color(0xFF5C3412), Color(0xFFFAF6EE), Color(0xFFE8DECC), Color(0xFFEBD6B0), Color(0xFFF5EBD7), Color(0xFF172A2E), Color(0xFF1C120A), Color(0xFF2A1C10), Color(0xFF4A3420), Color(0xFFF4B942)),
    "mediterranean_breeze" to RafeeqPalette(Color(0xFF0070A9), Color(0xFF7DD3FC), Color(0xFF0C4A6E), Color(0xFFF2F8FC), Color(0xFFD8E8F4), Color(0xFFBAE6FD), Color(0xFFE0F2FE), Color(0xFF172A2E), Color(0xFF081C2C), Color(0xFF0E2A42), Color(0xFF1E4466), Color(0xFFF4B942)),
    "nubian_terracotta" to RafeeqPalette(Color(0xFFBC3F0B), Color(0xFFFDBA74), Color(0xFF7C2D12), Color(0xFFFCF6F2), Color(0xFFEEDCD2), Color(0xFFFED7AA), Color(0xFFFEEBE0), Color(0xFF172A2E), Color(0xFF200E08), Color(0xFF30160E), Color(0xFF54281A), Color(0xFFF4B942)),
    "emerald_calm" to RafeeqPalette(Color(0xFF0F766E), Color(0xFF5EEAD4), Color(0xFF0B4F4A), Color(0xFFF4FBF9), Color(0xFFD6E8E2), Color(0xFF99F6E4), Color(0xFFE1F7F2), Color(0xFF183633), Color(0xFF051F1E), Color(0xFF0A2D2B), Color(0xFF204C48), Color(0xFFF4B942)),
    "nile_mist" to RafeeqPalette(Color(0xFF1D4ED8), Color(0xFF93C5FD), Color(0xFF1E3A8A), Color(0xFFF4F7FF), Color(0xFFDCE4F5), Color(0xFFBFDBFE), Color(0xFFE8F0FF), Color(0xFF1E293B), Color(0xFF0A142C), Color(0xFF112042), Color(0xFF243864), Color(0xFFF4B942)),
    "graphite_slate" to RafeeqPalette(Color(0xFF475569), Color(0xFFCBD5E1), Color(0xFF1E293B), Color(0xFFF5F6F8), Color(0xFFDFE3E9), Color(0xFFCBD5E1), Color(0xFFE8ECF1), Color(0xFF181E28), Color(0xFF0C0E12), Color(0xFF14171D), Color(0xFF2A2F3A), Color(0xFFF4B942)),
    "warm_night" to RafeeqPalette(Color(0xFFAE5008), Color(0xFFFDBA74), Color(0xFF78350F), Color(0xFFFFFBF2), Color(0xFFEEE2CF), Color(0xFFFDE68A), Color(0xFFFAF0DA), Color(0xFF432D1C), Color(0xFF23160D), Color(0xFF342114), Color(0xFF5B3C24), Color(0xFFF4B942))
  )
}
