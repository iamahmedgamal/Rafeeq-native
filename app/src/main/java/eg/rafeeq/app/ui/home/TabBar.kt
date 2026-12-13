package eg.rafeeq.app.ui.home

import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.mutedText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.compose.ui.res.painterResource
import eg.rafeeq.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Tab(val id: String, val label: String, @DrawableRes val icon: Int)

/**
 * Legacy tabs, App.jsx line 1302: home, services, transit, worship, family, profile. Labels from i18nData.js
 * (ar). Icons are the legacy Lucide 0.383.0 set (ISC).
 *
 * «بيتك» left the bar on 12 Dec 2026: the questions that were its only section were removed from the app, and
 * the household that remains is a page inside «حسابي», not a place of its own.
 */
fun legacyTabs(disabledIds: Set<String> = emptySet()) = buildList {
    add(Tab("home", "الرئيسية", R.drawable.lucide_home))
    add(Tab("services", "ورقك", R.drawable.lucide_landmark))
    add(Tab("transit", "مواصلات", R.drawable.lucide_train))
    add(Tab("worship", "صلاتك", R.drawable.lucide_book_open))
    add(Tab("profile", "حسابي", R.drawable.lucide_user))
}.filter { it.id !in disabledIds }

/** Same structure as the legacy nav: equal-width tabs, 3dp top indicator on the active one, border-top hairline. */
@Composable
fun RafeeqTabBar(tabs: List<Tab>, selected: String, onSelect: (String) -> Unit = {}) {
    // A tab is a place you are, not a thing you press: the active item takes the selected colour, not the action
    // colour, so the loudest colour on every screen is still the screen's own primary action.
    val pal = eg.rafeeq.app.ui.theme.LocalRafeeq.current
    val primary = if (eg.rafeeq.app.ui.theme.LocalIsDark.current) pal.mint else pal.selectedText
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(Modifier.fillMaxWidth().navigationBarsPadding()) {
                tabs.forEach { t ->
                    val active = t.id == selected
                    // 60% ink measured 4.01:1 on the paper card; the muted role is the same grey at full strength (7.0:1).
                    val tint = if (active) primary else pal.mutedText
                    Column(Modifier.weight(1f).clickable { onSelect(t.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(28.dp).height(3.dp).background(if (active) primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)))
                        Spacer(Modifier.height(8.dp))
                        val paths = when (t.icon) {
                            R.drawable.lucide_home -> LucidePaths.home
                            R.drawable.lucide_landmark -> LucidePaths.landmark
                            R.drawable.lucide_train -> LucidePaths.train
                            R.drawable.lucide_book_open -> LucidePaths.book_open
                            R.drawable.lucide_baby -> LucidePaths.baby
                            else -> LucidePaths.user
                        }
                        Icon(
                            LucideStroke.icon(paths, LucideStroke.strokeFor(active), tint),
                            null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(t.label, color = tint, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
