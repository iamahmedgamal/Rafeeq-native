package eg.rafeeq.app.pro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.ui.kit.rememberProState

/**
 * The Pro wall where something is actually withheld: the family's extra children, a vault backup bigger than the plan,
 * a locked colour theme.
 *
 * It is the account screen's own pair, not a new visual: [ProGate]'s locked card and then either the plans page itself
 * or [SubscriptionCard] with the manual flow inside it. Nothing here grants Pro.
 *
 * [onOpenPlans] is the path that works in both builds. The inline [SubscriptionCard] takes its billing seam from the
 * caller and this wall has none, so on the Play build it can only show prices above «الاشتراك مش مفتوح لسه»: no store
 * purchase and, since the Play build hides the manual route, no way to buy at all. A caller that can reach the plans
 * route passes it here and the wall offers that button instead.
 */
@Composable
fun ProWall(services: AppServices, title: String, description: String, onOpenPlans: (() -> Unit)? = null) {
    val state = rememberProState(services)
    val request = rememberProRequest(services)
    // The plans are asked for as soon as a wall is on screen: a wall with no prices and no links cannot be acted on.
    LaunchedEffect(state.resolved) { if (!state.pro) request.load() }
    ProGate(
        isPro = state.pro,
        loading = !state.resolved,
        title = title,
        description = description,
        subscriptionCard = if (onOpenPlans != null) {
            {
                eg.rafeeq.app.ui.kit.RfButton("شوف الباقات", onOpenPlans)
            }
        } else {
            {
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
            }
        },
        content = { },
    )
}
