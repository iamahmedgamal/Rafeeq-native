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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.rafeeqCard
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.selectedText
import androidx.compose.foundation.border
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** Small shared pieces for the transit lane. Colors follow the legacy tokens through the theme palette. */
/** Route arrow follows layout direction: «from ← to» in Arabic, "from → to" in English. */
@Composable internal fun routeArrow(): String =
    if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) "←" else "→"
@Composable internal fun tx(): Color = if (LocalIsDark.current) Color.White else LocalRafeeq.current.nile
@Composable internal fun mutedColor(): Color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.muted
// The dark branch is warningInk; the light one is amber-800, darker than the token's amber-900, so it stays a
// literal and is recorded as an exception rather than lightened in a "tidy up" pass.
@Composable internal fun amberText(): Color = if (LocalIsDark.current) eg.rafeeq.app.ui.theme.LocalRafeeq.current.warningInk else Color(0xFF92400E)
@Composable internal fun paperBg(): Color = if (LocalIsDark.current) LocalRafeeq.current.night else LocalRafeeq.current.paper
@Composable internal fun lineColor(): Color = if (LocalIsDark.current) LocalRafeeq.current.nightLine else LocalRafeeq.current.line

// Arabic line height 1.5x everywhere (RafeeqType rule): descenders/diacritics never clip.
@Composable internal fun Bold(text: String, size: Int = 12, color: Color = tx(), modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, fontSize = size.sp, lineHeight = (size * 1.5f).sp, fontWeight = FontWeight.Bold, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
@Composable internal fun Body(text: String, size: Int = 12, color: Color = tx(), modifier: Modifier = Modifier, bold: Boolean = false, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, fontSize = size.sp, color = color, lineHeight = (size * 1.5f).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
@Composable internal fun Muted(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, fontSize = RafeeqType.caption, color = mutedColor(), lineHeight = RafeeqType.lineHeight(RafeeqType.caption), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
@Composable internal fun Amber(text: String, modifier: Modifier = Modifier) = Text(text, modifier, fontSize = RafeeqType.caption, color = amberText(), lineHeight = RafeeqType.lineHeight(RafeeqType.caption))

/** One number format for the transit screens: thousands separated, Western digits (Ahmed's digits rule). */
internal fun money(v: Any?): String = java.text.DecimalFormat("#,##0.###", java.text.DecimalFormatSymbols(java.util.Locale.ENGLISH)).format(eg.rafeeq.app.transit.T.number(v))

@Composable internal fun Icon16(id: Int, tint: Color = LocalRafeeq.current.brand, size: Int = 16) = Icon(painterResource(id), null, Modifier.size(size.dp), tint = tint)

/** Rounded inner block (bg-paper, 16dp radius). */
@Composable internal fun Inner(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.row)).background(paperBg())
        .let { if (onClick != null) it.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick) else it }
    // 12dp sides: at 8dp the text sat against the tile edge («الخط زنق
    // في البلاطة», Ahmed on the transport tiles).
    Column(m.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

@Composable internal fun BrandPill(text: String, modifier: Modifier = Modifier) {
    // Pills breathe (12dp sides) and may wrap to a second line instead of
    // ellipsising a fare/label away inside a tight row.
    Text(text, modifier.clip(RoundedCornerShape(50)).background(LocalRafeeq.current.brand).padding(horizontal = 12.dp, vertical = 6.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
@Composable internal fun SoftPill(text: String, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    Text(text, modifier.clip(RoundedCornerShape(50)).background(p.brand.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brandText, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
/** A small RfAction (Muse, 22 Dec): the transit lane draws no button of its own. */
@Composable internal fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false, enabled: Boolean = true) =
    eg.rafeeq.app.ui.kit.RfAction(
        text, onClick, modifier,
        family = if (filled) eg.rafeeq.app.ui.kit.RfActionFamily.Primary else eg.rafeeq.app.ui.kit.RfActionFamily.Quiet,
        small = true, enabled = enabled,
    )

@Composable internal fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, onChange, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)),
        placeholder = { Text(placeholder, fontSize = RafeeqType.caption, color = mutedColor()) },
        // One field shape across the transit screens (Muse, 2026-12-19, item 7:
        // «٣ أشكال لحقل الاختيار»): radius 12 and a 48dp floor, the same as
        // SelectField. The search box was a 14dp M3 field sitting next to a
        // 12dp picker, so the two read as different controls.
        shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LocalRafeeq.current.brand, unfocusedBorderColor = lineColor()))
}

/**
 * The one from/to field of the transit lane (Muse, 2026-12-19: «ثلاث لغات بصرية لحقل الاختيار … مكوّن حقل واحد»).
 *
 * One row, 48dp, radius 12: the label, the chosen value, then the chevron — the anatomy main already settled on
 * for the trains picker, applied to every mode so metro, trains, SuperJet and LRT/BRT draw the same control.
 * Decision (Main, 2026-12-19): a labelled tile stacked the label above the value and cost ~28dp to repeat what
 * the row already says, and two shapes on one screen read as a mistake rather than a choice.
 */
@Composable internal fun TransitPlaceField(label: String, value: String, placeholder: String, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    val chosen = value.isNotEmpty()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control))
            .background(if (chosen) p.selectedFill else paperBg())
            .border(1.dp, if (chosen) p.selectedBorder else lineColor(), RoundedCornerShape(RafeeqRadius.control))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = if (chosen) p.selectedText else mutedColor(), maxLines = 1)
        Text(value.ifEmpty { placeholder }, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold,
            color = if (chosen) p.selectedText else tx(), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        Text("▾", color = if (chosen) p.selectedText else mutedColor(), fontWeight = FontWeight.Bold, fontSize = RafeeqType.caption)
    }
}

