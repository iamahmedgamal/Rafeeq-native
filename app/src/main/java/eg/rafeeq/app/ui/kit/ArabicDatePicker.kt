package eg.rafeeq.app.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

/**
 * The app's own date picker (Ahmed, 25 Dec, on build 488).
 *
 * Material's `DatePicker` was wrapped in an ar-EG configuration, and it brought two defects the app could not fix
 * from outside it: the day cells were drawn in Arabic-Indic digits (١٢ instead of 12) and the weekday row used
 * Android's abbreviated forms, which are not the names a person reads (the API in this Compose version offers no
 * way to supply weekday labels). This draws the calendar itself: Latin digits, the full Egyptian-Arabic weekday
 * names, and the same يوم/شهر/سنة order the rest of the app uses.
 *
 * It reads and writes the same [DatePickerState] the call sites already build, so every picker keeps its own
 * selection, its year range and its selectable-day rule, and nothing at the call sites changes.
 */
private val DAY_NAMES_AR = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
private val DAY_NAMES_EN = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/** Western digits in both languages: the app's rule outside the Quran. */
private fun n(value: Int): String = value.toString()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArabicDatePicker(state: DatePickerState, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val arabic = Strings.lang == "ar"
    val zone = remember { ZoneOffset.UTC }
    val today = remember { LocalDate.now() }
    val selectedDate = remember(state.selectedDateMillis) {
        state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    }
    // The month on screen: the selected day's month, or the current month before anything is picked.
    var month by remember(state) {
        mutableStateOf(YearMonth.from(selectedDate ?: today))
    }
    val locale = remember(arabic) { if (arabic) Locale("ar", "EG") else Locale.US }
    val dayNames = if (arabic) DAY_NAMES_AR else DAY_NAMES_EN

    fun selectable(date: LocalDate): Boolean {
        val inRange = date.year in state.yearRange.first..state.yearRange.last
        if (!inRange) return false
        val millis = date.atStartOfDay(zone).toInstant().toEpochMilli()
        return state.selectableDates.isSelectableDate(millis)
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
        // Header: the two month steps flank the date, one at each end of its line, so they read as the buttons
        // they are (main, 25 Dec, from the 813b91a5 frame: two small glyphs stranded at the far edge). The date
        // keeps its own column between them, so a long month never pushes a step off the line.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MonthStep(
                // The app's own chevron rule (AppBar.kt, 25 Dec): in RTL "back" points right and "forward"
                // points left; English mirrors it. Both steps come from this one rule.
                forward = false,
                arabic = arabic,
                description = if (arabic) "الشهر اللي فات" else "Previous month",
                onClick = { month = month.minusMonths(1) },
            )
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                // The title follows the month being browsed, not the day that was picked before (main, 25 Dec:
                // stepping to January left the line still saying December). A picked day names itself only while
                // its own month is the one on screen; otherwise the title is that month, and the caption below it
                // would only repeat the title, so it is dropped in that case.
                val picked = selectedDate?.takeIf { YearMonth.from(it) == month }
                Text(
                    text = if (picked != null) {
                        val dayName = if (arabic) DAY_NAMES_AR[picked.dayOfWeek.value % 7]
                        else picked.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                        val monthName = picked.month.getDisplayName(TextStyle.FULL, locale)
                        "$dayName ${n(picked.dayOfMonth)} $monthName ${n(picked.year)}"
                    } else if (selectedDate == null) {
                        if (arabic) "اختار يوم" else "Pick a day"
                    } else {
                        month.month.getDisplayName(TextStyle.FULL, locale) + " " + n(month.year)
                    },
                    fontSize = RafeeqType.title,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                    fontWeight = FontWeight.Bold,
                    color = p.onCardText,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                // Only while nothing is picked: as soon as a day is picked the title already carries the
                // month (the picked day's own month, or the month on screen), so this line would repeat it
                // (Ahmed, 26 Dec: «ديسمبر 2026» under «السبت 26 ديسمبر 2026»).
                if (selectedDate == null) Text(
                    text = month.month.getDisplayName(TextStyle.FULL, locale) + " " + n(month.year),
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = p.mutedText,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            MonthStep(
                forward = true,
                arabic = arabic,
                description = if (arabic) "الشهر اللي جاي" else "Next month",
                onClick = { month = month.plusMonths(1) },
            )
        }
        // The weekday row: the full names, not Android's abbreviations.
        Row(Modifier.fillMaxWidth()) {
            dayNames.forEach { name ->
                Text(
                    text = name,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    fontWeight = FontWeight.Bold,
                    color = p.mutedText,
                )
            }
        }
        // Six rows of seven cells. Sunday first, the week Egypt starts on.
        val firstOfMonth = month.atDay(1)
        val leading = firstOfMonth.dayOfWeek.value % 7 // Sunday = 0
        val cells = leading + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val index = row * 7 + col
                    val dayOfMonth = index - leading + 1
                    if (dayOfMonth in 1..month.lengthOfMonth()) {
                        val date = month.atDay(dayOfMonth)
                        val isSelected = selectedDate == date
                        val isToday = date == today
                        val enabled = selectable(date)
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(RafeeqRadius.small))
                                .background(if (isSelected) p.selectedFill else androidx.compose.ui.graphics.Color.Transparent)
                                // Today keeps a ring of its own: the selection fill says what was picked, the
                                // ring says where "now" is, and a person needs both to read a calendar.
                                .then(
                                    if (isToday) Modifier.border(
                                        1.dp, p.brandText,
                                        RoundedCornerShape(RafeeqRadius.small),
                                    ) else Modifier
                                )
                                .clickable(enabled = enabled) {
                                    state.selectedDateMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
                                }
                                .semantics {
                                    role = Role.Button
                                    selected = isSelected
                                    contentDescription = "$dayOfMonth " +
                                        date.month.getDisplayName(TextStyle.FULL, locale) + " " + n(date.year) +
                                        (if (isToday) (if (arabic) " — النهارده" else " — today") else "")
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = n(dayOfMonth),
                                fontSize = RafeeqType.body,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isSelected -> p.selectedText
                                    enabled -> p.onCardText
                                    else -> p.mutedText.copy(alpha = 0.5f)
                                },
                            )
                        }
                    } else {
                        Box(Modifier.weight(1f).heightIn(min = 44.dp).padding(2.dp))
                    }
                }
            }
        }
    }
}

/**
 * One month step: a 48dp round button with the app's own chevron, drawn the way AppBar draws its own (main, 25 Dec:
 * two text glyphs at the edge read as broken, not as buttons).
 */
@Composable
private fun MonthStep(forward: Boolean, arabic: Boolean, description: String, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    // RTL: "back" points right, "forward" points left. English mirrors it.
    val pointsLeft = if (arabic) forward else !forward
    Box(
        Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(p.actionSoft)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(
                if (pointsLeft) eg.rafeeq.app.R.drawable.rf_chevron_left else eg.rafeeq.app.R.drawable.rf_chevron_right
            ),
            contentDescription = null,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(p.brandText),
            modifier = Modifier.size(20.dp),
        )
    }
}
