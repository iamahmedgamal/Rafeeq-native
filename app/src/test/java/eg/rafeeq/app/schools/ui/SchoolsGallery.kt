package eg.rafeeq.app.schools.ui

import androidx.compose.runtime.Composable
import eg.rafeeq.app.nav.Nav

/**
 * Renders one state of the screen at a time, for the render pass the spec's gate 3 asks for
 * (light and dark, 411dp and 320dp). Nothing here ships in a lane: it exists so every one of the
 * nineteen states can be put on screen without driving the real source.
 */
@Composable
fun SchoolsStateGallery(state: SchoolsUi, nav: Nav, section: Section = Section.DIR) {
    SchoolsScaffold(
        ui = state,
        nav = nav,
        section = section,
        onSection = {},
        onRefresh = {},
        onAppend = {},
        onFilters = {},
        onNextPage = {},
        onOpenCard = {},
        onCloseCard = {},
        onNearest = {},
        onToggleDoc = { _, _, _ -> },
        onRetryCard = {},
        onRetryCache = {},
        onFlow = {}
    )
}
