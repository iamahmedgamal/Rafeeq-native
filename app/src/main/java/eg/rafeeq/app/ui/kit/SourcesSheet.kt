package eg.rafeeq.app.ui.kit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AndroidUrlOpener
import eg.rafeeq.app.core.rememberUrlOpener
import eg.rafeeq.app.i18n.UiKitChrome
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** One readable source: a human label and the page it came from. */
data class SourceEntry(val label: String, val url: String)

/**
 * The sources a screen may show: web links only, each page once, in the
 * order given. A blank label falls back to the host so a row is never
 * an anonymous link.
 */
fun cleanSources(sources: List<SourceEntry>): List<SourceEntry> =
    sources
        .map { SourceEntry(it.label.trim(), it.url.trim()) }
        .filter { AndroidUrlOpener.isWebUrl(it.url) }
        .distinctBy { it.url }
        .map { if (it.label.isBlank()) it.copy(label = sourceHost(it.url)) else it }

fun sourceHost(url: String): String =
    url.removePrefix("https://").removePrefix("http://")
        .substringBefore("/").removePrefix("www.")

/**
 * Muse decision 2026-12-18: a source link does not repeat beside every
 * row. One quiet icon on the screen opens one sheet listing every
 * source behind it — a product with seven sourced alternatives shows
 * one icon, not seven external links, and a directory page carries no
 * external links at all. With no sources the icon does not render.
 * OfficialSources (the sources page itself) is untouched by this.
 */
@Composable
fun SourcesIconButton(
    title: String,
    sources: List<SourceEntry>,
    modifier: Modifier = Modifier,
) {
    val clean = remember(sources) { cleanSources(sources) }
    if (clean.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier.size(48.dp)) {
        Icon(
            painterResource(R.drawable.lucide_book_text),
            contentDescription = UiKitChrome.tr("المصادر"),
            tint = LocalRafeeq.current.brandText,
            modifier = Modifier.size(20.dp),
        )
    }
    if (open) {
        SourcesSheet(title = title, sources = clean, onDismiss = { open = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourcesSheet(title: String, sources: List<SourceEntry>, onDismiss: () -> Unit) {
    val p = LocalRafeeq.current
    val opener = rememberUrlOpener()
    var failed by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = RafeeqRadius.sheet, topEnd = RafeeqRadius.sheet),
        containerColor = p.cardSurface,
        contentColor = p.onCardText,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .padding(horizontal = RafeeqSpacing.lg)
                // Muse, 20 Dec (priority 1, single-screen): the last source row sat against the system navigation
                // bar and the domain line under it was covered. The sheet is a bottom sheet, so it has to clear the
                // navigation inset itself - a fixed 24dp pad knows nothing about a gesture bar.
                .navigationBarsPadding()
                .padding(bottom = RafeeqSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        UiKitChrome.tr("المصادر"),
                        fontSize = RafeeqType.title,
                        fontWeight = FontWeight.Bold,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                    )
                    if (title.isNotBlank()) {
                        Text(
                            title,
                            fontSize = RafeeqType.caption,
                            color = p.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painterResource(R.drawable.lucide_x),
                        contentDescription = UiKitChrome.tr("إغلاق"),
                        tint = p.mutedText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                sources.forEachIndexed { index, source ->
                    if (index > 0) HorizontalDivider(color = p.dividerLine)
                    Row(
                        Modifier.fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable { failed = !opener.open(source.url) }
                            .padding(vertical = RafeeqSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                source.label,
                                fontSize = RafeeqType.body,
                                fontWeight = FontWeight.Bold,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                            )
                            Text(
                                sourceHost(source.url),
                                fontSize = RafeeqType.caption,
                                color = p.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(RafeeqSpacing.md))
                        Icon(
                            painterResource(R.drawable.lucide_external_link),
                            contentDescription = null,
                            tint = p.brandText,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (failed) {
                Text(
                    UiKitChrome.tr("الرابط ما فتحش على الجهاز ده."),
                    fontSize = RafeeqType.caption,
                    color = p.mutedText,
                )
            }
        }
    }
}
