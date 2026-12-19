package eg.rafeeq.app.transit.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.rafeeqCard
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.selectedText

/** Small shared pieces for the transit lane. Colors follow the legacy tokens through the theme palette. */
/** Route arrow follows layout direction: «from ← to» in Arabic, "from → to" in English. */
@Composable internal fun routeArrow(): String =
    if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) "←" else "→"
@Composable internal fun tx(): Color = if (LocalIsDark.current) Color.White else LocalRafeeq.current.nile
@Composable internal fun mutedColor(): Color = if (LocalIsDark.current) Color(0xFF8FA8AC) else Color(0xFF40565B)
@Composable internal fun amberText(): Color = if (LocalIsDark.current) Color(0xFFFDE68A) else Color(0xFF92400E)
@Composable internal fun paperBg(): Color = if (LocalIsDark.current) LocalRafeeq.current.night else LocalRafeeq.current.paper
@Composable internal fun lineColor(): Color = if (LocalIsDark.current) LocalRafeeq.current.nightLine else LocalRafeeq.current.line

// Arabic line height 1.5x everywhere (RafeeqType rule): descenders/diacritics never clip.
@Composable internal fun Bold(text: String, size: Int = 12, color: Color = tx(), modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, fontSize = size.sp, lineHeight = (size * 1.5f).sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
@Composable internal fun Body(text: String, size: Int = 12, color: Color = tx(), modifier: Modifier = Modifier, bold: Boolean = false, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, fontSize = size.sp, color = color, lineHeight = (size * 1.5f).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
@Composable internal fun Muted(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, fontSize = 12.sp, color = mutedColor(), lineHeight = 18.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
@Composable internal fun Amber(text: String, modifier: Modifier = Modifier) = Text(text, modifier, fontSize = 12.sp, color = amberText(), lineHeight = 18.sp)

@Composable internal fun Icon16(id: Int, tint: Color = LocalRafeeq.current.brand, size: Int = 16) = Icon(painterResource(id), null, Modifier.size(size.dp), tint = tint)

/** Rounded inner block (bg-paper, 16dp radius). */
@Composable internal fun Inner(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(paperBg())
        .let { if (onClick != null) it.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick) else it }
    // 12dp sides: at 8dp the text sat against the tile edge («الخط زنق
    // في البلاطة», Ahmed on the transport tiles).
    Column(m.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

@Composable internal fun BrandPill(text: String, modifier: Modifier = Modifier) {
    // Pills breathe (12dp sides) and may wrap to a second line instead of
    // ellipsising a fare/label away inside a tight row.
    Text(text, modifier.clip(RoundedCornerShape(50)).background(LocalRafeeq.current.brand).padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
@Composable internal fun SoftPill(text: String, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    Text(text, modifier.clip(RoundedCornerShape(50)).background(p.brand.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = p.brandText, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
@Composable internal fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false, enabled: Boolean = true) {
    val p = LocalRafeeq.current
    // A real button tile: 14dp sides, 48dp minimum height (touch floor), centred label
    // that wraps instead of squeezing («احسب تكلفة مشوارك» family).
    Box(
        modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
            .background(if (filled) p.brand else p.brand.copy(alpha = 0.10f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
            color = if (filled) Color.White else p.brandText, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable internal fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
        placeholder = { Text(placeholder, fontSize = 12.sp, color = mutedColor()) },
        // One field shape across the transit screens (Muse, 2026-12-19, item 7:
        // «٣ أشكال لحقل الاختيار»): radius 12 and a 48dp floor, the same as
        // SelectField. The search box was a 14dp M3 field sitting next to a
        // 12dp picker, so the two read as different controls.
        shape = RoundedCornerShape(12.dp), modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LocalRafeeq.current.brand, unfocusedBorderColor = lineColor()))
}

/** Dropdown replacing the legacy <select>. `prefix` is the legacy option prefix ("من: "), `allLabel` shows for the first "الكل" entry. */
@Composable internal fun SelectField(options: List<String>, selected: String, onSelect: (String) -> Unit, label: (String) -> String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(paperBg()).clickable(role = Role.Button) { open = true }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label(selected), fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = tx(), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(6.dp))
            Icon16(R.drawable.lucide_chevron_down, mutedColor(), 14)
        }
        // The station picker opened as a two-row strip (Muse, 2026-12-19): the popup was only as
        // tall as the room under the anchor, so a list of every station read as two options. A
        // floor of five rows (240dp) makes it a list; the ceiling keeps it on one screen and the
        // popup still flips above the field when the field sits low.
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.widthIn(min = 220.dp, max = 320.dp).heightIn(min = 240.dp, max = 400.dp)) {
            options.forEach { o -> DropdownMenuItem(text = { Text(label(o), fontSize = 12.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }, onClick = { onSelect(o); open = false }) }
        }
    }
}

@Composable internal fun Dot(color: Color, size: Int = 10) { Box(Modifier.size(size.dp).clip(CircleShape).background(color)) }
// App palette only (Nile/teal/clay/gold-dark): the old line-1 blue was a
// default-looking blue that belongs to no Rafeeq surface.
internal fun lineColorOf(line: String?): Color = when (line) { "line1" -> Color(0xFF0F766E); "line2" -> Color(0xFF9A3412); "line3" -> Color(0xFF123F46); "line4" -> Color(0xFF92400E); else -> Color(0xFF8FA8AC) }
/**
 * An opaque card, not a transparent frame. A panel whose legibility depends on whatever happens to be behind it
 * is a defect waiting for the first person who mounts it somewhere else: rendered alone it put its text straight
 * onto the window backdrop. It paints the app card colour so it reads correctly wherever it sits.
 */
@Composable internal fun Border(content: @Composable () -> Unit) = Surface(
    color = if (LocalIsDark.current) LocalRafeeq.current.night2 else Color.White,
    border = BorderStroke(1.dp, lineColor()),
    shape = RoundedCornerShape(16.dp)
) { content() }

/** Single-line pill chip (kit RfChip wraps inside tight rows). */
@Composable internal fun TChip(text: String, selected: Boolean, modifier: Modifier = Modifier, maxLines: Int = 1, onClick: () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    // The tile Ahmed called squeezed («الخط زنق في البلاطة» on «احسب
    // تكلفة مشوارك»): 8dp sides put the label against the pill edge and
    // the whole chip was 34dp tall. Now 16dp sides, 48dp minimum height,
    // label centred; grid callers pass maxLines = 2 so a long section
    // name wraps inside its tile instead of ellipsising.
    // Selected is a state, not a primary action (Roles.kt): wash + border,
    // never a solid brand fill competing with the screen's real button.
    // Selected must out-read unselected (screenshot review 2026-12-17):
    // both fills were night2 and unselected white text beat selected mint,
    // so the eye landed on the unchosen chips first. Selected now fills
    // Nile Night (p.nile, #123F46 classic) with white text; unselected
    // text steps down to a calmer #D7E3E0 on dark.
    val fill by animateColorAsState(if (selected) (if (dark) p.nile else p.selectedFill) else rafeeqCard(), tween(150), label = "tchip-fill")
    // COMPACT (Mewiz, 2026-12-15: the transit chips are big and eat the
    // screen). The height is 48dp and the sides 16dp: a guard test
    // (MushafReaderColorsTest.transportTilesKeepBreathingPadding) holds those
    // two values because Ahmed had called the label squeezed at 8dp sides and
    // a 34dp pill. The screen is given back through the inner vertical
    // padding (4dp, was 7dp) and the row spacing instead.
    // 14dp corners, not a full pill: the cards/fields around the chips sit
    // at 12-16dp, and a lone pill row read as a different design language.
    // 48dp minimum height is the touch floor Ahmed settled on.
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 48.dp).semantics { this.selected = selected }, shape = RoundedCornerShape(14.dp), color = fill,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) (if (dark) p.mint else p.selectedBorder) else if (dark) p.nightLine else p.line)) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, (if (modifier == Modifier) Modifier else Modifier.fillMaxWidth()).padding(horizontal = if (maxLines > 1) 6.dp else 16.dp, vertical = 4.dp), fontSize = if (maxLines > 1) 11.sp else 12.sp, lineHeight = if (maxLines > 1) 15.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = maxLines, softWrap = maxLines > 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = if (selected) (if (dark) Color.White else p.selectedText) else if (dark) Color(0xFFD7E3E0) else p.ink)
        }
    }
}
