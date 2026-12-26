package eg.rafeeq.app.tutorial

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import kotlinx.coroutines.delay

/**
 * The first frame of a first launch (Muse, 24 Dec): the symbol with the «رفيق» wordmark under it, centred on the
 * theme's own background, and nothing else - no sentence, no button. It holds for a moment and hands over to the
 * app; the system splash keeps its single icon and is not touched.
 *
 * The wordmark is tinted with the theme's primary text token, never a baked brand colour, so the mark and the word
 * are always the same ink in both themes.
 */
@Composable
fun FirstRunWelcome(onDone: () -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    LaunchedEffect(Unit) {
        delay(1400)
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(if (dark) p.night else p.paper),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Image(
                painterResource(if (dark) R.drawable.ic_rafeeq_logo_dark else R.drawable.ic_rafeeq_logo_light),
                contentDescription = null,
                modifier = Modifier.size(96.dp),
            )
            Icon(
                painterResource(R.drawable.rafeeq_wordmark),
                contentDescription = null,
                tint = ink,
                modifier = Modifier.width(176.dp).height(94.dp),
            )
        }
    }
}

/** True once, on the first launch after install. Device-local; nothing is uploaded. */
@Composable
fun rememberFirstRunDue(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("rafeeq_local", android.content.Context.MODE_PRIVATE) }
    var due by remember { mutableStateOf(!prefs.getBoolean(SEEN_KEY, false)) }
    val markSeen: () -> Unit = {
        prefs.edit().putBoolean(SEEN_KEY, true).apply()
        due = false
    }
    return due to markSeen
}

private const val SEEN_KEY = "rfq_welcome_seen"
