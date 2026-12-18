package eg.rafeeq.app.community.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.community.RankVisuals
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * The five insignia as vector drawables in the app's own idiom - there is no bitmap anywhere in the app and
 * these do not become the first. The files are drawn by the design lead; until they land this file is the
 * reference that is waiting for them.
 */
// Typed on purpose: while the five files are missing, every value is unresolved and mapOf cannot infer its own type,
// which is what turned one missing-file error into "Not enough information to infer type variable V" as well.
private val ART: Map<String, Int> = mapOf(
    "new" to R.drawable.community_rank_new,
    "active" to R.drawable.community_rank_active,
    "guide" to R.drawable.community_rank_guide,
    "expert" to R.drawable.community_rank_expert,
    "ambassador" to R.drawable.community_rank_ambassador,
)

/**
 * Port of RankInsignia.jsx. rankId must come from the user's verified tier, never from Pro status.
 *
 * The five files are one-ink silhouettes and the colour is applied here, like every other icon in the app, so a tier
 * cannot carry a fixed hue that fights the palette the person chose. [ink] overrides the default brand/mint pair.
 *
 * The sheen is gone with the shield. It was a sweep clipped to a 116-unit shield outline, and the new art is drawn to a
 * 24 grid as a chevron ladder, a star, and a figure with a forward chevron: the clip no longer matches anything being drawn, so the sweep would
 * have appeared as a patch of light in the wrong shape over the mark. At 18dp and 20dp it read as noise anyway. A
 * sheen that follows the art would need each file's own path shipped alongside it, which is not worth it at this size.
 */
@Composable fun RankInsignia(rankId: String = "new", size: Dp = 24.dp, ink: Color? = null) {
    val key = RankVisuals.key(rankId)
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val tint = ink ?: if (dark) p.mint else p.brand
    Box(Modifier.size(size).semantics { contentDescription = RankVisuals.label(key) }) {
        Image(
            painter = painterResource(ART.getValue(key)),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.fillMaxSize()
        )
    }
}
