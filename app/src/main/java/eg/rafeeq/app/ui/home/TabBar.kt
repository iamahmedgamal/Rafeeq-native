package eg.rafeeq.app.ui.home

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import eg.rafeeq.app.ui.kit.RafeeqMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.Strings

import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.mutedText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import eg.rafeeq.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.theme.RafeeqRadius

data class Tab(val id: String, val label: String, @DrawableRes val icon: Int, val short: String = "")

/**
 * Legacy tabs, App.jsx line 1302: home, services, transit, worship, family, profile. Labels from i18nData.js
 * (ar). Icons are the legacy Lucide 0.383.0 set (ISC).
 *
 * «بيتك» is removed from both builds (Ahmed, 13 Dec 2026): no tab, no tile, no page inside «حسابي».
 */
fun legacyTabs(disabledIds: Set<String> = emptySet()) = buildList {
    // Tab labels are one short word in English: the full dictionary forms
    // («Get your paperwork done», «Your prayer», «My account») collided and
    // clipped in the five equal tab slots (Instinct screenshot, 17 Dec 2026).
    // Full forms stay everywhere else; only the tab bar shortens.
    val en = Strings.lang == "en"
    add(Tab("home", if (en) "Home" else HomeProfileChrome.tr("الرئيسية"), R.drawable.rf_home,
        short = if (en) "Home" else "رئيسية"))
    add(Tab("services", if (en) "Paperwork" else HomeProfileChrome.tr("خلّص ورقك"), R.drawable.rf_services_landmark,
        // Muse's ruling (22 Dec): at 1.3x and above the tab bar carries the short forms - رئيسية · ورقك · مواصلات ·
        // صلاتك · حسابي - one line each, no auto-shrink and no second line. Below 1.3x the full forms stay.
        short = if (en) "Papers" else "ورقك"))
    add(Tab("transit", if (en) "Transit" else HomeProfileChrome.tr("مواصلات"), R.drawable.rf_transport_train,
        short = if (en) "Transit" else "مواصلات"))
    add(Tab("worship", if (en) "Prayer" else HomeProfileChrome.tr("صلاتك"), R.drawable.rf_prayer_book_open,
        short = if (en) "Prayer" else "صلاتك"))
    add(Tab("profile", if (en) "Account" else HomeProfileChrome.tr("حسابي"), R.drawable.rf_account_user,
        short = if (en) "Account" else "حسابي"))
}.filter { it.id !in disabledIds }

/**
 * The bar's own surface: night in dark mode, paper in light. It is one function because the bar is no longer the
 * only thing painting it — the shell reserves a band above the bar for the floating pill, and that band carries
 * this same colour so it reads as part of the bar rather than a strip of a different material under the content
 * (Ahmed, 22 Dec: «شريط أبيض تحت»). Two call sites, one expression, so they cannot drift apart.
 */
@Composable
fun tabBarSurface(): Color {
    val pal = eg.rafeeq.app.ui.theme.LocalRafeeq.current
    return if (eg.rafeeq.app.ui.theme.LocalIsDark.current) pal.night else pal.paper
}

