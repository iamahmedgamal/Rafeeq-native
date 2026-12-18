package eg.rafeeq.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Ahmed (2026-12-18): «مش عايز زحزحة والعرض يكون كامل» — no side lane
 * for the Ask FAB anywhere, full-width content with 16dp on both sides,
 * and the only FAB clearance is the bottom clearance at the end of the
 * scroll. The vault card on Home used to carry a 64dp physical-right
 * lane (87d82ee1, guarded by the previous version of this test); that
 * lane is exactly the shift Ahmed rejected, so this gate now fails if
 * a side lane comes back — in the vault card, in the trains date row,
 * or as a fabLane helper in Kit. It does not prove the render: the
 * screenshot on the merged hash is still the check for that, including
 * that the FAB does not cover a tappable element at the end of a scroll.
 */
class VaultFabLaneTest {

    private fun source(relative: String): String {
        val roots = listOf("src/main/java/$relative", "app/src/main/java/$relative")
        val file = roots.map { File(it) }.firstOrNull { it.isFile }
            ?: error("$relative not found from ${File("").absolutePath}")
        return file.readText()
    }

    @Test
    fun noSideFabLaneAnywhere() {
        val home = source("eg/rafeeq/app/ui/home/HomeScreen.kt")
        assertFalse(
            "VAULT_FAB_LANE_DP is back in HomeScreen.kt — Ahmed rejected the side lane",
            home.contains("VAULT_FAB_LANE"),
        )
        assertFalse(
            "The sections heading band carries a 54dp side lane again",
            home.contains("right = 54.dp"),
        )
        assertTrue(
            "VaultHomeCard must keep full width with 16dp both sides",
            home.contains(".padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm)"),
        )

        val trains = source("eg/rafeeq/trains/TrainsScreens.kt")
        assertFalse(
            "TrainsScreens carries a physical-right FAB lane again",
            trains.contains("PaddingValues.Absolute(right = 64.dp)"),
        )

        val kit = source("eg/rafeeq/app/ui/kit/Kit.kt")
        assertFalse(
            "Kit defines a fabLane helper again — bottom clearance is the only clearance",
            kit.contains("fabLane"),
        )
    }
}
