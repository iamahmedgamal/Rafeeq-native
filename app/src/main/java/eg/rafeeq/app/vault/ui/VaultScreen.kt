@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.vault.ui

import androidx.compose.foundation.clickable
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.i18n.VaultChrome
import eg.rafeeq.app.vault.MemoryVaultDocuments
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultDocuments
import eg.rafeeq.app.vault.VaultDocumentsUnreadableException
import eg.rafeeq.app.vault.VaultLock
import eg.rafeeq.app.vault.VaultRecoveryFlow
import eg.rafeeq.app.vault.VaultSetup
import eg.rafeeq.app.vault.VaultPdf
import eg.rafeeq.app.vault.VaultRestore
import eg.rafeeq.app.vault.VaultRowView
import eg.rafeeq.app.worship.WorshipDateFormat
import eg.rafeeq.app.expenses.Json
import javax.crypto.SecretKey

/** The seven document kinds the web app offers (Vault.jsx:17-23). */
val VAULT_CATS = listOf(
    "بطاقة الرقم القومي (وجه وظهر)",
    "جواز السفر",
    "رخصة القيادة",
    "رخصة السيارة",
    "شهادة الميلاد",
    "كارنيه التأمين الصحي / النقابة",
    "أوراق أخرى"
)

/** Photo capture. The live implementation opens the camera or the gallery and returns data URLs. */
interface VaultImagePicker {
    suspend fun pick(): List<String>
}

object NoVaultImagePicker : VaultImagePicker {
    override suspend fun pick(): List<String> = emptyList()
}

/** Saving and picking the backup file. The live implementation owns the document picker and the share sheet. */
interface VaultBackupIo {
    suspend fun export(fileName: String, json: String): Boolean
    /** Returns (fileName, json) or null when the person cancels. */
    suspend fun pick(): Pair<String, String>?
}

/** Saving or sharing the built PDF. The live implementation owns the share sheet and the file picker. */
interface VaultPdfIo {
    suspend fun share(fileName: String, base64Pdf: String): Boolean
}

object NoVaultPdfIo : VaultPdfIo {
    override suspend fun share(fileName: String, base64Pdf: String): Boolean = false
}

object NoVaultBackupIo : VaultBackupIo {
    override suspend fun export(fileName: String, json: String): Boolean = false
    override suspend fun pick(): Pair<String, String>? = null
}