/**
 * The one swap button (Muse, 2026-12-19: «ثلاثة أشكال لزر التبديل وغيابه في LRT»): a 48dp round button between
 * the two fields, the same size and the same drawn glyph wherever a from/to pair exists. No text-as-icon, no new
 * drawable — the glyph is six lines on a canvas, as it already was in three places.
 */
@Composable internal fun TransitSwapButton(description: String, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(999.dp)).background(p.selectedFill)
            .border(1.dp, p.selectedBorder, RoundedCornerShape(999.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { TransitSwapGlyph(color = p.selectedText) }
}

/** Two vertical arrows: up on the right, down on the left. */
@Composable private fun TransitSwapGlyph(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        val head = 4.dp.toPx()
        drawLine(color, Offset(w * 0.68f, h * 0.82f), Offset(w * 0.68f, h * 0.18f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f - head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f + head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.18f), Offset(w * 0.32f, h * 0.82f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f - head, h * 0.86f - head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f + head, h * 0.86f - head), stroke, StrokeCap.Round)
    }
}

/**
 * A from/to field whose options open in a dropdown under it, drawn with [TransitPlaceField] so the trains and the
 * rail calculator stop speaking a third language (Muse, 2026-12-19: «قطارات نصوص عائمة»). Behaviour is the old
 * SelectField's: the same inline menu, the same option list, the same «الكل» sentinel — only the closed field
 * changed.
 */
