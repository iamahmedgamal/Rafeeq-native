package eg.rafeeq.app.pro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.ui.kit.rememberProState

/**
 * The Pro wall where something is actually withheld: the family's extra children, a vault backup bigger than the plan,
 * a locked colour theme.
 *
 * It is the account screen's own pair, not a new visual: [ProGate]'s locked card and then [SubscriptionCard] with the
 * manual flow inside it, so a person who meets Pro here meets the same product they would find in «حسابي» and can send
 * the request from where they hit the wall. Nothing here grants Pro.
 */
@Composable
fun ProWall(services: AppServices, title: String, description: String) {
    val state = rememberProState(services)
    val request = rememberProRequest(services)
    // The plans are asked for as soon as a wall is on screen: a wall with no prices and no links cannot be acted on.
    LaunchedEffect(state.resolved) { if (!state.pro) request.load() }
    ProGate(
        isPro = state.pro,
        loading = !state.resolved,
        title = title,
        description = description,
        subscriptionCard = {
            SubscriptionCard(
                status = null, loading = false, viaFamily = false, startExpanded = true,
                manualAvailable = !eg.rafeeq.app.BuildConfig.PLAY_BUILD,
                manualPro = {
                    if (!eg.rafeeq.app.BuildConfig.PLAY_BUILD) ManualProBlock(
                        config = request.config, busy = request.busy, result = request.result, sent = request.sent,
                        onOpen = request.openUrl, onSubmit = request.submit,
                    )
                },
            )
        },
        content = { },
    )
}