/**
 * Lane E: الخزنة المحلية. Lock setup and unlock, on top of the parity-tested crypto.
 * The document list, the scan/add flow and backup import come next; this screen never claims them.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun VaultScreen(
    services: AppServices,
    nav: Nav,
    docs: VaultDocuments = MemoryVaultDocuments(),
    picker: VaultImagePicker = NoVaultImagePicker,
    backupIo: VaultBackupIo = NoVaultBackupIo,
    /** The Drive backup. Null keeps the card out entirely (renders and tests that have no Drive). */
    drive: eg.rafeeq.app.vault.drive.VaultDrive? = null,
    /** Opens the Google account picker, for the sign-in the Drive backup needs. */
    onSignIn: (() -> Unit)? = null,
    pdfIo: VaultPdfIo = NoVaultPdfIo,
    /** Render seams: start directly in the unlocked vault, and with the add form open. */
    startUnlocked: Boolean = false,
    /** A key recovered a moment ago: the vault opens on it without asking for the PIN that was just replaced. */
    startKey: SecretKey? = null,
    /** Opens the recovery screen. Null keeps the entry point out (a build with no account, or no mailer). */
    onForgotPin: (() -> Unit)? = null,
    startAdding: Boolean = false,
    startCategoryOpen: Boolean = false,
    /** Render seam for the document viewer: the row it opens on. */
    startViewDoc: Map<String, Any?>? = null,
    /** Render seam: the wall open, for a screenshot of it. */
    startProWall: Boolean = false,
    requestAdd: Boolean = false,
) {
    // The live Pro answer: a Pro account raises the document limit on restore, and the build flag could never do it.
    val proNow = eg.rafeeq.app.ui.kit.rememberPro(services)
    val lock = remember { VaultLock(services.store) }
    val p = LocalRafeeq.current
    // Resolve any interrupted rekey before reading the verifier or displaying documents.
    val initialReady = remember { eg.rafeeq.app.sync.VaultSync.ready(services.store, docs) }
    var meta by remember { mutableStateOf(lock.meta()) }
    var pin by remember { mutableStateOf("") }
    // The security question and its answer (Ahmed, 24 Dec): the vault's second key is what the person answers,
    // not their account id. Both live only in this composition until the lock is created.
    var question by remember { mutableStateOf(eg.rafeeq.app.vault.VaultAnswer.QUESTIONS.first()) }
    var answer by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    // A key derivation is running: the open button stops taking presses until it answers.
    var opening by remember { mutableStateOf(false) }
    var unlocked by remember { mutableStateOf(startUnlocked || startKey != null) }
    var key by remember { mutableStateOf<SecretKey?>(startKey) }
    // A corrupt documents file is an explicit failure state, never an empty
    // vault: rows stays empty only as a placeholder while docsUnreadable
    // blocks every add/import/backup/restore path below.
    val initialDocs = remember {
        try {
            if (!initialReady) throw VaultDocumentsUnreadableException()
            docs.list() to false
        } catch (_: VaultDocumentsUnreadableException) {
            emptyList<Map<String, Any?>>() to true
        }
    }
    var rows by remember { mutableStateOf(initialDocs.first) }
    var docsUnreadable by remember { mutableStateOf(initialDocs.second) }
    var adding by remember { mutableStateOf(startAdding) }
    var pendingAdd by androidx.compose.runtime.saveable.rememberSaveable(requestAdd) { mutableStateOf(requestAdd) }
    var editId by remember { mutableStateOf("") }
    var editHasLegacyImages by remember { mutableStateOf(false) }
    var cat by remember { mutableStateOf(VAULT_CATS.first()) }
    var catOpen by remember { mutableStateOf(startCategoryOpen) }
    var title by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var images by remember { mutableStateOf(listOf<String>()) }
    var confirmDelete by remember { mutableStateOf("") }
    var backupName by remember { mutableStateOf("") }
    var backupJson by remember { mutableStateOf("") }
    var backupPin by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    // A backup over the plan is not a failed import: it is the one place where Pro is what is missing, so it gets the
    // account screen's own card instead of a red line.
    var proWall by remember { mutableStateOf(startProWall) }
    // Recovery is a choice the person makes here, while the vault is open (22 Dec): nothing enrolls
    // itself, and until this is on there is no wrap and no way back through the account.
    var recoveryOptIn by remember { mutableStateOf(VaultRecoveryFlow.isOptIn(services.store)) }
    var viewDoc by remember { mutableStateOf<Map<String, Any?>?>(startViewDoc) }
    var driveMsg by remember { mutableStateOf("") }
    var driveBusy by remember { mutableStateOf(false) }
    // Documents the backup refused to upload because they are stored readable (an older vault shape).
    // The count drives one button that seals them with the key in hand; zero hides it.
    var unsealedDocs by remember { mutableStateOf(0) }
    // Rows no key can fix. They get their own count and their own two steps (export, then drop).
    var damagedDocs by remember { mutableStateOf(0) }
    var damageArmedAt by remember { mutableStateOf(0L) }
    // A second, informed tap, not a dialog. Held as a time so it cannot outlive the moment: leaving the
    // screen and coming back must not leave a restore one tap away from replacing the documents.
    var driveRestoreArmedAt by remember { mutableStateOf(0L) }
    var driveWipeArmedAt by remember { mutableStateOf(0L) }
    // nowMs is declared before its first caller: a local function in Kotlin must be in scope where it is used.
    fun nowMs(): Long = services.clock().toEpochMilli()
    fun restoreArmed(): Boolean = driveRestoreArmedAt != 0L && nowMs() - driveRestoreArmedAt < 20000L
    val scope = rememberCoroutineScope()
    // Whether the recovery entry point belongs on this screen at all. One PBKDF2 pass, and only when the lock
    // or the account changes: a wrap left behind by another account on this phone is not offered, because the
    // reset it promises would end in «الكود صح بس النسخة مش بتاعتك».
    fun refreshRows(): Boolean = try {
        val pending = eg.rafeeq.app.sync.VaultSync.hasPendingJournal(services.store)
        if (!eg.rafeeq.app.sync.VaultSync.ready(services.store, docs)) throw VaultDocumentsUnreadableException()
        if (pending) {
            meta = lock.meta()
            viewDoc = null
            key = null
            unlocked = false
        }
        rows = docs.list()
        true
    } catch (_: VaultDocumentsUnreadableException) {
        rows = emptyList()
        docsUnreadable = true
        false
    }

    // One place for the backup answer, so the retry after sealing says the same things as the first tap.
    // A document stored readable is named as what it is, not as a connection problem: «جرّب تاني» on a vault
    // that will never upload leaves the person retrying something that cannot work.
    suspend fun driveBackup(driveNow: eg.rafeeq.app.vault.drive.VaultDrive) {
        driveBusy = true
        driveMsg = ""
        unsealedDocs = 0
        damagedDocs = 0
        damageArmedAt = 0L
        driveMsg = when (val r = eg.rafeeq.app.vault.drive.VaultDriveBackup.backup(driveNow, services.store, docs)) {
            is eg.rafeeq.app.vault.drive.VaultDriveBackup.Backup.Done -> VaultChrome.tr(VaultChrome.tr("اتحفظت نسخة فيها {count} مستند في درايفك."), mapOf("count" to r.docs))
            eg.rafeeq.app.vault.drive.VaultDriveBackup.Backup.NeedsSignIn -> {
                onSignIn?.invoke()
                VaultChrome.tr("لازم تسجل دخول بجوجل الأول عشان النسخة تتحفظ في درايفك.")
            }
            eg.rafeeq.app.vault.drive.VaultDriveBackup.Backup.NothingToBackup -> VaultChrome.tr("مفيش مستندات مشفّرة تتحفظ. اقفل الخزنة برقمك الأول.")
            is eg.rafeeq.app.vault.drive.VaultDriveBackup.Backup.Unsealed -> {
                unsealedDocs = r.docs
                VaultChrome.tr(VaultChrome.tr("فيه {count} مستند من نسخة قديمة لسه من غير تشفير، فما عملناش النسخة. دوس «أمّن البيانات» وهنحفظها بعدها."), mapOf("count" to r.docs))
            }
            is eg.rafeeq.app.vault.drive.VaultDriveBackup.Backup.Damaged -> {
                damagedDocs = r.docs
                VaultChrome.tr(VaultChrome.tr("فيه {count} صف تالف في الخزنة ومعرفناش نأمّنه، فالنسخة على درايف مش بتتعمل."), mapOf("count" to r.docs))
            }
            eg.rafeeq.app.vault.drive.VaultDriveBackup.Backup.Failed -> VaultChrome.tr("ما قدرناش نوصل لدرايف. جرّب تاني.")
        }
        driveBusy = false
    }

    // The device export, in one place: the backup card's own button, and the step offered when a damaged
    // row stops the Drive copy. Answers whether a file was prepared. Suspend because the picker and the
    // writer are (VaultBackupIo.export), and every caller already runs inside a coroutine.
    suspend fun exportToDevice(): Boolean {
        // "Encrypted" must be true of every row in the file: a legacy plain row is sealed with the key in
        // hand, and with a lock but no key the export refuses instead of writing readable documents under
        // an encrypted label.
        val activeKey = key
        if (meta != null && activeKey == null) {
            notice = VaultChrome.tr("افتح الخزنة برقمك الأول عشان النسخة تطلع مشفّرة بالكامل.")
            return false
        }
        val exportDocs = if (activeKey != null) rows.map { VaultCrypto.sealDoc(activeKey, it) } else rows
        val payload = Json.write(
            linkedMapOf<String, Any?>(
                "v" to 2,
                "exportedAt" to services.clock().toString(),
                "meta" to meta?.toMap(),
                "docs" to exportDocs
            )
        )
        val name = "rafeeq-vault-backup-" + services.clock().toString().take(10) + ".json"
        val ok = backupIo.export(name, payload)
        notice = if (ok) VaultChrome.tr("تم تجهيز النسخة") else VaultChrome.tr("تعذر تجهيز النسخة")
        return ok
    }

    // The store holds sealed rows; the list and the viewer need the plain fields, so unseal with the key in hand.
    // Unsealing every row is AES work over the whole vault, and it used to run inside composition: a big vault
    // froze the screen before its first frame (review item 23). It runs on a worker now, and the list redraws
    // when the plain rows are ready.
    var shownDocs by remember { mutableStateOf(rows) }
    LaunchedEffect(rows, key) {
        val active = key
        val unreadableTitle = VaultChrome.tr("مستند مش قابل للقراءة")
        val unreadableReason = VaultChrome.tr("البيانات المحفوظة تالفة أو برقم سري مختلف")
        // A row that will not unseal must not draw as a nameless document with 0 photos, and it must not open
        // the editor either: the editor saves under the same id, over a ciphertext nobody can read.
        shownDocs = if (active == null) rows else withContext(Dispatchers.Default) {
            rows.map { row -> VaultRowView.display(active, row, unreadableTitle, unreadableReason) }
        }
        // Documents saved before expiry reminders existed get theirs the first time the vault is opened (29 Dec);
        // arming is idempotent, so opening it again changes nothing.
        if (active != null) for (doc in shownDocs) {
            val id = doc["id"] as? String ?: continue
            val exp = (doc["expiry"] as? String)?.takeIf { it.isNotBlank() } ?: continue
            val kind = VaultChrome.tr((doc["cat"] as? String).orEmpty().ifBlank { "مستند" })
            runCatching { eg.rafeeq.app.vault.VaultExpiryReminders.arm(services.store, services.notifier, id, kind, exp) }
        }
    }

    // Pressing «تعديل» or «عرض» opens a panel further down the same scrolling screen. Without this the result
    // sat below the fold and the press looked like nothing happened (review item 21).
    val formRequester = remember { BringIntoViewRequester() }
    val viewerRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(adding, editId) {
        if (adding) {
            withFrameNanos { }
            withFrameNanos { }
            formRequester.bringIntoView()
        }
    }
    LaunchedEffect(viewDoc) {
        if (viewDoc != null) {
            withFrameNanos { }
            withFrameNanos { }
            viewerRequester.bringIntoView()
        }
    }

    ScreenScaffold(VaultChrome.tr("الخزنة"), nav) {
        if (docsUnreadable) {
            // The vault file cannot be read. Two honest exits, both the person's own act - a re-read
            // once the file is sound, or their Drive copy replacing it - carried by the kit's ErrorState
            // so the failure looks like every other full-screen failure in the app instead of a card
            // stranded at the top of an empty screen (main, 26 Dec).
            eg.rafeeq.app.ui.kit.ErrorState(
                message = VaultChrome.tr("ملف مستندات الخزنة مش قابل للقراءة"),
                description = VaultChrome.tr("الملف المحفوظ على الجهاز تالف أو مش بالشكل المتوقع، فمش هنعتبر الخزنة فاضية. مفيش حاجة اتمسحت ومفيش حاجة اتكتبت فوق الملف. احتفظ بنسختك الاحتياطية أو نسخة درايف، ومتحاولش تضيف أو تستورد مستندات لحد ما الملف يتراجع."),
                retryLabel = VaultChrome.tr("حاول تاني"),
                onRetry = {
                    if (!driveBusy) {
                        if (refreshRows()) {
                            docsUnreadable = false
                            driveMsg = ""
                        } else {
                            driveMsg = VaultChrome.tr("الملف لسه مش قابل للقراءة.")
                        }
                    }
                },
                secondaryLabel = if (drive != null) VaultChrome.tr("استرجاع من درايف") else null,
                onSecondary = if (drive != null) ({
                    if (!driveBusy) scope.launch {
                        driveBusy = true
                        driveMsg = when (val r = eg.rafeeq.app.vault.drive.VaultDriveBackup.restore(drive, services.store, docs)) {
                            is eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.Done -> {
                                meta = lock.meta()
                                docsUnreadable = false
                                refreshRows()
                                VaultChrome.tr(VaultChrome.tr("اترجع {count} مستند من درايفك. افتح الخزنة برقمك السري."), mapOf("count" to r.docs))
                            }
                            eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.NoBackup -> VaultChrome.tr("مفيش نسخة في حسابك على درايف.")
                            else -> VaultChrome.tr("ما قدرناش نقرا النسخة. جرّب تاني.")
                        }
                        driveBusy = false
                    } }) else null,
            )
            if (driveMsg.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                MutedText(driveMsg)
            }
        } else if (!unlocked) {
            val current = meta
            if (current == null) {
                // Only a new local vault needs confirmation. Never save this draft to a bundle.
                var confirmation by remember { mutableStateOf("") }
                val mismatch = confirmation.isNotEmpty() && confirmation.length >= pin.length && confirmation != pin
                RfCard {
                    // Title once: the screen bar already says «الخزنة», so the card says what to do, not the name again.
                    SectionTitle(VaultChrome.tr("عيّن رقم سري للخزنة"))
                    // Two lines, not twelve: what is kept and the way back. The faint wall of text read as a warning
                    // and washed out on the dark card (b6-4/b6-8). The old middle line claimed nothing reaches a
                    // server unless the user turns on their own Drive copy - the app writes to Firestore and the
                    // vault key sits in the account settings, so the promise was false (main, 25 Dec: a privacy
                    // screen may not promise what the app does not do).
                    Text(
                        VaultChrome.tr("• احفظ صور بطاقتك وجوازك وأوراقك المهمة مشفّرة على جهازك."),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        color = onInk().copy(alpha = 0.88f),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        VaultChrome.tr("• الاسترجاع بحساب جوجل اختياري بعد الفتح؛ من غيره نسيان الرقم يعني عدم فتح المستندات."),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        color = onInk().copy(alpha = 0.88f),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(12); confirmation = ""; error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(VaultChrome.tr("6 أرقام على الأقل"), fontSize = RafeeqType.body) },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), colors = eg.rafeeq.app.ui.kit.rfFieldColors(placeholder = LocalRafeeq.current.onCardText.copy(alpha = 0.75f)))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it.filter { ch -> ch.isDigit() }.take(12); error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = pin.length >= 6,
                        isError = mismatch,
                        // A placeholder, not a label (main, 23 Dec): this was the only field in the vault that
                        // used the label slot, and the label role draws at 3.26:1 on the dark field while the
                        // placeholder draws at 6.08:1 - so the confirmation field, the one that matters most, was
                        // the hardest to read. Every other field on this screen and on the recovery screen already
                        // uses a placeholder, so this is also the consistent shape.
                        placeholder = { Text(VaultChrome.tr("تأكيد الرقم"), fontSize = RafeeqType.body) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), colors = eg.rafeeq.app.ui.kit.rfFieldColors(placeholder = LocalRafeeq.current.onCardText.copy(alpha = 0.75f)))
                    if (mismatch) Text(VaultChrome.tr("الرقمين مش زي بعض"), color = LocalRafeeq.current.failure)
                    Spacer(Modifier.height(12.dp))
                    SectionTitle(VaultChrome.tr("سؤال الأمان"))
                    Text(
                        VaultChrome.tr("اختار سؤال واكتب إجابته. الإجابة دي هي الباب الوحيد للخزنة لو نسيت الرقم — مفيش استرجاع من غيرها، ومفيش حد يقدر يرجعها لك. ولو داخل بحسابك، نسخة من مفتاح الخزنة متقفلة بإجابتك بتتحفظ في إعدادات حسابك."),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        color = onInk().copy(alpha = 0.88f),
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        eg.rafeeq.app.vault.VaultAnswer.QUESTIONS.forEach { q ->
                            RfChip(q, selected = question == q, onClick = { question = q; error = "" })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { answer = it.take(80); error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(VaultChrome.tr("إجابتك"), fontSize = RafeeqType.body) },
                        colors = eg.rafeeq.app.ui.kit.rfFieldColors(placeholder = LocalRafeeq.current.onCardText.copy(alpha = 0.75f)))
                    if (answer.isNotEmpty() && !eg.rafeeq.app.vault.VaultAnswer.usable(answer)) {
                        Text(VaultChrome.tr("الإجابة قصيرة — 4 حروف على الأقل"), color = LocalRafeeq.current.failure)
                    }
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = LocalRafeeq.current.failure)
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton(VaultChrome.tr("فعّل القفل"), enabled = pin.length >= 6 && pin == confirmation && eg.rafeeq.app.vault.VaultAnswer.usable(answer), modifier = Modifier.fillMaxWidth(), onClick = {
                        if (!Regex("^\\d{6,}$").matches(pin)) {
                            error = VaultChrome.tr("اختر رقم سري من 6 أرقام على الأقل")
                        } else {
                            try {
                                // One call: the lock and its recovery enrollment are the same step, so a lock
                                // can no longer exist with no way back into it.
                                val created = VaultSetup.create(services.store, pin, services.auth.user?.uid)
                                meta = created.meta
                                key = created.key
                                unlocked = true
                                // The wrap is sealed under the ANSWER, on Dispatchers.Default (310k rounds):
                                // the screen stays alive while the key is derived, and the recovery copy is the
                                // person's, not their account's.
                                scope.launch {
                                    eg.rafeeq.app.vault.VaultRecoveryFlow.prepareWithAnswer(
                                        services.store, created.key, question, answer,
                                    )
                                    answer = ""
                                }
                                confirmation = ""
                                pin = ""
                                error = ""
                            } catch (e: Exception) {
                                error = VaultChrome.tr("تعذر تفعيل القفل")
                            }
                        }
                    })
                }
            } else {
                RfCard {
                    SectionTitle(VaultChrome.tr("افتح الخزنة"))
                    MutedText(VaultChrome.tr("اكتب الرقم السري عشان تشوف مستنداتك أو تضيف مستند جديد. المستندات محفوظة على جهازك مشفّرة بالرقم ده."))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(12); error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(VaultChrome.tr("الرقم السري"), fontSize = RafeeqType.body) },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), colors = eg.rafeeq.app.ui.kit.rfFieldColors(placeholder = LocalRafeeq.current.onCardText.copy(alpha = 0.75f)))
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = LocalRafeeq.current.failure)
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton(VaultChrome.tr("فتح"), onClick = {
                        val wait = lock.lockoutRemainingMs(nowMs())
                        if (wait > 0) {
                            error = VaultChrome.tr(VaultChrome.tr("محاولات غلط كتير. استنى {seconds} ثانية وجرّب تاني."), mapOf("seconds" to Math.ceil(wait / 1000.0).toInt()))
                        } else if (opening) {
                            // A second press while the key is being derived would start a second derivation of the
                            // same PIN and race the first one's answer onto the screen.
                        } else {
                            // PBKDF2 at 310k rounds is about a second of arithmetic, and it ran on the main thread:
                            // the press froze the screen with nothing on it to say anything was happening (Claude's
                            // review, item 25). It runs on Dispatchers.Default now; the answer comes back here.
                            val typedPin = pin
                            scope.launch {
                                opening = true
                                val opened = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                    VaultCrypto.open(typedPin, current)
                                }
                                when (opened) {
                                    is VaultCrypto.VaultOpen.Open -> {
                                        lock.saveAttempts(0, 0)
                                        // A vault built before recovery was enrolled gets it here, on the first
                                        // unlock after the update, while the key is in hand.
                                        VaultRecoveryFlow.ensureEnrolled(services.store, opened.key, services.auth.user?.uid)
                                        key = opened.key
                                        unlocked = true
                                        pin = ""
                                        error = ""
                                        refreshRows()
                                    }
                                    is VaultCrypto.VaultOpen.WrongPin -> {
                                        lock.saveAttempts(lock.attempts().fails + 1, nowMs())
                                        error = VaultChrome.tr("الرقم السري غير صحيح")
                                    }
                                    is VaultCrypto.VaultOpen.Unreadable -> {
                                        // Not a wrong PIN, so it is not counted as an attempt and the copy never blames the
                                        // person's memory. Nothing here deletes anything, so the line says only that.
                                        lock.saveAttempts(0, 0)
                                        // The sentence used to end «وجرّب الاسترجاع» for everyone while the button was
                                        // gated on a recovery copy already existing. Creating the lock enrolls recovery now
                                        // and the button is always on the screen, so a recovery copy is the normal case,
                                        // not the exception. This line still stops at what happened; the button names itself.
                                        error = VaultChrome.tr("الخزنة مش قابلة للفتح دلوقتي. مفيش حاجة اتمسحت.")
                                    }
                                }
                                opening = false
                            }
                        }
                    })
                    // The way back, shown whenever this build can prove an account (Ahmed, 21 Dec): the button is
                    // not gated on a recovery copy existing, because the person who needs it cannot arrange one.
                    // The recovery screen says what it needs and what to do when a copy is missing.
                    if (onForgotPin != null) {
                        Spacer(Modifier.height(8.dp))
                        RfButton(
                            VaultChrome.tr("نسيت الرقم السري؟"),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onForgotPin
                        )
                    }
                }
            }
        } else {
            // One definition, two places: the bar's button and the empty card's own action below. Adding a document
            // is the moment the vault needs an account — the encrypted backup goes to the person's Drive, so a
            // document saved without signing in would have nowhere to go. The ask is here and not at launch, so
            // nobody who never opens the vault sees it.
            val onAddDocument: () -> Unit = {
                if (!adding && drive != null && services.auth.user == null) {
                    error = ""
                    driveMsg = VaultChrome.tr("سجّل دخول بجوجل الأول عشان مستنداتك تتحفظ مشفّرة في درايفك.")
                    onSignIn?.invoke()
                } else {
                    adding = !adding
                    if (!adding) { editId = ""; editHasLegacyImages = false; title = ""; expiry = ""; images = emptyList() }
                    error = ""
                }
            }
            // A home shortcut follows the same PIN, sign-in and add path as the in-vault button.
            androidx.compose.runtime.LaunchedEffect(pendingAdd) {
                if (pendingAdd) {
                    pendingAdd = false
                    if (!adding) onAddDocument()
                }
            }
            RfCard {
                SectionTitle(VaultChrome.tr("الخزنة المحلية"))
                // A zero here prints an Arabic-Indic zero, which is a dot, and a dot at that size reads as a bullet
                // rather than as a number. The empty state below already says the vault is empty.
                MutedText(
                    if (shownDocs.isEmpty()) VaultChrome.tr("مفيش مستندات")
                    else VaultChrome.tr(VaultChrome.tr("{count} مستند على الجهاز"), mapOf("count" to eg.rafeeq.app.core.ArabicDigits.of(shownDocs.size)))
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RfButton(if (adding) VaultChrome.tr("إلغاء") else VaultChrome.tr("إضافة مستند"), onClick = onAddDocument)
                    RfButton(VaultChrome.tr("قفل الآن"), onClick = {
                        unlocked = false
                        key = null
                        viewDoc = null
                        confirmDelete = ""
                        driveRestoreArmedAt = 0L
                        driveWipeArmedAt = 0L
                        backupPin = ""
                        backupJson = ""
                        backupName = ""
                        importing = false
                        editId = ""
                        title = ""
                        expiry = ""
                        images = emptyList()
                        adding = false
                        pin = ""
                        error = ""
                    })
                }
            }

            Spacer(Modifier.height(FusionTokens.gap))
            RfCard {
                SectionTitle(VaultChrome.tr("استرجاع الخزنة بحساب جوجل"))
                MutedText(
                    VaultChrome.tr("لو فعّلت الاسترجاع ونسيت الرقم السري، تسجيل الدخول بنفس حساب جوجل هيفتح الخزنة. ده معناه إن الخزنة ما بقتش محمية بالرقم السري لوحده: أي حد يقدر يدخل حساب جوجل بتاعك ويوصل لملف الخزنة يقدر يفتح مستنداتك. لو ما فعّلتوش، نسيان الرقم السري معناه إن المستندات مش هتتفتح تاني، ومفيش إعادة تعيين.")
                )
                Spacer(Modifier.height(6.dp))
                // Where the key goes, beside the button that sends it (main, 25 Dec). The card above states the
                // risk; this states the fact the person is agreeing to: an encrypted copy of the vault key is
                // written to their account settings, and nothing leaves the device until they turn it on.
                MutedText(
                    VaultChrome.tr("لما تفعّل الاسترجاع، نسخة مشفّرة من مفتاح الخزنة بتتحفظ في إعدادات حسابك على السيرفر عشان تقدر تفتحها من تليفون تاني. من غير ما تفعّله، الحساب لوحده مش بيفتح الخزنة.")
                )
                Spacer(Modifier.height(8.dp))
                if (recoveryOptIn) {
                    MutedText(VaultChrome.tr("الاسترجاع مفعّل بحساب جوجل."))
                    Spacer(Modifier.height(8.dp))
                    RfButton(VaultChrome.tr("أوقف الاسترجاع"), onClick = {
                        VaultRecoveryFlow.setOptIn(services.store, false)
                        recoveryOptIn = false
                    })
                } else {
                    if (services.auth.user == null) {
                        MutedText(VaultChrome.tr("سجّل دخول بالحساب صاحب الخزنة الأول."))
                        Spacer(Modifier.height(8.dp))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RfButton(
                            VaultChrome.tr("فعّل الاسترجاع"),
                            enabled = services.auth.user != null && key != null,
                            onClick = {
                                val activeKey = key
                                if (activeKey != null) {
                                    VaultRecoveryFlow.setOptIn(services.store, true)
                                    VaultRecoveryFlow.enroll(services.store, activeKey, services.auth.user?.uid)
                                    recoveryOptIn = VaultRecoveryFlow.isOptIn(services.store)
                                }
                            }
                        )
                        RfButton(VaultChrome.tr("خليها بالرقم السري بس"), onClick = {
                            VaultRecoveryFlow.setOptIn(services.store, false)
                            recoveryOptIn = false
                        })
                    }
                }
            }

            if (adding) {
                Spacer(Modifier.height(FusionTokens.gap))
                RfCard(modifier = Modifier.bringIntoViewRequester(formRequester)) {
                    SectionTitle(if (editId.isEmpty()) VaultChrome.tr("مستند جديد") else VaultChrome.tr("تعديل المستند"))
                    // The legacy category control is a select (Vault.jsx:617). Rendered inline rather than as a
                    // popup: Paparazzi captures the popup as an empty rectangle, so the options are in the layout.
                    RfButton(VaultChrome.tr(cat), onClick = { catOpen = !catOpen })
                    if (catOpen) {
                        for (c in VAULT_CATS) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget).clickable {
                                    cat = c
                                    catOpen = false
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (c == cat) "✓ " + VaultChrome.tr(c) else VaultChrome.tr(c),
                                    fontSize = RafeeqType.body,
                                    fontWeight = if (c == cat) FontWeight.Bold else FontWeight.Normal,
                                    color = if (c == cat) onAccent() else onInk()
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(if (cat == "أوراق أخرى") VaultChrome.tr("اسم المستند (إجباري)") else VaultChrome.tr("اسم المستند"), fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors(placeholder = LocalRafeeq.current.onCardText.copy(alpha = 0.75f)))
                    Spacer(Modifier.height(8.dp))
                    MutedText(VaultChrome.tr("تاريخ الانتهاء للتذكير (اختياري):"))
                    OutlinedTextField(
                        value = expiry,
                        onValueChange = { expiry = WorshipDateFormat.maskDmy(it) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(VaultChrome.tr("يوم/شهر/سنة"), fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors(placeholder = LocalRafeeq.current.onCardText.copy(alpha = 0.75f)))
                    Spacer(Modifier.height(8.dp))
                    RfButton(
                        if (images.isEmpty()) VaultChrome.tr(VaultChrome.tr("رفع صور المستند (صورة أو أكثر)")) else VaultChrome.tr(VaultChrome.tr("ضيف صورة تانية (اتحدد {count})"), mapOf("count" to images.size)),
                        onClick = {
                            scope.launch {
                                val picked = try { picker.pick() } catch (e: Exception) { emptyList() }
                                if (picked.isEmpty()) error = VaultChrome.tr("ما اتضافتش صور.") else { // cancel and unreadable both return empty; never blame the photos
                                    images = images + picked
                                    error = ""
                                }
                            }
                        }
                    )
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = LocalRafeeq.current.failure)
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton(VaultChrome.tr("حفظ في الخزنة"), onClick = {
                        val name = title.trim()
                        if (images.isEmpty() && !editHasLegacyImages) {
                            error = VaultChrome.tr("أضف صورة واحدة على الأقل")
                        } else if (expiry.isNotBlank() && WorshipDateFormat.dmyToIso(expiry).isBlank()) {
                            error = VaultChrome.tr("اكتب تاريخ الانتهاء بالشكل ده: يوم/شهر/سنة، أو سيبه فاضي.")
                        } else if (cat == "أوراق أخرى" && name.isEmpty()) {
                            error = VaultChrome.tr("اكتب اسم المستند (إجباري عند اختيار أوراق أخرى)")
                        } else {
                            try {
                                val active = key
                                if (active == null) {
                                    error = VaultChrome.tr("عيّن رقم سري للخزنة عشان الصور تتحفظ مشفّرة")
                                } else {
                                    synchronized(eg.rafeeq.app.sync.VaultSync) {
                                        // Refuse to edit a half-rekeyed vault or a deleted/replaced row.
                                        if (eg.rafeeq.app.sync.VaultSync.hasPendingJournal(services.store))
                                            throw VaultDocumentsUnreadableException()
                                        val activeMeta = lock.meta() ?: throw IllegalStateException("Vault lock missing")
                                        if (!VaultCrypto.checkKey(active, activeMeta))
                                            throw IllegalStateException("Vault changed; reopen it")
                                        val original = if (editId.isEmpty()) linkedMapOf<String, Any?>(
                                            "id" to ("doc_" + nowMs().toString(36)), "createdAt" to nowMs()
                                        ) else {
                                            val stored = docs.list().firstOrNull { Json.string(it["id"]) == editId }
                                                ?: throw IllegalStateException("Document no longer exists")
                                            VaultCrypto.unsealDoc(active, stored)
                                        }
                                        val plain = VaultCrypto.editedDoc(
                                            original, cat, name, WorshipDateFormat.dmyToIso(expiry).ifBlank { null }, images
                                        )
                                        docs.put(VaultCrypto.sealDoc(active, plain))
                                        // A month, a week and the day before the expiry (29 Dec): the reminder names the
                                        // document's kind only, never its title, since it shows on a locked screen.
                                        eg.rafeeq.app.vault.VaultExpiryReminders.arm(
                                            services.store, services.notifier, Json.string(plain["id"]).orEmpty(),
                                            VaultChrome.tr(cat), WorshipDateFormat.dmyToIso(expiry).ifBlank { null },
                                        )
                                    }
                                    refreshRows()
                                    adding = false
                                    editId = ""
                                    editHasLegacyImages = false
                                    title = ""
                                    expiry = ""
                                    images = emptyList()
                                    error = ""
                                }
                            } catch (_: VaultDocumentsUnreadableException) {
                                rows = emptyList()
                                docsUnreadable = true
                            } catch (e: Exception) {
                                error = VaultChrome.tr("تعذر الحفظ على الجهاز.")
                            }
                        }
                    })
                }
            }

            if (drive != null) {
                Spacer(Modifier.height(FusionTokens.gap))
                RfCard {
                    SectionTitle(VaultChrome.tr("النسخة في درايفك"))
                    val at = eg.rafeeq.app.vault.drive.VaultDriveBackup.lastBackupAt(services.store)
                    val count = eg.rafeeq.app.vault.drive.VaultDriveBackup.lastBackupDocs(services.store)
                    MutedText(
                        if (at == null)
                            VaultChrome.tr(VaultChrome.tr("لسه مفيش نسخة في درايفك. النسخة بتتخزن مشفّرة في مجلد «{folder}» جوه حساب جوجل بتاعك. ومحدش يقدر يقراها غيرك — لا إحنا ولا جوجل."), mapOf("folder" to eg.rafeeq.app.vault.drive.VaultDriveBackup.FOLDER_NAME))
                        else if (count != null)
                            VaultChrome.tr(VaultChrome.tr("آخر نسخة في درايفك: {at} · {count} مستند. مشفّرة بنفس القفل، والرقم السري مش بيسيب الجهاز."), mapOf("at" to at, "count" to count))
                        else
                            VaultChrome.tr(VaultChrome.tr("آخر نسخة في درايفك: {at}. مشفّرة بنفس القفل، والرقم السري مش بيسيب الجهاز."), mapOf("at" to at))
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RfButton(if (driveBusy) VaultChrome.tr("بنشتغل…") else VaultChrome.tr("نسخة احتياطية على درايف"), {
                            if (driveBusy) return@RfButton
                            scope.launch { driveBackup(drive) }
                        }, enabled = !driveBusy)
                        if (unsealedDocs > 0) {
                            // The step the message names: seal the readable rows with the key in hand, then back
                            // up. One tap, and the reason it was needed stops being true.
                            RfButton(VaultChrome.tr("أمّن البيانات"), {
                                if (driveBusy) return@RfButton
                                val active = key
                                if (active == null) {
                                    driveMsg = VaultChrome.tr("مقدرناش نأمّن البيانات. اقفل الخزنة وافتحها برقمك السري وجرّب تاني.")
                                } else {
                                    scope.launch {
                                        driveBusy = true
                                        val sealed = eg.rafeeq.app.vault.VaultSeal.unsealed(services.store, docs, active)
                                        driveBusy = false
                                        refreshRows()
                                        if (sealed == 0) {
                                            driveMsg = VaultChrome.tr("مقدرناش نأمّن البيانات. اقفل الخزنة وافتحها برقمك السري وجرّب تاني.")
                                        } else {
                                            driveBackup(drive)
                                        }
                                    }
                                }
                            }, enabled = !driveBusy)
                        }
                        if (damagedDocs > 0) {
                            // Two steps out, in order: a copy on the device first, then the row no key can
                            // fix goes, so the Drive copy can work again. Neither happens on its own.
                            RfButton(VaultChrome.tr("صدّر نسخة على جهازك"), {
                                if (driveBusy) return@RfButton
                                scope.launch {
                                    driveBusy = true
                                    val exported = exportToDevice()
                                    driveBusy = false
                                    driveMsg = if (exported) {
                                        VaultChrome.tr("النسخة اتجهزت على جهازك. امسح الصف التالف بعد كده لو عايز نسخة درايف تشتغل.")
                                    } else {
                                        VaultChrome.tr("تعذر تجهيز النسخة. جرّب تاني.")
                                    }
                                }
                            }, enabled = !driveBusy)
                            RfButton(VaultChrome.tr("امسح الصف التالف"), {
                                if (driveBusy) return@RfButton
                                if (nowMs() - damageArmedAt > 20000L) {
                                    damageArmedAt = nowMs()
                                    driveMsg = VaultChrome.tr("الصف التالف مش هيتقري ولا هيتصلح. امسحه بعد ما تصدّر نسخة على جهازك. دوس «امسح الصف التالف» تاني لو متأكد.")
                                    return@RfButton
                                }
                                damageArmedAt = 0L
                                scope.launch {
                                    driveBusy = true
                                    val dropped = eg.rafeeq.app.sync.VaultSync.dropDamaged(services.store, docs)
                                    driveBusy = false
                                    refreshRows()
                                    if (dropped == 0) {
                                        driveMsg = VaultChrome.tr("ما اتغيرش حاجة. جرّب تاني بعد ما تقفل الخزنة وتفتحها.")
                                    } else {
                                        driveBackup(drive)
                                    }
                                }
                            }, enabled = !driveBusy)
                        }
                        if (driveWipeArmedAt != 0L) {
                            // The only path that erases a file the app could not open. Offered only after the
                            // restore said the local vault is unreadable and the Drive copy is fine, and only
                            // while that answer is on screen.
                            RfButton(VaultChrome.tr("مسح الخزنة من الجهاز"), {
                                if (driveBusy) return@RfButton
                                if (nowMs() - driveWipeArmedAt > 20000L) {
                                    driveWipeArmedAt = 0L
                                    driveMsg = VaultChrome.tr("ضغط «مسح الخزنة من الجهاز» تاني لو لسه عايز تمسحها.")
                                    return@RfButton
                                }
                                driveWipeArmedAt = 0L
                                scope.launch {
                                    driveBusy = true
                                    val wiped = eg.rafeeq.app.vault.VaultRecovery.discardUnreadableVault(services.store, docs)
                                    if (wiped != eg.rafeeq.app.vault.VaultRecovery.Result.Wiped) {
                                        driveMsg = VaultChrome.tr("ملف الخزنة مش قابل للمسح. جرّب تاني أو راجع التخزين على الجهاز.")
                                        driveBusy = false
                                        return@launch
                                    }
                                    docsUnreadable = false
                                    refreshRows()
                                    driveMsg = when (val r = eg.rafeeq.app.vault.drive.VaultDriveBackup.restore(drive, services.store, docs)) {
                                        is eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.Done -> {
                                            meta = lock.meta(); refreshRows()
                                            VaultChrome.tr(VaultChrome.tr("اترجع {count} مستند من درايفك. افتح الخزنة برقمك السري."), mapOf("count" to r.docs))
                                        }
                                        eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.NoBackup -> VaultChrome.tr("مفيش نسخة في حسابك على درايف.")
                                        else -> VaultChrome.tr("ما قدرناش نقرا النسخة. جرّب تاني.")
                                    }
                                    driveBusy = false
                                }
                            }, enabled = !driveBusy)
                        }
                        RfButton(VaultChrome.tr("استرجاع من درايف"), {
                            if (driveBusy) return@RfButton
                            // Restore replaces this vault wholesale; with documents
                            // here it takes a second, informed tap, never one.
                            if (rows.isNotEmpty() && !restoreArmed()) {
                                driveRestoreArmedAt = nowMs()
                                driveMsg = VaultChrome.tr(VaultChrome.tr("الاسترجاع هيستبدل مستندات الخزنة الحالية ({count}) بنسخة درايف. اضغط «استرجاع من درايف» تاني للتأكيد."), mapOf("count" to rows.size))
                                return@RfButton
                            }
                            driveRestoreArmedAt = 0L
                            scope.launch {
                                driveBusy = true; driveMsg = ""
                                driveMsg = when (val r = eg.rafeeq.app.vault.drive.VaultDriveBackup.restore(drive, services.store, docs)) {
                                    is eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.Done -> {
                                        meta = lock.meta(); refreshRows()
                                        VaultChrome.tr(VaultChrome.tr("اترجع {count} مستند من درايفك. افتح الخزنة برقمك السري."), mapOf("count" to r.docs))
                                    }
                                    eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.NeedsSignIn -> {
                                        onSignIn?.invoke()
                                        VaultChrome.tr("لازم تسجل دخول بجوجل الأول عشان نوصل لنسختك.")
                                    }
                                    eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.NoBackup -> VaultChrome.tr("مفيش نسخة في حسابك على درايف.")
                                    eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.Failed -> VaultChrome.tr("ما قدرناش نقرا النسخة. جرّب تاني.")
                                    // Not "try again": the retry cannot work. What can work is dropping the file this
                                    // device cannot open and letting the Drive copy land - one more tap, which says so.
                                    eg.rafeeq.app.vault.drive.VaultDriveBackup.Restore.LocalUnreadable -> VaultChrome.tr("الخزنة على الجهاز مش مقروءة. النسخة اللي على درايف سليمة — امسح اللي على الجهاز واستعيد، وهترجع برقمك السري.")
                                }
                                driveBusy = false
                                if (driveMsg == VaultChrome.tr("الخزنة على الجهاز مش مقروءة. النسخة اللي على درايف سليمة — امسح اللي على الجهاز واستعيد، وهترجع برقمك السري.")) {
                                    driveWipeArmedAt = nowMs()
                                }
                            }
                        }, enabled = !driveBusy)
                    }
                    if (driveMsg.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        // The sentence that stands between the person and a deleted row is not a side note (review,
                        // 29 Dec 2026): «دوس «امسح الصف التالف» تانى لو متأكد» was drawn with MutedText, the same
                        // weight as «تم النسخ». While an arm is live the message is a warning, and the words are
                        // unchanged - only how loudly they are said.
                        if (damageArmedAt != 0L || driveWipeArmedAt != 0L) RfAmberNote(driveMsg) else MutedText(driveMsg)
                    }
                }
            }

            Spacer(Modifier.height(FusionTokens.gap))
            RfCard {
                SectionTitle(VaultChrome.tr("النسخة الاحتياطية"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Vault.jsx:595 - the label follows whether a lock exists.
                    RfButton(if (meta != null) VaultChrome.tr("نسخة احتياطية مشفّرة") else VaultChrome.tr("نسخة احتياطية محلية"), onClick = {
                        scope.launch { exportToDevice() }
                    })
                    RfButton(VaultChrome.tr("استيراد نسخة"), onClick = {
                        scope.launch {
                            val picked = try { backupIo.pick() } catch (e: Exception) { null }
                            if (picked != null) {
                                backupName = picked.first
                                backupJson = picked.second
                                notice = ""
                            }
                        }
                    })
                }
                if (backupName.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    MutedText(VaultChrome.tr(VaultChrome.tr("النسخة: {name}. الاستيراد متاح لخزنة فاضية بس. اقفل صفحات رفيق القديمة المفتوحة قبل الاستيراد. هنراجع الملف كله قبل حفظ أي مستند، ومش هنرفعه على أي سيرفر."), mapOf("name" to backupName)))
                    Spacer(Modifier.height(8.dp))
                    MutedText(VaultChrome.tr("لو النسخة مشفرة، اكتب رقمها السري الأصلي هنا على جهازك. النسخة غير المشفرة لا تحتاج رقمًا، ولو خزنتك مقفولة بالفعل هتحتفظ بقفلها الحالي. النسخة المشفرة بتستخدم قفل النسخة الأصلي."))
                    Spacer(Modifier.height(8.dp))
                    MutedText(VaultChrome.tr("الرقم السري الأصلي للنسخة المشفرة"))
                    OutlinedTextField(
                        value = backupPin,
                        onValueChange = { backupPin = it.filter { ch -> ch.isDigit() }.take(12) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(VaultChrome.tr("الرقم السري"), fontSize = RafeeqType.body) },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), colors = eg.rafeeq.app.ui.kit.rfFieldColors(placeholder = LocalRafeeq.current.onCardText.copy(alpha = 0.75f)))
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RfButton(if (importing) VaultChrome.tr("جارٍ التحقق والاستيراد…") else VaultChrome.tr("تحقق واستورد النسخة"), enabled = !importing, onClick = {
                            // The check behind a sealed backup derives its key with PBKDF2 at 310k
                            // rounds (VaultRestore -> VaultCrypto.openVault). It ran inside the click, so a
                            // slow phone froze for seconds and «جارٍ التحقق والاستيراد…» never painted — the
                            // button read as dead. The check runs on a worker; every state write stays here.
                            scope.launch {
                            importing = true
                            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            VaultRestore.validateVaultBackup(
                                Json.parse(backupJson),
                                isPro = proNow,
                                fileBytes = backupJson.toByteArray(Charsets.UTF_8).size.toLong(),
                                pin = backupPin
                            )
                            }
                            if (!result.ok) {
                                if (result.limitExceeded && !proNow) { proWall = true; notice = "" }
                                else { proWall = false; notice = result.error ?: VaultChrome.tr("تعذر استيراد النسخة.") }
                            } else if (rows.isNotEmpty()) {
                                notice = VaultChrome.tr("الاستيراد لخزنة فارغة فقط.")
                            } else {
                                // validateVaultBackup hands back plain documents;
                                // they are sealed again before storage, with the
                                // backup's own key or this vault's current key,
                                // exactly as the web import does. Storing them
                                // plain would leave readable documents behind a
                                // lock. A failure mid-import rolls back to the
                                // empty vault and the lock that was here.
                                val sealKey = result.key ?: key
                                val previousMeta = meta
                                try {
                                    val stored = if (sealKey != null) result.docs.map { VaultCrypto.sealDoc(sealKey, it) } else result.docs
                                    for (doc in stored) docs.put(doc)
                                    result.meta?.let { lock.saveMeta(it) }
                                    refreshRows()
                                    meta = lock.meta()
                                    if (result.key != null) key = result.key
                                    backupName = ""
                                    backupJson = ""
                                    backupPin = ""
                                    proWall = false
                                    notice = VaultChrome.tr("تم استيراد كل مستندات النسخة على الجهاز.")
                                } catch (_: VaultDocumentsUnreadableException) {
                                    rows = emptyList()
                                    docsUnreadable = true
                                    notice = VaultChrome.tr("ملف مستندات الخزنة مش قابل للقراءة، فالاستيراد ما اتنفذش ومفيش حاجة اتكتبت فوق الملف.")
                                } catch (e: Exception) {
                                    try {
                                        docs.clear()
                                        if (previousMeta != null) lock.saveMeta(previousMeta) else lock.removeMeta()
                                        refreshRows()
                                        meta = lock.meta()
                                        notice = VaultChrome.tr("تعذر إتمام الاستيراد، ومفيش مستند اتحفظ. احتفظ بالملف وجرّب تاني.")
                                    } catch (_: Exception) {
                                        notice = VaultChrome.tr("الاستيراد مكملش. احتفظ بالملف وراجع الخزنة قبل أي محاولة تانية.")
                                    }
                                }
                            }
                            importing = false
                            }
                        })
                        RfButton(VaultChrome.tr("إلغاء الاستيراد"), onClick = {
                            backupName = ""
                            backupJson = ""
                            backupPin = ""
                            notice = ""
                        })
                    }
                }
                if (notice.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(notice, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = onAccent())
                }
                if (proWall) {
                    Spacer(Modifier.height(FusionTokens.gap))
                    eg.rafeeq.app.pro.ui.ProWall(
                        services,
                        VaultChrome.tr("استيراد نسخة أكبر"),
                        VaultChrome.tr("النسخة اللي في الملف فيها مستندات أكتر من حدود الباقة. Pro بتفتح خزنة أكبر."),
                    )
                }
            }

            val open = viewDoc
            if (open != null) {
                Spacer(Modifier.height(FusionTokens.gap))
                RfCard(modifier = Modifier.bringIntoViewRequester(viewerRequester)) {
                    // The legacy viewer panel (Vault.jsx, aria-label «عرض المستند»).
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(VaultChrome.tr("عرض المستند"))
                        RfButton(VaultChrome.tr("إغلاق"), onClick = { viewDoc = null })
                    }
                    Text(
                        (open["title"] as? String)?.ifBlank { null } ?: VaultChrome.tr((open["cat"] as? String).orEmpty()),
                        fontSize = RafeeqType.body,
                        fontWeight = FontWeight.Bold,
                        color = onInk()
                    )
                    MutedText(VaultChrome.tr((open["cat"] as? String).orEmpty()))
                    val openExpiry = (open["expiry"] as? String)?.let { WorshipDateFormat.isoToDmy(it) }
                    if (!openExpiry.isNullOrBlank()) MutedText(VaultChrome.tr(VaultChrome.tr("تاريخ الانتهاء: {date}"), mapOf("date" to openExpiry)))
                    Spacer(Modifier.height(8.dp))
                    val pages = VaultCrypto.documentImages(open)
                    // Decoding a page is a base64 decode plus a bitmap decode: off the main thread, like the
                    // unseal above (review item 23).
                    val pageBitmaps by produceState(emptyList<ImageBitmap?>(), pages) {
                        value = withContext(Dispatchers.Default) { pages.map { dataUrlBitmap(it) } }
                    }
                    for ((pageIndex, page) in pages.withIndex()) {
                        val bitmap = pageBitmaps.getOrNull(pageIndex)
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            )
                        } else {
                            MutedText(VaultChrome.tr("تعذر عرض الصفحة"))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton(VaultChrome.tr("طباعة / حفظ كـ PDF"), onClick = {
                        scope.launch {
                            // Building the PDF was on Main too; the page decode and the PDF bytes are heavy.
                            val base64 = withContext(Dispatchers.Default) {
                                val bitmaps = pages.mapNotNull { dataUrlBitmap(it)?.asAndroidBitmap() }
                                VaultPdf.base64Pdf(bitmaps)
                            }
                            val name = VaultPdf.fileName(open["title"] as? String, services.clock().toString().take(10))
                            // No invented success wording: the share sheet is the feedback. Only the legacy error line is shown.
                            notice = if (base64 != null && pdfIo.share(name, base64)) "" else VaultChrome.tr("تعذر تصدير PDF")
                        }
                    })
                }
            }

            Spacer(Modifier.height(FusionTokens.gap))
            if (shownDocs.isEmpty()) {
                // Vault.jsx:665 - one centred card, with no «مستنداتك» title above it.
                eg.rafeeq.app.ui.kit.RfCard {
                    Text(
                        VaultChrome.tr("الخزنة فاضية"),
                        fontSize = RafeeqType.body,
                        fontWeight = FontWeight.Bold,
                        color = onInk(),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    Text(
                        VaultChrome.tr(VaultChrome.tr("ابدأ بصورة بطاقتك أو أي ورقة مهمة: اضغط «إضافة مستند» واختار الصورة. المستند بيتحفظ على جهازك مشفّر بالرقم السري بتاع الخزنة.")),
                        fontSize = RafeeqType.caption,
                        color = onInk(),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)
                    )
                    // The empty card carries the action it describes (Ahmed, 22 Dec): «الخزنة فاضية» told the person
                    // what to do while the button that does it sat in the card above, so the sentence pointed
                    // elsewhere. Same wording, same behaviour, now where the eye already is.
                    RfButton(VaultChrome.tr("إضافة مستند"), modifier = Modifier.fillMaxWidth(), onClick = onAddDocument)
                }
            } else {
                RfCard {
                    SectionTitle(VaultChrome.tr("مستنداتك"))
                    for (row in shownDocs) {
                        val docTitle = (row["title"] as? String)?.ifBlank { null } ?: VaultChrome.tr((row["cat"] as? String).orEmpty())
                        val docCat = (row["cat"] as? String).orEmpty()
                        val count = VaultCrypto.documentImages(row).size
                        val expiryText = (row["expiry"] as? String)?.let { WorshipDateFormat.isoToDmy(it) }
                        Text(docTitle, fontSize = RafeeqType.body, fontWeight = FontWeight.SemiBold, color = onInk())
                        MutedText(VaultChrome.tr(VaultChrome.tr("{cat} · {count} صورة"), mapOf("cat" to VaultChrome.tr(docCat), "count" to count)) + if (!expiryText.isNullOrBlank()) VaultChrome.tr(VaultChrome.tr(" · بينتهي {date}"), mapOf("date" to expiryText)) else "")
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                VaultChrome.tr("عرض"),
                                fontSize = RafeeqType.caption,
                                fontWeight = FontWeight.Bold,
                                color = onAccent(),
                                modifier = Modifier.widthIn(min = FusionTokens.minTarget).heightIn(min = FusionTokens.minTarget).clickable { viewDoc = row }.padding(horizontal = 8.dp, vertical = 6.dp).wrapContentHeight(Alignment.CenterVertically)
                            )
                            if (VaultRowView.editable(row)) Text(
                                VaultChrome.tr("تعديل"),
                                fontSize = RafeeqType.caption,
                                fontWeight = FontWeight.Bold,
                                color = onAccent(),
                                modifier = Modifier.widthIn(min = FusionTokens.minTarget).heightIn(min = FusionTokens.minTarget).clickable {
                                    editId = (row["id"] as? String).orEmpty()
                                    editHasLegacyImages = listOf("front", "back").any { (row[it] as? String)?.isNotBlank() == true }
                                    cat = (row["cat"] as? String)?.takeIf { it in VAULT_CATS } ?: VAULT_CATS.last()
                                    title = (row["title"] as? String).orEmpty()
                                    expiry = (row["expiry"] as? String)?.let { WorshipDateFormat.isoToDmy(it) }.orEmpty()
                                    images = Json.asArray(row["images"]).orEmpty().mapNotNull { it as? String }
                                    adding = true; error = ""
                                }.padding(horizontal = 8.dp, vertical = 6.dp).wrapContentHeight(Alignment.CenterVertically)
                            )
                            val asking = confirmDelete == (row["id"] as? String)
                            MutedText(if (asking) VaultChrome.tr("حذف المستند من الجهاز؟ اضغط تاني للحذف") else VaultChrome.tr("حذف"), Modifier.widthIn(min = FusionTokens.minTarget).heightIn(min = FusionTokens.minTarget).clickable {
                                val id = row["id"] as? String
                                if (id != null) {
                                    if (confirmDelete == id) {
                                        try {
                                            synchronized(eg.rafeeq.app.sync.VaultSync) {
                                                if (eg.rafeeq.app.sync.VaultSync.hasPendingJournal(services.store))
                                                    throw VaultDocumentsUnreadableException()
                                                docs.delete(id)
                                                eg.rafeeq.app.vault.VaultExpiryReminders.cancel(services.store, services.notifier, id)
                                            }
                                            refreshRows()
                                        } catch (_: VaultDocumentsUnreadableException) {
                                            rows = emptyList()
                                            docsUnreadable = true
                                        }
                                        confirmDelete = ""
                                    } else confirmDelete = id
                                }
                            }.padding(horizontal = 8.dp, vertical = 6.dp).wrapContentHeight(Alignment.CenterVertically))
                            if (asking) MutedText(VaultChrome.tr("إلغاء"), Modifier.widthIn(min = FusionTokens.minTarget).heightIn(min = FusionTokens.minTarget).clickable { confirmDelete = "" }.padding(horizontal = 8.dp, vertical = 6.dp).wrapContentHeight(Alignment.CenterVertically))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
        // No bottom spacer: ScreenScaffold's bottom padding is the one
        // FAB clearance; stacking 96dp on it left a ~198dp void.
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

/** A stored page is a data:image/...;base64,... string. Decoding here keeps the viewer free of an image library.
 *  Bounded: a 6MB-compressed photo can still be 8000x6000 pixels, and a full
 *  decode of every page at once is an OOM crash, not a viewer. 2048px on the
 *  long edge stays legible for a document page. */
private fun dataUrlBitmap(dataUrl: String): ImageBitmap? {
    val comma = dataUrl.indexOf(',')
    if (comma < 0) return null
    return try {
        val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
        BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}
