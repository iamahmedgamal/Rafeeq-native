package eg.rafeeq.app.worship.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.worship.WorshipData

/** Playback. The live implementation owns the audio session and the media notification; until it exists nothing plays. */
interface ListenPlayer {
    val playing: Boolean
    fun play(url: String, title: String)
    fun stop()
}

object SilentPlayer : ListenPlayer {
    override val playing = false
    override fun play(url: String, title: String) {}
    override fun stop() {}
}

/** 4. الاستماع: surah player + Cairo Quran radio (Worship.jsx:1442-1477, 622-780). */
@Composable
fun ListenScreen(services: AppServices, player: ListenPlayer = SilentPlayer) {
    val kv = remember { KvWorship(services.store) }
    val p = LocalRafeeq.current
    var reciter by remember { mutableStateOf(kv.get("rafeeq_listen_reciter") ?: WorshipData.RECITERS.first().id) }
    var surah by remember { mutableStateOf(kv.get("rafeeq_listen_surah")?.toIntOrNull() ?: 1) }
    var playing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var radioLoading by remember { mutableStateOf(false) }
    var radioPlaying by remember { mutableStateOf(false) }
    var radioServer by remember { mutableStateOf(0) }
    var radioError by remember { mutableStateOf("") }

    fun surahUrl(reciterId: String, surahNumber: Int): String {
        val base = WorshipData.RECITER_URLS[reciterId] ?: WorshipData.AUDIO_CDN
        return "$base/${surahNumber.toString().padStart(3, '0')}.mp3"
    }

    fun playSurah(next: Int) {
        val clamped = if (next < 1) 1 else if (next > 114) 114 else next
        surah = clamped
        kv.set("rafeeq_listen_surah", clamped.toString())
        error = ""
        playing = true
        val name = WorshipData.SURAHS.getOrNull(clamped - 1)?.name ?: ""
        player.play(surahUrl(reciter, clamped), name)
    }

    Spacer(Modifier.height(4.dp))
    RfCard {
        SectionTitle("تلاوة")
        MutedText("القارئ")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(WorshipData.RECITERS) { rec ->
                RfChip(rec.name, selected = reciter == rec.id, onClick = {
                    reciter = rec.id
                    kv.set("rafeeq_listen_reciter", rec.id)
                })
            }
        }
        Spacer(Modifier.height(8.dp))
        val name = WorshipData.SURAHS.getOrNull(surah - 1)?.name ?: ""
        Text("$surah. $name", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = onInk())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RfButton("السابقة", onClick = { playSurah(surah - 1) })
            RfButton(if (playing) "إيقاف" else "تشغيل", onClick = {
                if (playing) { playing = false; player.stop() } else playSurah(surah)
            })
            RfButton("التالية", onClick = { playSurah(surah + 1) })
        }
        if (error.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccent())
        }
    }

    Spacer(Modifier.height(10.dp))
    RfCard {
        SectionTitle("إذاعة القرآن الكريم من القاهرة")
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RfButton(if (radioPlaying) "إيقاف" else "تشغيل", onClick = {
                if (radioPlaying) {
                    radioPlaying = false
                    player.stop()
                } else {
                    radioLoading = true
                    radioError = ""
                    radioServer = 0
                    radioPlaying = true
                    player.play(WorshipData.RADIO_FALLBACKS[0], "إذاعة القرآن الكريم من القاهرة")
                    radioLoading = false
                }
            })
            RfButton("تبديل السيرفر", onClick = {
                radioServer = (radioServer + 1) % WorshipData.RADIO_FALLBACKS.size
                if (radioPlaying) player.play(WorshipData.RADIO_FALLBACKS[radioServer], "إذاعة القرآن الكريم من القاهرة")
            })
        }
        if (radioLoading) {
            Spacer(Modifier.height(6.dp))
            MutedText("جاري التشغيل… قد ياخد لحظات · اضغط للإلغاء")
        }
        if (radioError.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(radioError, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccent())
        }
    }
}

/** Text colour that reads on both themes: the palette's ink on paper, its paper on night. */
@androidx.compose.runtime.Composable
private fun onInk(): androidx.compose.ui.graphics.Color {
    val p = LocalRafeeq.current
    return if (LocalIsDark.current) p.paper else p.ink
}

/** Accent that keeps contrast in the dark theme. */
@androidx.compose.runtime.Composable
private fun onAccent(): androidx.compose.ui.graphics.Color {
    val p = LocalRafeeq.current
    return if (LocalIsDark.current) p.brandLight else p.brand
}
