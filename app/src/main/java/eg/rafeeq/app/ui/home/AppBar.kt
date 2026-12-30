package eg.rafeeq.app.ui.home

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.kit.HeaderBrandGlyph
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.subtleText

/** App.jsx:1368-1388 home header. Logo 34dp (rounded 28%), name «رفيق» 16sp bold, bell in a 48dp round touch target. No Pro badge: Pro identity lives in «حسابي» only. Item 7 (2026-12-09): the logo is the way home, like the Facebook logo — it returns to the home tab from anywhere it appears. */
@Composable
fun HomeAppBar(unreadInbox: Int = 0, showInbox: Boolean = true, onBell: () -> Unit = {}, unreadSupport: Int = 0, onSupport: () -> Unit = {}, onHome: () -> Unit = {}) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val iconTint = if (dark) Color(0xFFE4ECEA) else p.nile
    Row(Modifier.fillMaxWidth().background(if (dark) p.night else p.paper).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).clickable(onClick = onHome).semantics { contentDescription = HomeProfileChrome.tr("الرئيسية") }.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeaderBrandGlyph()
            Text(HomeProfileChrome.tr("رفيق"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // App.jsx header: the support icon only appears while there are unread support messages.
        if (unreadSupport > 0) Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onSupport).semantics { contentDescription = HomeProfileChrome.tr("الرسائل والدعم") }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.rf_community_message_square), null, tint = iconTint, modifier = Modifier.size(16.dp))
            Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(8.dp).clip(CircleShape).background(p.dangerFill))
        }
        if (showInbox) Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBell).semantics { contentDescription = HomeProfileChrome.tr("الإشعارات والأخبار") }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.rf_bell), null, tint = iconTint, modifier = Modifier.size(20.dp))
            if (unreadInbox > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).defaultMinSize(16.dp, 16.dp).clip(CircleShape).background(p.dangerFill).border(2.dp, if (dark) p.night else p.paper, CircleShape).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                Text(if (unreadInbox > 9) "9+" else unreadInbox.toString(), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/** GlobalSearch.jsx:91-103: rounded-2xl, 1px border, px-3, gap-2, 18dp brand/mint icon, min-h-12, 14sp medium input, 13sp placeholder. */
@Composable
fun SearchField(value: String = "", onChange: (String) -> Unit = {}, onOpen: (() -> Unit)? = null) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    // «الأفق» (30 Dec): a taller, rounder field; in the dark it is a surface with no outline, in the light a
    // white field with a soft lift.
    val shape = RoundedCornerShape(eg.rafeeq.app.ui.kit.Hz.fieldRadius)
    Row(
        Modifier.fillMaxWidth().then(if (dark) Modifier else Modifier.shadow(3.dp, shape, ambientColor = p.nile.copy(alpha = .25f), spotColor = p.nile.copy(alpha = .25f))).clip(shape).background(eg.rafeeq.app.ui.theme.rafeeqCard())
            .then(if (dark) Modifier else Modifier.border(BorderStroke(1.dp, p.line), shape))
            // 16 inside the field, not 12 (Muse, 24 Dec): the field is a card, so its content sits where a card's
            // content sits - 16 page edge + 16 = 32 - instead of on a 28 axis of its own.
            // The home door has one full-size button target, not a nested editable field.
            .then(if (onOpen != null) Modifier
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { onOpen() }
                .semantics(mergeDescendants = true) { contentDescription = HomeProfileChrome.tr("البحث في رفيق") }
                else Modifier)
            .padding(horizontal = RafeeqSpacing.lg).defaultMinSize(minHeight = 54.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(painterResource(R.drawable.rf_search), null, tint = if (dark) p.mint else p.brand, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (onOpen == null) BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(fontSize = RafeeqType.body, fontWeight = FontWeight.Medium, color = if (dark) Color.White else p.ink), modifier = Modifier.fillMaxWidth().semantics { contentDescription = HomeProfileChrome.tr("البحث في رفيق") })
            else if (value.isNotEmpty()) Text(value, fontSize = RafeeqType.body, fontWeight = FontWeight.Medium, color = if (dark) Color.White else p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics {})
            // «مدرسة» was dropped from the placeholder the app inherited (legacy GlobalSearch: «خدمة، مدرسة،
            // منتج، محطة، سورة…») while the home kept a schools section behind this very field, so the field
            // promised less than it searches (Muse, 2026-12-19: «بحث نصفه فارغ» — the pill's far half is empty
            // because it is a door, not a field; the least it can do is say what it opens).
            // One line, always (Ahmed, 24 Dec, D5-09): the placeholder is a sentence, and at 320 it wrapped to a
            // second line, which grew the pill into a two-row block above the fold. The field itself is singleLine,
            // so the placeholder is the only thing that could ever make the pill taller than its 48.
            // Readable in the dark theme too (main, 25 Dec, from the ten-shot review): `p.muted` on the dark card
            // sat under AA, and the placeholder is the only thing naming what the field searches. `subtleText` is
            // the palette's next step up and is defined for both themes.
            if (value.isEmpty()) Text(HomeProfileChrome.tr("خدمة، مدرسة، منتج، محطة، سورة…"), fontSize = RafeeqType.label, fontWeight = FontWeight.Normal, color = if (dark) p.subtleText else p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics {})
        }
        // The far end of the pill was empty because it is a door, not a field (Muse, 2026-12-19: «(ب) شيفرون
        // صغير»). A small chevron there says «this opens something», and nothing else: it is not a clear button
        // and not an input, and it adds no second target — the whole pill is still the one tap.
        if (onOpen != null) Icon(
            painterResource(
                if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl)
                    R.drawable.rf_chevron_left else R.drawable.rf_chevron_right
            ),
            contentDescription = null,
            tint = p.muted,
            // The two glyphs in the pill now mirror each other (main, 25 Dec, from the ten-shot review: the «‹» at
            // the end read as a back button sitting loose in the field). The magnifier sits 20dp from its edge with
            // the row's 8dp to the text; the chevron sat 20dp from its edge plus another 16dp of its own, so it
            // floated away from the sentence and became a control of its own. Same 8dp as the other side: it is
            // the end of the field, not a button in it. The chevron stays.
            modifier = Modifier.size(16.dp),
        )
    }
}
