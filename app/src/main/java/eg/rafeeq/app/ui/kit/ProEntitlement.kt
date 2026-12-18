package eg.rafeeq.app.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eg.rafeeq.app.core.AppServices

/**
 * The account's Pro answer, and whether it has landed yet.
 *
 * `Flags.pro` is a build flag and is always false, which was the whole reason a paying user stayed locked: the
 * dashboard activates the account, and the app has to read that back. [AppServices.entitlements] is the source; this
 * asks it once when the screen appears and holds the answer in state so a refresh moves the screen.
 *
 * [pro] answers false until the first answer lands, which is the same as "not checked yet" and never a wrong yes.
 * [resolved] is there so a screen can say it is still checking instead of flashing a locked card at a paying user.
 */
data class ProState(val pro: Boolean, val resolved: Boolean)

@Composable
fun rememberProState(services: AppServices): ProState {
    val entitlements = services.entitlements
    var pro by remember { mutableStateOf(entitlements.pro) }
    var resolved by remember { mutableStateOf(entitlements.resolved) }
    LaunchedEffect(entitlements) {
        entitlements.refresh()
        pro = entitlements.pro
        resolved = entitlements.resolved
    }
    return ProState(pro = pro, resolved = resolved)
}

/** Just the answer, for a screen that has nothing to say while it is still checking. */
@Composable
fun rememberPro(services: AppServices): Boolean = rememberProState(services).pro
