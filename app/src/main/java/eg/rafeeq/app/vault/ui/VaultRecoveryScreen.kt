@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.vault.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.i18n.VaultChrome
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultDocuments
import eg.rafeeq.app.vault.VaultLock
import eg.rafeeq.app.vault.VaultRecoveryFlow
import eg.rafeeq.app.vault.VaultRecoveryGate
import eg.rafeeq.app.vault.VaultRecoveryKey
import kotlinx.coroutines.launch
import javax.crypto.SecretKey

/**
 * «نسيت الرقم السري؟» — the way back into a vault whose PIN is gone.
 *
 * Two steps and one rule: the new PIN is never set before the person has proved, right now, that they are the
 * account holder — by signing in to Google again ([VaultRecoveryGate.Proof]). Nothing here deletes a document,
 * and a failed proof leaves the vault exactly as it was: [VaultRecoveryFlow.recover] writes only after every
 * document has opened under the recovered key.
 *
 * A vault whose recovery copy is sealed under the security answer is proved by that answer instead of the account:
 * the account cannot open it. The same gate limits how often an answer may be tried.
 *
 * The screen is never reachable without a vault: the caller shows the entry point only when a lock exists and
 * the recovery copy on this phone belongs to the signed-in account.
 */
@Composable
fun VaultRecoveryScreen(
    services: AppServices,
    nav: Nav,
    docs: VaultDocuments,
    proof: VaultRecoveryGate.Proof,
    /** Called with the recovered key once the new PIN is in place, so the vault can open on it directly. */
    onRecovered: (SecretKey) -> Unit,
    /**
     * The Drive copy, for a phone that has no vault file at all. Null keeps that path out: without a backup
     * there is nothing to adopt, and the flow would only set a lock over an empty vault.
     */
    readDriveBackup: (suspend () -> Any?)? = null
) {
    val store = services.store
    val scope = rememberCoroutineScope()

    // 0: explain and prove, 1: the new PIN.
    var step by remember { mutableStateOf(0) }
    var email by remember { mutableStateOf(proof.accountEmail()) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    val answerWrap = remember {
        VaultRecoveryFlow.readWrap(store)?.takeIf { it.source == VaultRecoveryKey.SOURCE_ANSWER }
    }

    fun nowMs(): Long = services.clock().toEpochMilli()

    fun prove() {
        when (val attempt = VaultRecoveryGate.canAttempt(store, answerWrap != null || email != null, nowMs())) {
            is VaultRecoveryGate.Attempt.Later -> {
                error = VaultChrome.tr(
                    VaultChrome.tr("استنى {seconds} ثانية قبل ما تحاول تاني."),
                    mapOf("seconds" to ((attempt.retryInMs + 999) / 1000).toInt())
                )
            }
            VaultRecoveryGate.Attempt.NoAccount -> {
                error = VaultChrome.tr("مفيش حساب مسجّل دخول، فالاسترجاع مش متاح. سجّل دخول بجوجل.")
            }
            VaultRecoveryGate.Attempt.Allowed -> {
                val wait = VaultRecoveryGate.lockRemainingMs(store, nowMs())
                if (wait > 0) {
                    error = VaultChrome.tr(
                        VaultChrome.tr("محاولات غلط كتير. استنى {seconds} ثانية وجرّب تاني."),
                        mapOf("seconds" to ((wait + 999) / 1000).toInt())
                    )
                    return
                }
                busy = true
                error = ""
                notice = ""
                scope.launch {
                    VaultRecoveryGate.noteAttempt(store, nowMs())
                    val ok = try {
                        if (answerWrap != null) VaultRecoveryFlow.answerOpens(answerWrap, answer) else proof.prove()
                    } catch (e: Exception) {
                        false
                    }
                    busy = false
                    if (ok) {
                        VaultRecoveryGate.clearFails(store)
                        email = proof.accountEmail()
                        notice = ""
                        step = 1
                    } else {
                        VaultRecoveryGate.noteFailedProof(store, nowMs())
                        error = if (answerWrap != null) {
                            VaultChrome.tr("الإجابة مش صح. الخزنة زي ما هي، جرّب تاني بعد شوية.")
                        } else {
                            VaultChrome.tr("مقدرتش أتأكد إنك صاحب الحساب. الخزنة زي ما هي — جرّب تاني.")
                        }
                    }
                }
            }
        }
    }

    fun saveNewPin() {
        if (newPin.length < 6) {
            error = VaultChrome.tr("اختر رقم سري من 6 أرقام على الأقل")
            return
        }
        if (newPin != confirmPin) {
            error = VaultChrome.tr("الرقمين مش زي بعض")
            return
        }
        val wrap = VaultRecoveryFlow.readWrap(store) ?: run {
            error = VaultChrome.tr("الخزنة دي اتعملت قبل ما الاسترجاع يتفعّل، ومفيش نسخة على حسابك. افتحها بالرقم القديم مرة واحدة، وبعدها الاسترجاع هيشتغل.")
            return
        }
        // Two models: the account (20 Dec) and the security answer (24 Dec). A copy keyed by anything else was not made
        // by this build and is not something this screen can open, so it says that instead of asking for a phrase.
        val byAnswer = answerWrap != null && wrap.source == VaultRecoveryKey.SOURCE_ANSWER
        if (!byAnswer && wrap.source != VaultRecoveryKey.SOURCE_ACCOUNT) {
            error = VaultChrome.tr("نسخة الاسترجاع دي مش مربوطة بحساب. الخزنة زي ما هي.")
            return
        }
        val secret = if (byAnswer) answer else try {
            services.auth.user?.uid
        } catch (e: Exception) {
            null
        }
        if (secret.isNullOrBlank()) {
            error = VaultChrome.tr("سجّل دخول بالحساب صاحب الخزنة الأول.")
            return
        }
        busy = true
        error = ""
        scope.launch {
            val localEmpty = try {
                docs.list().isEmpty()
            } catch (e: Exception) {
                false
            }
            // A phone with no vault file gets its documents from the person's own Drive copy; the key comes from
            // the same recovery copy either way.
            // A Drive copy that could not be read is not the same as a phone with no copy (Claude 26): the old line
            // swallowed the failure into null and then ran recover() on an empty vault. A failure stops here with its
            // own message, and only an absent copy falls through.
            val backup = if (localEmpty && readDriveBackup != null) {
                val read = runCatching { readDriveBackup.invoke() }
                if (read.isFailure) {
                    busy = false
                    error = VaultChrome.tr("ما قدرناش نوصل لنسخة درايف دلوقتي. اتأكد من الاتصال وجرّب تاني.")
                    return@launch
                }
                read.getOrNull()
            } else null
            // Off the main thread: an answer-sealed copy costs 310k rounds, long enough to freeze the screen.
            val outcome: Any = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                if (backup != null) {
                    VaultRecoveryFlow.adoptBackup(store, docs, backup, wrap, secret, newPin)
                } else {
                    VaultRecoveryFlow.recover(store, docs, wrap, secret, newPin)
                }
            }
            busy = false
            val done = outcome is VaultRecoveryFlow.Outcome.Done || outcome is VaultRecoveryFlow.AdoptOutcome.Done
            if (!done) {
                error = when (outcome) {
                    VaultRecoveryFlow.Outcome.WrongKey, VaultRecoveryFlow.AdoptOutcome.WrongKey ->
                        VaultChrome.tr("الحساب صح، بس نسخة الاسترجاع دي مش بتاعته. الخزنة زي ما هي.")
                    is VaultRecoveryFlow.Outcome.UnreadableDoc ->
                        VaultChrome.tr("فيه مستند مش قابل للفتح بالمفتاح المسترجع، فمفيش حاجة اتغيرت. جرّب استعادة النسخة من درايف.")
                    VaultRecoveryFlow.Outcome.UnreadableDocuments, VaultRecoveryFlow.AdoptOutcome.UnreadableDocuments ->
                        VaultChrome.tr("ملف الخزنة على الجهاز مش قابل للقراءة. مفيش حاجة اتمسحت.")
                    VaultRecoveryFlow.Outcome.NoWrap, VaultRecoveryFlow.AdoptOutcome.NoWrap ->
                        VaultChrome.tr("الخزنة دي اتعملت قبل ما الاسترجاع يتفعّل، ومفيش نسخة على حسابك. افتحها بالرقم القديم مرة واحدة، وبعدها الاسترجاع هيشتغل.")
                    VaultRecoveryFlow.AdoptOutcome.NotABackup ->
                        VaultChrome.tr("ملف النسخة على درايف مش صالح. الخزنة زي ما هي.")
                    is VaultRecoveryFlow.Outcome.Refused, is VaultRecoveryFlow.AdoptOutcome.Refused ->
                        VaultChrome.tr("مقدرتش أحفظ الرقم السري الجديد. جرّب تاني.")
                    else -> VaultChrome.tr("مقدرتش أسترجع الخزنة. مفيش حاجة اتغيرت.")
                }
                return@launch
            }
            val opened = VaultLock(store).meta()?.let { VaultCrypto.open(newPin, it) }
            if (opened is VaultCrypto.VaultOpen.Open) onRecovered(opened.key)
        }
    }

    ScreenScaffold(VaultChrome.tr("استرجاع الخزنة"), nav) {
        RfCard {
            SectionTitle(
                if (step == 0) VaultChrome.tr("نسيت الرقم السري؟") else VaultChrome.tr("رقم سري جديد")
            )
            if (step == 0 && answerWrap != null) {
                MutedText(VaultChrome.tr("جاوب على السؤال اللي اخترته وقت ما عملت القفل، وبعدها تختار رقم سري جديد. مستنداتك بتفضل زي ما هي."))
                Spacer(Modifier.height(8.dp))
                VaultRecoveryFlow.question(store)?.let { Text(it, fontSize = RafeeqType.body, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it.take(80); error = "" },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !busy,
                    placeholder = { Text(VaultChrome.tr("إجابتك"), fontSize = RafeeqType.body) },
                    colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                Spacer(Modifier.height(8.dp))
                RfButton(
                    VaultChrome.tr("تأكيد الإجابة"),
                    enabled = !busy && eg.rafeeq.app.vault.VaultAnswer.usable(answer),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { prove() }
                )
            } else if (step == 0) {
                MutedText(
                    VaultChrome.tr(
                        VaultChrome.tr("استرجاع الخزنة بيتم بحساب جوجل بتاعك. هنطلب منك تسجّل دخول تاني بنفس الحساب ({email})."),
                        mapOf("email" to (email ?: VaultChrome.tr("مفيش")))
                    )
                )
                MutedText(
                    VaultChrome.tr("ورقك في أمان. تدخل بحسابك، تختار رقم سري جديد، ومستنداتك تفضل زي ما هي — مفيش إيميل بيتبعت ومفيش كود بتستنى. ومعنى ده إن اللي يقدر يدخل حسابك يقدر يفتح خزنتك.")
                )
                Spacer(Modifier.height(8.dp))
                RfButton(
                    VaultChrome.tr("تحقق بحسابك"),
                    enabled = !busy && email != null,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { prove() }
                )
            } else {
                MutedText(VaultChrome.tr("اختار رقم سري جديد. مستنداتك هتفضل زي ما هي، بس مفتاحها هيتغير للرقم ده."))
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter { ch -> ch.isDigit() }.take(12); error = "" },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(VaultChrome.tr("الرقم السري الجديد"), fontSize = RafeeqType.body) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it.filter { ch -> ch.isDigit() }.take(12); error = "" },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(VaultChrome.tr("تأكيد الرقم"), fontSize = RafeeqType.body) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                Spacer(Modifier.height(8.dp))
                RfButton(
                    VaultChrome.tr("احفظ الرقم الجديد"),
                    enabled = !busy && newPin.length >= 6 && newPin == confirmPin,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { saveNewPin() }
                )
            }
            if (notice.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                MutedText(notice)
            }
            if (error.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(error, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.failure)
            }
        }
    }
}

/**
 * Accent that keeps contrast in the dark theme.
 *
 * A local copy of `VaultScreen.kt:827` (which is `private` there, and the same helper is private in ExpensesScreen and
 * WorshipScreen too). Pulling it into `ui/kit` would touch three working screens to fix one import (main, 20 Dec), so
 * the body is duplicated here instead. If it ever moves to the kit, this copy goes with it.
 */
@androidx.compose.runtime.Composable
private fun onAccent(): androidx.compose.ui.graphics.Color {
    val p = eg.rafeeq.app.ui.theme.LocalRafeeq.current
    return if (eg.rafeeq.app.ui.theme.LocalIsDark.current) p.brandLight else p.brand
}
