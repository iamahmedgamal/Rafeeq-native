package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The vault card on Home sits in the Ask FAB's band at the top scroll
 * position, and the FAB is physical right in both languages. In Arabic
 * the card's lock icon is at the physical right; in English the chevron
 * is. The card therefore carries a physical-right lane
 * (PaddingValues.Absolute right = VAULT_FAB_LANE_DP).
 *
 * This lane was added in 87d82ee1 but did not show in the 60-home
 * screenshot on the merged tree 73651db3 — the FAB covered the lock.
 * A merge can drop a padding line silently; this gate makes that a
 * failing test instead. It does not prove the render: the screenshot
 * on the merged hash is still the check for that.
 */
class VaultFabLaneTest {

    @Test
    fun vaultCardKeepsPhysicalRightFabLane() {
        val roots = listOf(
            "src/main/java/eg/rafeeq/app/ui/home/HomeScreen.kt",
            "app/src/main/java/eg/rafeeq/app/ui/home/HomeScreen.kt",
        )
        val file = roots.map { File(it) }.firstOrNull { it.isFile }
            ?: error("HomeScreen.kt not found from ${File("").absolutePath}")
        val source = file.readText()

        val lane = Regex("""const val VAULT_FAB_LANE_DP = (\d+)""")
            .find(source)?.groupValues?.get(1)?.toIntOrNull()
        assertTrue(
            "VAULT_FAB_LANE_DP missing from HomeScreen.kt — the vault FAB lane was dropped",
            lane != null,
        )
        // 64dp lane + 16dp screen padding = lock edge 80dp from the screen
        // edge; FAB touch target ends 60dp from the edge. Below 56 the
        // lock comes within 12dp of the touch target again.
        assertTrue(
            "VAULT_FAB_LANE_DP=$lane is too narrow: the FAB will cover the vault lock again",
            (lane ?: 0) >= 56,
        )
        assertTrue(
            "VaultHomeCard must apply the lane as physical right (PaddingValues.Absolute), never start",
            source.contains("PaddingValues.Absolute(left = RafeeqSpacing.lg, right = VAULT_FAB_LANE_DP.dp"),
        )
    }
}
