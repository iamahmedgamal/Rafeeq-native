package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.i18n.ProTravelChrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.BuildConfig
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.pro.DefaultProConfigSource
import eg.rafeeq.app.pro.FirestoreProConfigSource
import eg.rafeeq.app.pro.ManualPayRoute
import eg.rafeeq.app.pro.ManualPaymentRequest
import eg.rafeeq.app.pro.ManualPaymentRules
import eg.rafeeq.app.pro.ManualPlan
import eg.rafeeq.app.pro.ManualPro
import eg.rafeeq.app.pro.ManualProConfig
import eg.rafeeq.app.pro.ProConfigSource
import eg.rafeeq.app.pro.ScreenshotPick
import eg.rafeeq.app.support.DeviceMetaReader
import eg.rafeeq.app.support.FirestoreTicketSource
import eg.rafeeq.app.support.LocalTicket
import eg.rafeeq.app.support.LocalTicketSource
import eg.rafeeq.app.support.TicketLoad
import eg.rafeeq.app.support.TicketRules
import eg.rafeeq.app.support.TicketSource
import kotlinx.coroutines.launch

/**
 * One manual Pro request, wherever it is made: the account card and the walls in the family, vault and theme screens
 * all write through this, so a request lands in the same place with the same fields however the person got there.
 *
 * Nothing here grants Pro. It writes a request the owner reads in the dashboard, and the app reads the activation back
 * through [eg.rafeeq.app.core.Entitlements].
 */
class ProRequest(
    val config: ManualProConfig?,
    val busy: Boolean,
    val result: String,
    val sent: Boolean,
    /** Ask the dashboard for the plans and links, once. */
    val load: () -> Unit,
    val openUrl: (String) -> Unit,
    val submit: (ManualPlan, ManualPayRoute, ScreenshotPick.Ok) -> Unit,
)

@Composable
fun rememberProRequest(services: AppServices): ProRequest {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val opener = eg.rafeeq.app.core.rememberUrlOpener()

    // Firestore when the app has a Firebase config (google-services.json may be absent on a machine that is not
    // building for Play); otherwise the code defaults, which carry his three prices and no links.
    val configSource: ProConfigSource = remember {
        try {
            if (com.google.firebase.FirebaseApp.getApps(ctx).isNotEmpty()) {
                FirestoreProConfigSource(
                    com.google.firebase.firestore.FirebaseFirestore.getInstance(), services.store
                ) { services.clock().toEpochMilli() }
            } else DefaultProConfigSource
        } catch (e: Exception) { DefaultProConfigSource }
    }
    // The same source the support portal writes through, so a request lands where the owner already looks.
    val tickets: TicketSource? = remember {
        try {
            if (com.google.firebase.FirebaseApp.getApps(ctx).isNotEmpty()) {
                FirestoreTicketSource(
                    com.google.firebase.firestore.FirebaseFirestore.getInstance(),
                    com.google.firebase.auth.FirebaseAuth.getInstance()
                )
            } else null
        } catch (e: Exception) { null }
    }

    var config by remember { mutableStateOf<ManualProConfig?>(null) }
    var asked by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // Synchronous double-submit guard (busy state alone races a double tap).
    val submitGuard = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var result by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }

    val load: () -> Unit = {
        if (!asked) {
            asked = true
            scope.launch {
                config = try { configSource.load() }
                    catch (e: kotlinx.coroutines.CancellationException) { asked = false; throw e }
                    catch (e: Exception) { asked = false; ManualPro.defaults() }
            }
        }
    }

    val submit: (ManualPlan, ManualPayRoute, ScreenshotPick.Ok) -> Unit = submit@{ plan, route, shot ->
        if (busy || !submitGuard.compareAndSet(false, true)) return@submit // one request per submit, not one per double-tap
        // The size is checked here as well as in the picker, before anything is written: an image that will not fit
        // is refused, never cut down, because half a data URL is a corrupt image that arrives looking like proof.
        val why = ManualPaymentRules.validate(plan, route, shot.dataUrl)
        val uid = services.auth.user?.uid
        if (why != null) {
            result = why
            submitGuard.set(false)
            return@submit
        }
        if (uid.isNullOrBlank()) {
            // Nothing to attach the request to: say it instead of writing a ticket no one can tie to an account.
            result = ProTravelChrome.tr(ManualPro.SIGNED_OUT)
            submitGuard.set(false)
            return@submit
        }
        busy = true
        result = ""
        val u = services.auth.user
        scope.launch {
          try {
            val latest = try {
                configSource.refreshPrices(requireNotNull(config))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) {
                result = ProTravelChrome.tr("تعذّر تأكيد السعر. راجع الاتصال وجرّب تاني.")
                return@launch
            }
            if (latest.plan(plan.id) != plan || latest.route(route.id) != route) {
                config = latest
                result = ProTravelChrome.tr("الأسعار اتغيرت. راجع الباقة والإيصال قبل الإرسال.")
                return@launch
            }
            val now = services.clock().toEpochMilli()
            val req = ManualPaymentRequest(
                // The request records what the person was SHOWN: dollars on PayPal, pounds on InstaPay. It used to
                // record plan.amount/plan.currency always, so the screen said $2 and the receipt said 34.99 EGP
                // (main, 21 Dec).
                planId = plan.id, planLabel = plan.label,
                amount = if (route.id.contains("paypal", true) && plan.amountUsd > 0) plan.amountUsd else plan.amount,
                currency = if (route.id.contains("paypal", true) && plan.amountUsd > 0) "USD" else plan.currency,
                methodId = route.id, methodLabel = route.label,
                paidAtMs = now, screenshotDataUrl = shot.dataUrl,
                screenshotSha256 = shot.digest, screenshotBytes = shot.bytes,
                uid = uid, email = u?.email.orEmpty(), name = u?.name.orEmpty(),
                submittedAtMs = now
            )
            val meta = DeviceMetaReader.read(ctx, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toString())
            val ticket = LocalTicket(
                // Millis alone collided on a fast resubmit and overwrote the first request.
                id = "pro-" + now + "-" + kotlin.random.Random.nextInt(100000, 1000000),
                kind = ManualPro.KIND,
                name = u?.name.orEmpty(),
                email = TicketRules.normaliseEmail(u?.email.orEmpty()),
                text = req.ticketText(),
                tsMs = now, updatedMs = now,
                metaJson = meta.toJson().toString(),
                paymentJson = req.toJson().toString()
            )
            val source = tickets ?: LocalTicketSource(services.store)
            val outcome = try { source.create(ticket, uid, meta) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { null }
            when {
                outcome is TicketLoad.Loaded && source.sends -> { sent = true; result = "" }
                // Saved but not sent: the same honest line the support form uses.
                outcome is TicketLoad.Loaded -> result = TicketRules.LOCAL_NOTE
                else -> result = ProTravelChrome.tr(ManualPro.SEND_FAILED)
            }
          } finally {
            busy = false
            submitGuard.set(false)
          }
        }
    }

    return ProRequest(
        config = config, busy = busy, result = result, sent = sent,
        load = load, openUrl = { opener.open(it) }, submit = submit,
    )
}
