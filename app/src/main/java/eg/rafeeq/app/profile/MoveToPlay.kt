package eg.rafeeq.app.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.BuildConfig
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle

/**
 * The site APK's last job (Ahmed, 29 Dec 2026): everyone ends up on the Google Play build. The site build shows this
 * on every launch and its one way forward is the store, where the Play build installs over it with every bit of data
 * kept (same package, same signing key, a higher versionCode).
 *
 * A phone with no Play Store at all cannot follow it, and a wall with no door would cost that person their prayer
 * times - so there, and only there, it can be put aside for this launch.
 */
object MoveToPlay {
    const val PACKAGE = "eg.rafeeq.app"
    const val STORE = "com.android.vending"

    /** Pure, tested: the Play build never shows it; the site build always does; only a phone without Play may skip. */
    fun shows(playBuild: Boolean): Boolean = !playBuild
    fun canSkip(hasPlayStore: Boolean): Boolean = !hasPlayStore

    /** A disabled store cannot be opened either. The manifest's <queries> names the store: without it Android 11+ hides it. */
    fun hasPlayStore(context: Context): Boolean =
        runCatching { context.packageManager.getApplicationInfo(STORE, 0).enabled }.getOrDefault(false)

    fun open(context: Context) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PACKAGE")).setPackage(STORE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PACKAGE"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(market) }.recoverCatching { context.startActivity(web) }
    }
}

@Composable
fun MoveToPlayGate() {
    if (!MoveToPlay.shows(BuildConfig.PLAY_BUILD)) return
    val ctx = LocalContext.current
    val skippable = remember { MoveToPlay.canSkip(MoveToPlay.hasPlayStore(ctx)) }
    var skipped by remember { mutableStateOf(false) }
    if (skipped) return
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        RfCard(Modifier.padding(24.dp).widthIn(max = 420.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(HomeProfileChrome.tr("رفيق بقى على Google Play"))
                MutedText(HomeProfileChrome.tr("النسخة دي آخر نسخة من الموقع، ومش هتوصلها تحديثات تاني. نزّل رفيق من Google Play فوقها، وكل بياناتك هتفضل زي ما هي: مواقيتك ومصروفاتك وخزنتك وحسابك."))
                RfButton(HomeProfileChrome.tr("افتح Google Play"), onClick = { MoveToPlay.open(ctx) }, modifier = Modifier.fillMaxWidth())
                if (skippable) RfButtonSecondary(HomeProfileChrome.tr("موبايلي مفيهوش Google Play"), onClick = { skipped = true }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