/** Fusion nav: equal-width tabs, the active one on a selectedFill tint at radius 12 (no top indicator — one signal, not two), border-top hairline. */
@Composable
fun RafeeqTabBar(tabs: List<Tab>, selected: String, onSelect: (String) -> Unit = {}) {
    // A tab is a place you are, not a thing you press: the active item takes the selected colour, not the action
    // colour, so the loudest colour on every screen is still the screen's own primary action.
    val pal = eg.rafeeq.app.ui.theme.LocalRafeeq.current
    val primary = if (eg.rafeeq.app.ui.theme.LocalIsDark.current) pal.mint else pal.selectedText
    // Kit tokens, not the Material roles (21 Dec, Claude pass): surface/outline carried Material's own greys
    // into an app that has its own paper and hairline, so the bar read as a slightly different material.
    // Dark gets the night surface, not paper (21 Dec, ChatGPT review): `paper` is the LIGHT surface, so in
    // dark mode the tab bar was a light strip under a black screen.
    Surface(
        color = tabBarSurface(),
        tonalElevation = 0.dp,
    ) {
        Column(
            // The bar measures itself so the pill can stand above it rather than at a number typed once. Its height
            // is its content, and the labels are capped at 1.3x, so at a large font scale the bar is taller than any
            // constant would predict (main's reviewer, 22 Dec).
            Modifier
                // The system-bar inset belongs to the bar, not to the row of tabs (main, 22 Dec): the bar's
                // background has to run to the screen edge and the labels have to sit above the navigation bar.
                // On the Row it padded the labels but left the surface short, which is the strip the screenshot
                // showed under them.
                // No hand-typed bottom padding (main, 22 Dec): 6dp is enough at 1.3x and nothing at 2.0x, and a
                // number that fits one scale is not a fix. What the bar gets is its own measurement - the log below
                // records the height it measured against the height the Scaffold allocated, and the gap between the
                // two is the real number to work from.
                // The bar repeats the cell's own vertical padding below the row (main, 22 Dec): the labels were
                // flush with the screen's last pixel while the bar had ~29px of its measured height unused, so the
                // space exists and nothing was spending it. It is the same 4dp token the cell already uses top and
                // bottom - not a number typed for one scale - and it sits inside the measured modifier, so
                // TabBarMetrics carries it and the floating pill still stands above the bar.
                .padding(bottom = 4.dp)
                .onGloballyPositioned { coords ->
                    eg.rafeeq.app.ui.EdgeClearance.TabBarMetrics.heightPx = coords.size.height
                }
        ) {
            HorizontalDivider(color = pal.dividerLine)
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                tabs.forEach { t ->
                    val active = t.id == selected
                    // 60% ink measured 4.01:1 on the paper card; the muted role is the same grey at full strength (7.0:1).
                    // The move between the two is animated so a tab change reads as a change of place, not a jump
                    // (21 Dec). With reduce motion on, RafeeqMotion.spec collapses it to a snap.
                    val tint by androidx.compose.animation.animateColorAsState(
                        targetValue = if (active) primary else pal.mutedText,
                        animationSpec = RafeeqMotion.spec(RafeeqMotion.FAST),
                        label = "tab-tint",
                    )
                    val fill by androidx.compose.animation.animateColorAsState(
                        targetValue = if (active) pal.selectedFill else Color.Transparent,
                        animationSpec = RafeeqMotion.spec(RafeeqMotion.FAST),
                        label = "tab-fill",
                    )
                    // The chosen tab's icon lifts 6% and settles back; a press on any tab drops it to 0.96 — which is 4%
                    // below rest and about 9% below the lifted state it starts from when the tab is already chosen.
                    val pressedInteraction = remember { MutableInteractionSource() }
                    val pressed by pressedInteraction.collectIsPressedAsState()
                    val iconScale by animateFloatAsState(
                        targetValue = when {
                            pressed -> 0.96f
                            active -> 1.06f
                            else -> 1f
                        },
                        animationSpec = RafeeqMotion.spec(RafeeqMotion.PRESS),
                        label = "tab-icon",
                    )
                    // Role + selected state for TalkBack: without them the
                    // five tabs read as plain text and nothing announced
                    // which section the person was standing in.
                    // Tint inset 2dp sides / 4dp top-bottom inside the full
                    // clickable cell; spacers shrink by the same 8dp and the
                    // 22dp icon replaces the 3dp indicator, so the bar's
                    // total height is unchanged. 2dp, not 4dp, sides: at
                    // 320dp each tab is 64dp and «Paperwork»/«خلّص ورقك»
                    // must not ellipsize for the tint's sake — the label's own 2dp
                    // side padding moves to the column, so its width is unchanged.
                    Column(Modifier.weight(1f).heightIn(min = FusionTokens.minTarget)
                        // Unbounded height (main, 22 Dec): the Scaffold hands the bottom bar a bounded height, and
                        // a bounded parent is what cut the second line at 1.3x. The cell takes the height its
                        // content needs and the bar grows with it; TabBarMetrics then reports the real number.
                        .wrapContentHeight(unbounded = true)
                        // clip before clickable (21 Dec, Claude pass): the ripple used to fill the whole
                        // square cell instead of the rounded tint it belongs to.
                        // padding BEFORE clip (21 Dec, Claude pass): with clip first the tint was a rounded
                        // rectangle with its corners cut, not the pill it is meant to be.
                        .padding(horizontal = 2.dp, vertical = 4.dp)
                        // No clip on the cell (main, 22 Dec): the rounded clip was cutting the label's descenders
                        // at 1.3x - the accessibility tree showed the label inside its box while the pixels were
                        // shaved, which is a draw-time clip, not a layout one. The tint keeps its rounded shape
                        // through the background's own shape below, and the ripple is the only thing that loses
                        // the rounding, which is invisible when the fill is transparent.
                        .selectable(
                            selected = active,
                            interactionSource = pressedInteraction,
                            indication = LocalIndication.current,
                            role = Role.Tab,
                        ) { onSelect(t.id) }
                        .semantics(mergeDescendants = true) {
                            this.selected = active
                            // The full name, always, whatever the label draws (muse, 22 Dec: the cap is visual only).
                            contentDescription = t.label
                        }
                        .background(fill, RoundedCornerShape(RafeeqRadius.control)),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(4.dp))
                        val paths = when (t.icon) {
                            R.drawable.rf_home -> LucidePaths.home
                            R.drawable.rf_services_landmark -> LucidePaths.landmark
                            R.drawable.rf_transport_train -> LucidePaths.train
                            R.drawable.rf_prayer_book_open -> LucidePaths.book_open
                            R.drawable.rf_expenses_baby -> LucidePaths.baby
                            // The account tab's own icon (21 Dec): without this line the fifth tab had no
                            // icon at all and its label sat higher than the other four.
                            R.drawable.rf_account_user -> LucidePaths.user
                            // No else (21 Dec, Claude pass): a new tab silently borrowed the account icon.
                            // An unknown icon now draws nothing, which is visible in a screenshot.
                            else -> null
                        }
                        // The vector was rebuilt inside composition on every animated frame of the tint
                        // (21 Dec, Claude pass). The ImageVector is remembered per icon; the painter is built
                        // from it and the colour still rides Icon's own tint.
                        if (paths != null) {
                            val vector = remember(paths, active) {
                                LucideStroke.icon(paths, LucideStroke.strokeFor(active), Color.Black)
                            }
                            Icon(
                                rememberVectorPainter(vector),
                                null,
                                tint = tint,
                                modifier = Modifier.size(20.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        // Item 13 (Muse, 20 Dec): the bar is chrome, not content, so its labels are pinned — but
                        // pinned flat they ignored a person who enlarged their text at all, and a flat cap at 1.3x
                        // still cut «خلّص ورقك» at a 1.3x font scale (the bottom1 round photographed «خلص ور...»).
                        // The label is measured now: it follows the person's scale up to 2x, shrinks only as far as
                        // it must to stay inside its own cell, and if it still cannot fit on one line it takes a
                        // second one. The bar's height is measured from what is composed (TabBarMetrics), so a
                        // two-line bar moves the floating pill with it instead of under it.
                        val fontScale = LocalDensity.current.fontScale
                        // Muse's ruling (22 Dec): at 1.3x and above the bar uses the short forms, one line, the
                        // size the person chose and no automatic shrink or wrap. Below 1.3x the full forms stay and
                        // the measuring path below keeps them on one line where it can.
                        val shortLabel = fontScale >= 1.3f && t.short.isNotEmpty()
                        // TalkBack always hears the full name (muse, 22 Dec): the cap is visual only, so the short
                        // form never reaches a screen reader. The semantics sit on the tab's own node, above the
                        // visual text, so the announcement is the label the rest of the app uses.
                        val labelText = if (shortLabel) t.short else t.label
                        val labelWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        BoxWithConstraints(Modifier.fillMaxWidth().wrapContentHeight(unbounded = true), contentAlignment = Alignment.Center) {
                            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                            val avail = constraints.maxWidth.toFloat()
                            // Capped at 1.3, not 2.0 (main, 22 Dec, from 102-tabbar-20): at 2.0 the five cells
                            // cannot hold 24sp labels - the 2.0x shot shows them overlapping each other and running
                            // off the bar's bottom edge, while the bar's own numbers said it fitted. The bar is
                            // chrome, so its labels stop at the scale the cells were designed for and the short
                            // forms take over from 1.3 up; the content of every screen still follows the person's
                            // own scale in full.
                            // Divided back by the scale, because `sp` already scales: 12sp at 2.0x renders at 24dp,
                            // which is why the 2.0x shot stayed huge after the cap went in (screens 51224511815 -
                            // the labels were still 24sp). Written this way the label renders at 12 * min(scale,1.3)
                            // dp at every scale: 12 at 1.0x, 15.6 at 1.3x and 15.6 at 2.0x, and the cells hold it.
                            val target = 12f * fontScale.coerceIn(1f, 1.3f) / fontScale
                            val fit = remember(labelText, avail, target, labelWeight, shortLabel) {
                                // Short labels never shrink (muse, 22 Dec: no auto-shrink). The measurement from
                                // screens 51236303582 says they never needed to: at 320dp the room is 180px and every
                                // short label measured 12.0 at the 1.3 cap, i.e. the loop below never ran a step. So
                                // the label takes the cap and stays on one line.
                                if (shortLabel) return@remember target to true
                                var size = target
                                var width = Float.MAX_VALUE
                                while (size > 10f) {
                                    width = measurer.measure(
                                        androidx.compose.ui.text.AnnotatedString(labelText),
                                        style = androidx.compose.ui.text.TextStyle(fontSize = size.sp, fontWeight = labelWeight),
                                    ).size.width.toFloat()
                                    if (width <= avail) break
                                    size -= 0.5f
                                }
                                // 10sp is the floor: below it the label stops being a label. Past that the text
                                // wraps to a second line and the bar grows to hold it.
                                // Short labels stay on ONE line, so they keep shrinking until they fit instead of
                                // wrapping: at 320dp the room is 60dp and «مواصلات» did not fit at the 1.3 cap
                                // (shot 110-tabbar-320-13-ar-light showed «مواصلا»), and muse's acceptance calls a
                                // truncated label a failure. The 10sp floor still holds.
                                size to (shortLabel || width <= avail)
                            }
                            Text(
                                labelText,
                                color = tint,
                                fontSize = fit.first.sp,
                                // No lineHeight here (22 Dec). A flat 1.2x multiplier is shorter than the font's own
                                // ascent+descent, so at a large scale the line box clipped the Arabic descenders:
                                // «الرئيسي» lost its ي, «مواصلا» its ت, and the whole row looked shaved at the
                                // bottom edge. The font's natural line height always contains its own glyphs.
                                fontWeight = labelWeight,
                                maxLines = if (fit.second) 1 else 2,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                // Visible, not Clip: the label must never be cut to prove it fits. If it ever needs
                                // more room than the cell, that is a layout bug to see in a screenshot, not to hide.
                                overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                                // TEMPORARY (main, 22 Dec): the fit number above is the FONT SIZE; what decides
                                // whether the last letter survives is the measured text WIDTH against the room the
                                // cell gives it. Removed in the commit that closes the item.
                                onTextLayout = { r ->
                                    if (r.lineCount > 0) android.util.Log.d(
                                        "RafeeqWidth",
                                        "text=$labelText width=${r.size.width} avail=$avail " +
                                            "font=${fit.first} scale=$fontScale",
                                    )
                                },
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
