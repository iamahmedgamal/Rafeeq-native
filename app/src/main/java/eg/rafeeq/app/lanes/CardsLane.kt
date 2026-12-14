package eg.rafeeq.app.lanes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.cards.DailyCardDeck
import eg.rafeeq.app.cards.DailyCardTile
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.EmptyState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.worship.PrayerCalendar

/**
 * Lane H: «بطاقة اليوم». Today's card from [DailyCardDeck] (same Cairo day the home
 * tile uses), full text, with next/previous browsing through the rotation pool.
 * The card `source` is data for the Sources page and is never rendered here.
 */
object CardsLane : LaneEntry {
    override val tabId = "cards"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val today = remember(services) {
            services.clock().atZone(PrayerCalendar.EGYPT).toLocalDate().toString()
        }
        val pool = remember { DailyCardDeck.rotationPool() }
        val todayCard = remember(today) { DailyCardDeck.cardForDay(today) }
        // Index into the pool once browsing starts; null = still on today's card.
        var browseIndex by remember { mutableStateOf<Int?>(null) }
        val shown = browseIndex?.let { pool.getOrNull(it) } ?: todayCard

        ScreenScaffold("بطاقة اليوم", nav) {
            if (shown == null) {
                EmptyState("مفيش بطاقة النهاردة", "جرّب تفتح الشاشة تاني بعد شوية.")
            } else {
                DailyCardTile(shown)
                MutedText(
                    if (browseIndex == null) "دي بطاقة النهاردة، وبتتغير كل يوم."
                    else "بتتصفح بطاقات تانية من مجموعة رفيق."
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RfButtonSecondary(
                        "البطاقة اللي قبلها",
                        onClick = {
                            val cur = browseIndex ?: pool.indexOfFirst { it.id == todayCard?.id }.coerceAtLeast(0)
                            browseIndex = if (pool.isEmpty()) null else (cur - 1 + pool.size) % pool.size
                        },
                        modifier = Modifier.weight(1f),
                        enabled = pool.isNotEmpty()
                    )
                    RfButton(
                        "بطاقة تانية",
                        onClick = {
                            val cur = browseIndex ?: pool.indexOfFirst { it.id == todayCard?.id }.coerceAtLeast(0)
                            browseIndex = if (pool.isEmpty()) null else (cur + 1) % pool.size
                        },
                        modifier = Modifier.weight(1f),
                        enabled = pool.isNotEmpty()
                    )
                }
                if (browseIndex != null) {
                    RfButtonSecondary(
                        "ارجع لبطاقة النهاردة",
                        onClick = { browseIndex = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