@Composable internal fun TransitSelectField(
    title: String,
    placeholder: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    label: (String) -> String = { it },
) {
    // Muse, 20 Dec (items 13 and 40): the transit screens had three visual languages for one field - an empty
    // box with a faint chevron here, floating text there, a filled field on SuperJet - and three shapes of swap
    // button. This is now the same row SelectField draws, with the field's own title above it, so every transit
    // field reads the same and looks tappable: a border, a bold value (or the placeholder in muted ink), a
    // chevron, and a 48dp target.
    val p = LocalRafeeq.current
    Column(Modifier.fillMaxWidth()) {
        if (title.isNotEmpty()) {
            Text(
                title,
                fontSize = RafeeqType.caption,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                color = p.mutedText,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        SelectField(options = options, selected = selected, onSelect = onSelect, label = { o -> if (o.isEmpty()) placeholder else label(o) }, modifier = Modifier.fillMaxWidth())
    }
}

/** Dropdown replacing the legacy <select>. `prefix` is the legacy option prefix ("من: "), `allLabel` shows for the first "الكل" entry. */
@Composable internal fun SelectField(options: List<String>, selected: String, onSelect: (String) -> Unit, label: (String) -> String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(paperBg()).clickable(role = Role.Button) { open = true }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label(selected), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = tx(), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Icon16(R.drawable.lucide_chevron_down, mutedColor(), 14)
        }
        // The station picker opened as a two-row strip (Muse, 2026-12-19): the popup was only as
        // tall as the room under the anchor, so a list of every station read as two options. A
        // floor of five rows (240dp) makes it a list; the ceiling keeps it on one screen and the
        // popup still flips above the field when the field sits low.
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.widthIn(min = 220.dp, max = 320.dp).heightIn(min = 240.dp, max = 400.dp)) {
            options.forEach { o -> DropdownMenuItem(text = { Text(label(o), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), maxLines = 2, overflow = TextOverflow.Ellipsis) }, onClick = { onSelect(o); open = false }) }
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
    shape = RoundedCornerShape(RafeeqRadius.row)
) { content() }

/** Single-line pill chip (kit RfChip wraps inside tight rows). */
/** A chip is a selected state of RfAction, not a component of its own (Muse, 22 Dec). */
@Composable internal fun TChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    eg.rafeeq.app.ui.kit.RfAction(text, onClick, modifier, family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true, chip = true, selected = selected)

@Composable internal fun TChipWithIcon(text: String, selected: Boolean, modifier: Modifier = Modifier, maxLines: Int = 1, iconRes: Int?, onClick: () -> Unit) {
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
    val fill by animateColorAsState(if (selected) (if (dark) p.nile else p.selectedFill) else rafeeqCard(), eg.rafeeq.app.ui.kit.RafeeqMotion.spec<androidx.compose.ui.graphics.Color>(eg.rafeeq.app.ui.kit.RafeeqMotion.FAST), label = "tchip-fill")
    // COMPACT (Mewiz, 2026-12-15: the transit chips are big and eat the
    // screen). The height is 48dp and the sides 16dp: a guard test
    // (MushafReaderColorsTest.transportTilesKeepBreathingPadding) holds those
    // two values because Ahmed had called the label squeezed at 8dp sides and
    // a 34dp pill. The screen is given back through the inner vertical
    // padding (4dp, was 7dp) and the row spacing instead.
    // 14dp corners, not a full pill: the cards/fields around the chips sit
    // at 12-16dp, and a lone pill row read as a different design language.
    // 48dp minimum height is the touch floor Ahmed settled on.
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 48.dp).semantics { this.selected = selected }, shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card), color = fill,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) (if (dark) p.mint else p.selectedBorder) else if (dark) p.nightLine else p.line)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = if (iconRes != null) Modifier.fillMaxHeight() else Modifier) {
            val tint = if (selected) (if (dark) Color.White else p.selectedText) else if (dark) Color(0xFFD7E3E0) else p.ink
            if (iconRes != null) Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(24.dp), tint = tint)
            Text(text, (if (modifier == Modifier) Modifier else Modifier.fillMaxWidth()).padding(horizontal = if (maxLines > 1) 8.dp else 16.dp, vertical = 4.dp), fontSize = if (maxLines > 1) 11.sp else 12.sp, lineHeight = if (maxLines > 1) 15.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = maxLines, softWrap = maxLines > 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = if (selected) (if (dark) Color.White else p.selectedText) else if (dark) Color(0xFFD7E3E0) else p.ink)
        }
    }
}
