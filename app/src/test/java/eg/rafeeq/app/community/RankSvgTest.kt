package eg.rafeeq.app.community

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class RankSvgTest {
    private fun svg(id: String) = File("src/main/res/raw/community_rank_$id.svg").readText()
    @Test fun shapeCountsMatchElementsInSvg() {
        val expected = mapOf("new" to 4, "active" to 4, "guide" to 8, "expert" to 14, "ambassador" to 21)
        for ((id, n) in expected) assertEquals(id, n, RankSvg.parse(svg(id)).size)
    }
    @Test fun gradientShieldPresentOnce() { for ((id, _, _) in RankVisuals.ALL) assertEquals(1, RankSvg.parse(svg(id)).count { it.fill == "url(#m)" }) }
    @Test fun unknownRankFallsBackToNew() { assertEquals("new", RankVisuals.key("pro")); assertEquals("عضو جديد", RankVisuals.label(null)); assertEquals(listOf(0, 25, 75, 200, 500), RankVisuals.ALL.map { it.third }) }
}
