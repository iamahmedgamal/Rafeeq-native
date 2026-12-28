package eg.rafeeq.app.config

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What the shell does with a tab id (main, 28 Dec 2026). A section the team paused on purpose says so in the words
 * the team wrote; an id that is not a section at all goes home. The sentence «القسم ده متوقف مؤقتاً من الإدارة» must
 * reach a person only when a person wrote it, so an unknown id can never produce it.
 */
class SectionGateTest {

    private fun cfg(vararg rows: Pair<String, RemoteSection>) = RemoteConfig(sections = rows.toMap())

    @Test
    fun anIdThatIsNotASectionIsUnknown() {
        assertEquals(SectionGate.UNKNOWN, RemoteConfig.BUNDLED.gate("papers"))
        assertEquals(SectionGate.UNKNOWN, RemoteConfig.BUNDLED.gate("documents"))
        assertEquals(SectionGate.UNKNOWN, RemoteConfig.BUNDLED.gate(""))
    }

    @Test
    fun aPausedSectionWithTheTeamsOwnWordsSaysSo() {
        val c = cfg(
            "transit" to RemoteSection(
                enabled = false,
                state = "maintenance",
                maintenance = "شغل على الخط الرابع، راجع بعد ساعة.",
                maintenanceEn = "Work on line 4, check back in an hour.",
            ),
        )
        assertEquals(SectionGate.PAUSED_BY_TEAM, c.gate("transit"))
    }

    @Test
    fun aSectionSwitchedOffWithNoWordsIsNotAPause() {
        assertEquals(SectionGate.UNKNOWN, cfg("transit" to RemoteSection(enabled = false)).gate("transit"))
        assertEquals(SectionGate.UNKNOWN, cfg("transit" to RemoteSection(state = "maintenance")).gate("transit"))
        assertEquals(SectionGate.UNKNOWN, cfg("transit" to RemoteSection(state = "hidden")).gate("transit"))
    }

    @Test
    fun anOpenSectionIsOpen() {
        assertEquals(SectionGate.OPEN, RemoteConfig.BUNDLED.gate("transit"))
        assertEquals(SectionGate.OPEN, RemoteConfig.BUNDLED.gate("home"))
        assertEquals(SectionGate.OPEN, RemoteConfig.BUNDLED.gate("profile"))
    }

    @Test
    fun aSectionThatMustNeverHideStaysOpen() {
        val home = cfg("home" to RemoteSection(enabled = false, state = "hidden", maintenance = "…"))
        assertEquals(SectionGate.OPEN, home.gate("home"))
        val products = cfg("products" to RemoteSection(enabled = false, maintenance = "…"))
        assertEquals(SectionGate.OPEN, products.gate("products"))
    }
}
