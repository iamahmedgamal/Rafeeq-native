package eg.rafeeq.app.vault.ui

import androidx.compose.foundation.clickable
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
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
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.vault.MemoryVaultDocuments
import eg.rafeeq.app.vault.VaultAdopt
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultDocuments
import eg.rafeeq.app.vault.VaultLock
import eg.rafeeq.app.vault.VaultMigration
import eg.rafeeq.app.vault.VaultPdf
import eg.rafeeq.app.vault.VaultRestore
import eg.rafeeq.app.vault.VaultStoreState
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
@Composable
fun VaultScreen(
    services: AppServices,
    nav: Nav,
    docs: VaultDocuments = MemoryVaultDocuments(),
    picker: VaultImagePicker = NoVaultImagePicker,
    backupIo: VaultBackupIo = NoVaultBackupIo,
    pdfIo: VaultPdfIo = NoVaultPdfIo,
    /** Render seams: start directly in the unlocked vault, and with the add form open. */
    startUnlocked: Boolean = false,
    startAdding: Boolean = false,
    startCategoryOpen: Boolean = false,
    /** Render seam for the document viewer: the row it opens on. */
    startViewDoc: Map<String, Any?>? = null,
    /** Render seam: the wall open, for a screenshot of it. */
    startProWall: Boolean = false
) {
    // The live Pro answer: a Pro account raises the document limit on restore, and the build flag could never do it.
    val proNow = eg.rafeeq.app.ui.kit.rememberPro(services)
    val lock = remember { VaultLock(services.store) }
    val p = LocalRafeeq.current
    var meta by remember { mutableStateOf(lock.meta()) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(startUnlocked) }
    var key by remember { mutableStateOf<SecretKey?>(null) }
    var rows by remember { mutableStateOf(docs.list()) }
    // Read once per meta change. Only the adoption card uses it, and it is the one piece of evidence that a PIN
    // already exists over these documents.
    val legacy = remember(meta) { lock.legacyHash() }
    // The adoption card takes the PIN as it was typed under the old scheme: it may be shorter than the six digits a
    // new vault requires, and it is not filtered to digits here for the same reason.
    var adoptPin by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(startAdding) }
    var editId by remember { mutableStateOf("") }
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
    // The replace flow of the orphaned card: a backup picked there, held until the person confirms it by name.
    var replaceName by remember { mutableStateOf("") }
    var replaceJson by remember { mutableStateOf("") }
    var replacePin by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    // A backup over the plan is not a failed import: it is the one place where Pro is what is missing, so it gets the
    // account screen's own card instead of a red line.
    var proWall by remember { mutableStateOf(startProWall) }
    var viewDoc by remember { mutableStateOf<Map<String, Any?>?>(startViewDoc) }
    val scope = rememberCoroutineScope()

    fun nowMs(): Long = services.clock().toEpochMilli()

    // The store holds sealed rows; the list and the viewer need the plain fields, so unseal with the key in hand.
    val shownDocs = remember(rows, key) {
        val active = key
        if (active == null) rows else rows.map { row ->
            if (row["enc"] != null) runCatching { VaultCrypto.unsealDoc(active, row) }.getOrDefault(row) else row
        }
    }

    ScreenScaffold("الخزنة", nav) {
        if (!unlocked) {
            val current = meta
            val storeState = VaultMigration.state(current, legacy, rows)
            if (current == null && storeState == VaultStoreState.OrphanedSealed) {
                // Sealed rows and no meta. Nothing on this device can open them, and offering a new PIN would look
                // like a repair while leaving every document unreadable, so the card says what is true and offers
                // nothing. Deleting them is not offered either: if the lock data ever comes back, they are still
                // there.
                RfCard {
                    SectionTitle("الخزنة مقفولة ومفتاحها مش على الجهاز")
                    MutedText("المستندات دي مشفّرة، ومفتاحها كان متسجل مع بيانات القفل اللي مش موجودة على الجهاز ده.")
                    Spacer(Modifier.height(8.dp))
                    MutedText("مفيش رقم سري هيفتحها من هنا، وتعيين رقم جديد مش هيرجّعها. مش هنعمل كده عشان لو بيانات القفل رجعت تاني تبقى المستندات لسه مكانها.")
                    Spacer(Modifier.height(8.dp))
                    MutedText("الطريق الوحيد إنك ترجّع نسخة احتياطية.")
                    Spacer(Modifier.height(8.dp))
                    if (replaceName.isEmpty()) {
                        RfButton("استبدالها بنسخة احتياطية", onClick = {
                            scope.launch {
                                val picked = try { backupIo.pick() } catch (e: Exception) { null }
                                if (picked != null) {
                                    replaceName = picked.first
                                    replaceJson = picked.second
                                    replacePin = ""
                                    error = ""
                                }
                            }
                        })
                    } else {
                        // The one screen where a wrong tap is permanent, so it states the number, says the documents
                        // cannot be opened, and names the file. Nothing happens until the button under it.
                        MutedText("هتستبدل ${eg.rafeeq.app.core.ArabicDigits.of(rows.size)} مستند على الجهاز ده، ومفيش واحد فيهم بنقدر نفتحه من هنا.")
                        Spacer(Modifier.height(6.dp))
                        MutedText("النسخة اللي هترجعها: $replaceName")
                        Spacer(Modifier.height(6.dp))
                        MutedText("لو النسخة مشفّرة، اكتب رقمها السري هنا على جهازك.")
                        OutlinedTextField(
                            value = replacePin,
                            onValueChange = { replacePin = it.filter { ch -> ch.isDigit() }.take(12) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text("الرقم السري للنسخة", fontSize = 13.sp) }
                        )
                        Spacer(Modifier.height(8.dp))
                        RfButton("تأكيد الاستبدال", onClick = {
                            val result = VaultRestore.validateVaultBackup(
                                Json.parse(replaceJson),
                                isPro = proNow,
                                fileBytes = replaceJson.toByteArray(Charsets.UTF_8).size.toLong(),
                                pin = replacePin
                            )
                            if (!result.ok) {
                                error = result.error ?: "تعذر استيراد النسخة."
                            } else {
                                val backupKey = result.key
                                docs.replaceAll(
                                    if (backupKey == null) result.docs
                                    else result.docs.map { VaultCrypto.sealDoc(backupKey, it) }
                                )
                                result.meta?.let { lock.saveMeta(it) }
                                rows = docs.list()
                                meta = lock.meta()
                                // An encrypted backup carries its own lock and the person has just typed its PIN,
                                // so they are in. An unencrypted one carries none, and the card that follows asks
                                // for a PIN over documents that are sitting in the clear.
                                if (backupKey != null) {
                                    key = backupKey
                                    unlocked = true
                                }
                                replaceName = ""
                                replaceJson = ""
                                replacePin = ""
                                error = ""
                            }
                        })
                        RfButton("إلغاء", onClick = {
                            replaceName = ""
                            replaceJson = ""
                            replacePin = ""
                            error = ""
                        })
                    }
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccent())
                    }
                }
            } else if (current == null && (storeState == VaultStoreState.LegacyLocked || storeState == VaultStoreState.UnlockedDocuments)) {
                val legacyLock = storeState == VaultStoreState.LegacyLocked
                RfCard {
                    SectionTitle(if (legacyLock) "خزنة قديمة محتاجة قفل جديد" else "مستندات من غير قفل")
                    MutedText(
                        if (legacyLock) "المستندات دي محفوظة على الجهاز بالطريقة القديمة، ورقمها السري متسجل كبصمة مش كرقم."
                        else "في ${eg.rafeeq.app.core.ArabicDigits.of(rows.size)} مستند على الجهاز من غير رقم سري، يعني مفتوحين لأي حد يفتح التطبيق."
                    )
                    Spacer(Modifier.height(8.dp))
                    MutedText(
                        if (legacyLock) "اكتب نفس الرقم السري القديم مرة واحدة، وهنأمّن المستندات بالطريقة الجديدة بنفس الرقم."
                        else "عيّن رقم سري وهنشفّرهم كلهم على الجهاز."
                    )
                    OutlinedTextField(
                        value = adoptPin,
                        onValueChange = {
                            adoptPin = if (legacyLock) it.take(64) else it.filter { ch -> ch.isDigit() }.take(12)
                            error = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(if (legacyLock) "الرقم السري القديم" else "6 أرقام على الأقل", fontSize = 13.sp) }
                    )
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccent())
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton(if (legacyLock) "أمّن الخزنة" else "عيّن الرقم وأمّن المستندات", onClick = {
                        val wait = lock.lockoutRemainingMs(nowMs())
                        if (wait > 0) {
                            error = "محاولات خاطئة كتير. استنى ${Math.ceil(wait / 1000.0).toInt()} ثانية وجرّب تاني."
                        } else if (!legacyLock && !Regex("^\\d{6,}$").matches(adoptPin)) {
                            error = "اختر رقم سري من 6 أرقام على الأقل"
                        } else when (val adopted = VaultMigration.adopt(adoptPin, lock, docs)) {
                            is VaultAdopt.Adopted -> {
                                key = adopted.key
                                meta = adopted.meta
                                rows = docs.list()
                                unlocked = true
                                adoptPin = ""
                                error = ""
                            }
                            VaultAdopt.WrongLegacyPin -> {
                                lock.saveAttempts(lock.attempts().fails + 1, nowMs())
                                error = "الرقم السري القديم مش مطابق للرقم المسجل على الجهاز."
                            }
                            VaultAdopt.AlreadyLocked -> {
                                meta = lock.meta()
                                error = "الخزنة اتقفلت بالفعل."
                            }
                            VaultAdopt.KeyMaterialMissing -> {
                                error = "الخزنة فيها مستندات مشفّرة من غير بيانات القفل، فمش هينفع نعيّن رقم جديد عليها."
                            }
                        }
                    })
                }
            } else if (current == null) {
                RfCard {
                    SectionTitle("أهلاً بيك في الخزنة المحلية")
                    MutedText("كل المستندات بتتحفظ محلياً جوه تليفونك ومش بتترفع على أي سيرفر.")
                    Spacer(Modifier.height(8.dp))
                    MutedText("عيّن رقم سري للخزنة")
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(12); error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("6 أرقام على الأقل", fontSize = 13.sp) }
                    )
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccent())
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton("فعّل القفل", onClick = {
                        if (!Regex("^\\d{6,}$").matches(pin)) {
                            error = "اختر رقم سري من 6 أرقام على الأقل"
                        } else {
                            try {
                                val created = VaultCrypto.createVaultMeta(pin)
                                lock.saveMeta(created.second)
                                lock.saveAttempts(0, 0)
                                meta = created.second
                                key = created.first
                                unlocked = true
                                pin = ""
                                error = ""
                            } catch (e: Exception) {
                                error = "تعذر تفعيل القفل"
                            }
                        }
                    })
                }
            } else {
                RfCard {
                    SectionTitle("افتح الخزنة")
                    MutedText("اكتب الرقم السري")
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(12); error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("الرقم السري", fontSize = 13.sp) }
                    )
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccent())
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton("فتح", onClick = {
                        val wait = lock.lockoutRemainingMs(nowMs())
                        if (wait > 0) {
                            error = "محاولات خاطئة كتير. استنى ${Math.ceil(wait / 1000.0).toInt()} ثانية وجرّب تاني."
                        } else {
                            when (val opened = VaultCrypto.open(pin, current)) {
                                is VaultCrypto.VaultOpen.Open -> {
                                    lock.saveAttempts(0, 0)
                                    key = opened.key
                                    unlocked = true
                                    pin = ""
                                    error = ""
                                    // An adoption interrupted between writing the meta and sealing the rows leaves a
                                    // locked vault with rows in the clear. Sealing them here is the repair, and it
                                    // writes nothing when there is nothing to seal.
                                    VaultMigration.sealPlainRows(opened.key, docs)
                                    rows = docs.list()
                                }
                                is VaultCrypto.VaultOpen.WrongPin -> {
                                    lock.saveAttempts(lock.attempts().fails + 1, nowMs())
                                    error = "الرقم السري غير صحيح"
                                }
                                is VaultCrypto.VaultOpen.Unreadable -> {
                                    // Not a wrong PIN, so it is not counted as an attempt and the copy never blames the
                                    // person's memory. Nothing here deletes anything, so the line says only that.
                                    lock.saveAttempts(0, 0)
                                    error = "الخزنة على الجهاز ده مش قابلة للفتح دلوقتي، والمشكلة في ملف الخزنة نفسه مش في الرقم السري. مفيش حاجة اتمسحت، وممكن ترجّع نسخة احتياطية من خيار الاسترجاع."
                                }
                            }
                        }
                    })
                }
            }
        } else {
            RfCard {
                SectionTitle("الخزنة المحلية")
                // A zero here prints an Arabic-Indic zero, which is a dot, and a dot at that size reads as a bullet
                // rather than as a number. The empty state below already says the vault is empty.
                MutedText(
                    if (shownDocs.isEmpty()) "مفيش مستندات"
                    else "${eg.rafeeq.app.core.ArabicDigits.of(shownDocs.size)} مستند على الجهاز"
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RfButton(if (adding) "إلغاء" else "إضافة مستند", onClick = {
                        adding = !adding
                        if (!adding) { editId = ""; title = ""; expiry = ""; images = emptyList() }
                        error = ""
                    })
                    RfButton("قفل الآن", onClick = {
                        unlocked = false
                        key = null
                        adding = false
                        pin = ""
                        error = ""
                    })
                }
            }

            if (adding) {
                Spacer(Modifier.height(10.dp))
                RfCard {
                    SectionTitle(if (editId.isEmpty()) "مستند جديد" else "تعديل المستند")
                    // The legacy category control is a select (Vault.jsx:617). Rendered inline rather than as a
                    // popup: Paparazzi captures the popup as an empty rectangle, so the options are in the layout.
                    RfButton(cat, onClick = { catOpen = !catOpen })
                    if (catOpen) {
                        for (c in VAULT_CATS) {
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    cat = c
                                    catOpen = false
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (c == cat) "✓ $c" else c,
                                    fontSize = 13.sp,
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
                        placeholder = { Text(if (cat == "أوراق أخرى") "اسم المستند (إجباري)" else "اسم المستند", fontSize = 13.sp) }
                    )
                    Spacer(Modifier.height(8.dp))
                    MutedText("تاريخ الانتهاء للتذكير (اختياري):")
                    OutlinedTextField(
                        value = expiry,
                        onValueChange = { expiry = WorshipDateFormat.maskDmy(it) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("يوم/شهر/سنة", fontSize = 13.sp) }
                    )
                    Spacer(Modifier.height(8.dp))
                    RfButton(
                        if (images.isEmpty()) "رفع صور المستند (صورة أو أكثر)" else "إضافة صورة أخرى (تم اختيار ${images.size})",
                        onClick = {
                            scope.launch {
                                val picked = try { picker.pick() } catch (e: Exception) { emptyList() }
                                if (picked.isEmpty()) error = "الصور المختارة ما اتقرتش." else {
                                    images = images + picked
                                    error = ""
                                }
                            }
                        }
                    )
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccent())
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton("حفظ في الخزنة", onClick = {
                        val name = title.trim()
                        if (images.isEmpty()) {
                            error = "أضف صورة واحدة على الأقل"
                        } else if (cat == "أوراق أخرى" && name.isEmpty()) {
                            error = "اكتب اسم المستند (إجباري عند اختيار أوراق أخرى)"
                        } else {
                            try {
                                val active = key
                                if (active == null) {
                                    error = "عيّن رقم سري للخزنة عشان الصور تتحفظ مشفّرة"
                                } else {
                                    val plain = linkedMapOf<String, Any?>(
                                        "id" to if (editId.isEmpty()) "doc_" + nowMs().toString(36) else editId,
                                        "createdAt" to nowMs(),
                                        "cat" to cat,
                                        "title" to name,
                                        "expiry" to WorshipDateFormat.dmyToIso(expiry).ifBlank { null },
                                        "images" to images
                                    )
                                    docs.put(VaultCrypto.sealDoc(active, plain))
                                    rows = docs.list()
                                    adding = false
                                    editId = ""
                                    title = ""
                                    expiry = ""
                                    images = emptyList()
                                    error = ""
                                }
                            } catch (e: Exception) {
                                error = "تعذر الحفظ على الجهاز."
                            }
                        }
                    })
                }
            }

            Spacer(Modifier.height(10.dp))
            RfCard {
                SectionTitle("النسخة الاحتياطية")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Vault.jsx:595 - the label follows whether a lock exists.
                    RfButton(if (meta != null) "نسخة احتياطية مشفّرة" else "نسخة احتياطية محلية", onClick = {
                        scope.launch {
                            val payload = Json.write(
                                linkedMapOf<String, Any?>(
                                    "v" to 2,
                                    "exportedAt" to services.clock().toString(),
                                    "meta" to meta?.toMap(),
                                    "docs" to rows
                                )
                            )
                            val name = "rafeeq-vault-backup-" + services.clock().toString().take(10) + ".json"
                            notice = if (backupIo.export(name, payload)) "تم تجهيز النسخة" else "تعذر تجهيز النسخة"
                        }
                    })
                    RfButton("استيراد نسخة", onClick = {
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
                    MutedText("النسخة: $backupName. الاستيراد لخزنة فارغة فقط. اقفل صفحات رفيق القديمة المفتوحة قبل الاستيراد. الملف هيتراجع بالكامل قبل حفظ أي مستند، ومش بيتبعت لأي سيرفر.")
                    Spacer(Modifier.height(6.dp))
                    MutedText("لو النسخة مشفرة، اكتب رقمها السري الأصلي هنا على جهازك. النسخة غير المشفرة لا تحتاج رقمًا، ولو خزنتك مقفولة بالفعل هتحتفظ بقفلها الحالي. النسخة المشفرة بتستخدم قفل النسخة الأصلي.")
                    Spacer(Modifier.height(6.dp))
                    MutedText("الرقم السري الأصلي للنسخة المشفرة")
                    OutlinedTextField(
                        value = backupPin,
                        onValueChange = { backupPin = it.filter { ch -> ch.isDigit() }.take(12) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("الرقم السري", fontSize = 13.sp) }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RfButton(if (importing) "جاري التحقق والاستيراد…" else "تحقق واستورد النسخة", enabled = !importing, onClick = {
                            importing = true
                            val result = VaultRestore.validateVaultBackup(
                                Json.parse(backupJson),
                                isPro = proNow,
                                fileBytes = backupJson.toByteArray(Charsets.UTF_8).size.toLong(),
                                pin = backupPin
                            )
                            if (!result.ok) {
                                if (result.limitExceeded && !proNow) { proWall = true; notice = "" }
                                else { proWall = false; notice = result.error ?: "تعذر استيراد النسخة." }
                            } else if (rows.isNotEmpty()) {
                                notice = "الاستيراد لخزنة فارغة فقط."
                            } else {
                                // What a restore hands back is always in the clear, encrypted backup or not:
                                // validateVaultBackup unseals it. Storing it as it comes would leave an encrypted
                                // backup's documents readable on disk, so they go in sealed - under the backup's own
                                // key when it had one, under the vault's key when it did not.
                                val active = result.key ?: key
                                if (active == null) {
                                    notice = "الخزنة مش مفتوحة، فمش هنستورد ملف من غير ما نقدر نأمّنه."
                                } else {
                                    for (doc in result.docs) docs.put(doc)
                                    result.meta?.let { lock.saveMeta(it) }
                                    VaultMigration.sealPlainRows(active, docs)
                                    rows = docs.list()
                                    meta = lock.meta()
                                    backupName = ""
                                    backupJson = ""
                                    backupPin = ""
                                    proWall = false
                                    notice = "تم استيراد كل مستندات النسخة على الجهاز."
                                }
                            }
                            importing = false
                        })
                        RfButton("إلغاء الاستيراد", onClick = {
                            backupName = ""
                            backupJson = ""
                            backupPin = ""
                            notice = ""
                        })
                    }
                }
                if (notice.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(notice, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccent())
                }
                if (proWall) {
                    Spacer(Modifier.height(10.dp))
                    eg.rafeeq.app.pro.ui.ProWall(
                        services,
                        "استيراد نسخة أكبر",
                        "النسخة اللي في الملف فيها مستندات أكتر من حدود الباقة. برو بتفتح خزنة أكبر.",
                    )
                }
            }

            val open = viewDoc
            if (open != null) {
                Spacer(Modifier.height(10.dp))
                RfCard {
                    // The legacy viewer panel (Vault.jsx, aria-label «عرض المستند»).
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("عرض المستند")
                        RfButton("إغلاق", onClick = { viewDoc = null })
                    }
                    Text(
                        (open["title"] as? String)?.ifBlank { null } ?: (open["cat"] as? String).orEmpty(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = onInk()
                    )
                    MutedText((open["cat"] as? String).orEmpty())
                    val openExpiry = (open["expiry"] as? String)?.let { WorshipDateFormat.isoToDmy(it) }
                    if (!openExpiry.isNullOrBlank()) MutedText("تاريخ الانتهاء: $openExpiry")
                    Spacer(Modifier.height(8.dp))
                    val pages = Json.asArray(open["images"]).orEmpty().mapNotNull { it as? String }
                    for (page in pages) {
                        val bitmap = dataUrlBitmap(page)
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            )
                        } else {
                            MutedText("تعذر عرض الصفحة")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton("طباعة / حفظ كـ PDF", onClick = {
                        scope.launch {
                            val bitmaps = pages.mapNotNull { dataUrlBitmap(it)?.asAndroidBitmap() }
                            val base64 = VaultPdf.base64Pdf(bitmaps)
                            val name = VaultPdf.fileName(open["title"] as? String, services.clock().toString().take(10))
                            // No invented success wording: the share sheet is the feedback. Only the legacy error line is shown.
                            notice = if (base64 != null && pdfIo.share(name, base64)) "" else "تعذر تصدير PDF"
                        }
                    })
                }
            }

            Spacer(Modifier.height(10.dp))
            if (shownDocs.isEmpty()) {
                // Vault.jsx:665 - one centred card, with no «مستنداتك» title above it.
                RfCard {
                    Text(
                        "الخزنة فاضية. اضغط \"إضافة مستند\" لحفظ بطاقتك أو أوراقك على جهازك بأمان.",
                        fontSize = 12.sp,
                        color = onInk(),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                }
            } else {
                RfCard {
                    SectionTitle("مستنداتك")
                    for (row in shownDocs) {
                        val docTitle = (row["title"] as? String)?.ifBlank { null } ?: (row["cat"] as? String).orEmpty()
                        val docCat = (row["cat"] as? String).orEmpty()
                        val count = Json.asArray(row["images"])?.size ?: 0
                        val expiryText = (row["expiry"] as? String)?.let { WorshipDateFormat.isoToDmy(it) }
                        Text(docTitle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = onInk())
                        MutedText("$docCat · $count صورة" + if (!expiryText.isNullOrBlank()) " · ينتهي $expiryText" else "")
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "عرض",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = onAccent(),
                                modifier = Modifier.clickable { viewDoc = row }
                            )
                            val asking = confirmDelete == (row["id"] as? String)
                            MutedText(if (asking) "حذف المستند من الجهاز؟" else "حذف", Modifier.clickable {
                                val id = row["id"] as? String
                                if (id != null) {
                                    if (confirmDelete == id) {
                                        docs.delete(id)
                                        rows = docs.list()
                                        confirmDelete = ""
                                    } else confirmDelete = id
                                }
                            })
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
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

/** A stored page is a data:image/...;base64,... string. Decoding here keeps the viewer free of an image library. */
private fun dataUrlBitmap(dataUrl: String): ImageBitmap? {
    val comma = dataUrl.indexOf(',')
    if (comma < 0) return null
    return try {
        val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}
