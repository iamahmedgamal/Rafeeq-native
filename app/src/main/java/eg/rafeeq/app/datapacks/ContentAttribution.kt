package eg.rafeeq.app.datapacks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import java.net.URI

/** A published correction must not borrow the original row's evidence. */
@Composable fun ContentAttribution(source: ContentSource) {
    val uri = LocalUriHandler.current
    // A host is not proof of a scheme (main, 25 Dec): `intent://host/...` has a host too, and the row was
    // handing it straight to openUri. Only http(s) is a web source, and anything else is not a link we can show.
    val parsed = runCatching { URI(source.url) }.getOrNull() ?: return
    val scheme = parsed.scheme?.lowercase()
    if (scheme != "https" && scheme != "http") return
    val host = parsed.host ?: return
    Text("${TransitServicesChrome.tr("المصدر")} · $host · ${source.date}",
        modifier = Modifier.heightIn(min = 48.dp).clickable { runCatching { uri.openUri(source.url) } },
        fontSize = RafeeqType.caption, color = LocalRafeeq.current.brandText)
}
