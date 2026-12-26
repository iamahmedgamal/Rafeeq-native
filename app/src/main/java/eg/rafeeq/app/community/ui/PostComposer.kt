package eg.rafeeq.app.community.ui

import eg.rafeeq.app.ui.theme.RafeeqType

import eg.rafeeq.app.ui.kit.RfButton
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.*
import eg.rafeeq.app.i18n.CommunityChrome
import kotlinx.coroutines.launch

/** Compose form from Community.jsx (showNew form). Sending goes through [CommunityRepository.createPost]. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun PostComposer(repo: CommunityRepository, health: Boolean, isPro: Boolean, isAdmin: Boolean, onDone: () -> Unit, onMessage: (String) -> Unit, onHeld: (String) -> Unit = onMessage) {
    val rooms = CommunityData.ROOMS.filter { health || it.id != "family" }
    var room by remember { mutableStateOf(rooms.first().id) }
    var tag by remember { mutableStateOf(CommunityData.POST_TAGS.first().id) }
    var title by remember { mutableStateOf("") }; var body by remember { mutableStateOf("") }
    var official by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // No own padding: the scaffold already frames the screen (double frame otherwise).
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(CommunityChrome.tr("موضوع المشاركة"), fontSize = RafeeqType.caption)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            rooms.forEach { r -> eg.rafeeq.app.ui.kit.RfChip(CommunityChrome.tr(r.label), room == r.id, { room = r.id }) }
        }
        Text(PostDraft.privacyNote(health), fontSize = RafeeqType.caption)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CommunityData.POST_TAGS.forEach { t -> eg.rafeeq.app.ui.kit.RfChip(CommunityChrome.tr(t.label), tag == t.id, { tag = t.id }) }
        }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), placeholder = { Text(CommunityChrome.tr("العنوان (اختياري)")) }, singleLine = true, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), placeholder = { Text(CommunityChrome.tr("اكتب البوست هنا...")) }, minLines = 3, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        if (!isPro) Text(CommunityChrome.tr("تقدر تعدّل البوست أول 15 دقيقة بعد النشر."), fontSize = RafeeqType.caption)
        if (isAdmin) Row { eg.rafeeq.app.ui.kit.RfCheckbox(official, { official = it }); Text(CommunityChrome.tr("النشر كحساب «رفيق» الرسمي الموثّق"), fontSize = RafeeqType.caption) }
        RfButton(text = CommunityChrome.tr(if (busy) "جارٍ النشر..." else "نشر المشاركة"), onClick = {
            val err = PostDraft.error(title, body)
            if (err != null) { onMessage(err); return@RfButton }
            busy = true; onMessage("")
            scope.launch {
                val result = repo.publishPost(room, tag, title.trim(), body.trim(), isAdmin && official)
                busy = false
                when {
                    result.error != null -> onMessage(result.error)
                    result.reviewRequired -> onHeld(result.message.orEmpty())
                    else -> onDone()
                }
            }
        }, enabled = !busy && PostDraft.bodyReady(body), modifier = Modifier.fillMaxWidth())
    }
}
