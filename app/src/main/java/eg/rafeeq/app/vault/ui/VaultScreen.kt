package eg.rafeeq.app.vault.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.vault.MemoryVaultDocuments
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultDocuments
import eg.rafeeq.app.vault.VaultLock

/**
 * Lane E: الخزنة المحلية. Lock setup and unlock, on top of the parity-tested crypto.
 * The document list, the scan/add flow and backup import come next; this screen never claims them.
 */
@Composable
fun VaultScreen(services: AppServices, nav: Nav, docs: VaultDocuments = MemoryVaultDocuments()) {
    val lock = remember { VaultLock(services.store) }
    val p = LocalRafeeq.current
    var meta by remember { mutableStateOf(lock.meta()) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(docs.list()) }

    fun nowMs(): Long = services.clock().toEpochMilli()

    ScreenScaffold("الخزنة", nav) {
        if (!unlocked) {
            val current = meta
            if (current == null) {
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
                        Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.brand)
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
                        Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.brand)
                    }
                    Spacer(Modifier.height(8.dp))
                    RfButton("فتح", onClick = {
                        val wait = lock.lockoutRemainingMs(nowMs())
                        if (wait > 0) {
                            error = "محاولات خاطئة كتير. استنى ${Math.ceil(wait / 1000.0).toInt()} ثانية وجرّب تاني."
                        } else {
                            val key = VaultCrypto.openVault(pin, current)
                            if (key == null) {
                                lock.saveAttempts(lock.attempts().fails + 1, nowMs())
                                error = "الرقم السري غير صحيح"
                            } else {
                                lock.saveAttempts(0, 0)
                                unlocked = true
                                pin = ""
                                error = ""
                                rows = docs.list()
                            }
                        }
                    })
                }
            }
        } else {
            RfCard {
                SectionTitle("مستنداتك")
                if (rows.isEmpty()) {
                    EmptyState("لسه مفيش مستندات", "إضافة المستندات والتصوير جاي في الشاشة الجاية.")
                } else {
                    for (row in rows) {
                        Text(
                            (row["title"] as? String)?.ifBlank { null } ?: (row["cat"] as? String).orEmpty(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.ink
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            RfCard {
                SectionTitle("القفل")
                MutedText("القفل بيحمي مستنداتك برقم سري. البصمة بتحتاج ربط من إعدادات الجهاز.")
                Spacer(Modifier.height(8.dp))
                RfButton("اقفل الخزنة", onClick = {
                    unlocked = false
                    pin = ""
                    error = ""
                })
            }
        }
    }
}
