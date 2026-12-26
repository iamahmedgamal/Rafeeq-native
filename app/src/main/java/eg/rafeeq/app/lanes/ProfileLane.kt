package eg.rafeeq.app.lanes

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.profile.*
import eg.rafeeq.app.pro.billing.EntitlementStore
import eg.rafeeq.app.pro.billing.PlayBillingGateway
import eg.rafeeq.app.pro.billing.ServerSubscription
import eg.rafeeq.app.pro.ui.ProPaywallScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.tasks.await
import eg.rafeeq.app.i18n.LanesChrome
import eg.rafeeq.app.profile.ProfileSaveErrors

/**
 * Lane H. Profile page with its sheets, over the real settings and the real
 * saved notification choices. Wired here: Google sign-in/out, edit-profile
 * save, adhan choice + audio preview, test notification, support portal,
 * Pro (Play billing or the manual route), and the deletion-request queue.
 */
object ProfileLane : LaneEntry {
    override val tabId = "profile"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val s = services.settings
        var prefs by remember { mutableStateOf(NotifPrefsStore.get(services.store)) }
        val policy = remember(prefs) { NotifPrefsStore.advicePolicy(services.store) }
        val remote = remember(prefs) { NotifPrefsStore.remoteAudioConfig(services.store) }
        // State, not a one-time read: the card has to flip the moment a sign-in lands.
        var au by remember { mutableStateOf(services.auth.user) }
        var gBusy by rememberSaveable { mutableStateOf(false) }
        var gErr by rememberSaveable { mutableStateOf("") }
        // Set when a sign-out found changes the account never received; the screen then offers "leave anyway".
        var signOutWarn by rememberSaveable { mutableStateOf(false) }
        // The account header shows the community profile — avatar, frame, background, name — not just the
        // sign-in. Without this read the sheet saved an appearance the header never showed: it kept av_1 and
        // the default frame whatever the member picked, because ProfileUser was built from the auth alone.
        val ctxForProfile = androidx.compose.ui.platform.LocalContext.current
        val communityRepo = remember {
            try {
                if (com.google.firebase.FirebaseApp.getApps(ctxForProfile).isNotEmpty()) {
                    eg.rafeeq.app.community.FirestoreCommunityRepository(
                        com.google.firebase.firestore.FirebaseFirestore.getInstance(),
                        com.google.firebase.auth.FirebaseAuth.getInstance()
                    )
                } else eg.rafeeq.app.community.NoBackendCommunityRepository
            } catch (e: Exception) { eg.rafeeq.app.community.NoBackendCommunityRepository }
        }
        var profileDoc by remember(au?.uid) { mutableStateOf<Map<String, Any?>?>(null) }
        var profileRefresh by remember { mutableStateOf(0) }
        // Re-read on sign-in change and after a successful save, so the header shows what was just saved.
        androidx.compose.runtime.LaunchedEffect(au?.uid, profileRefresh) {
            val uid = au?.uid
            val loaded = if (uid == null) null else try {
                communityRepo.loadProfile(uid).profile
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            // A stored profile code is not enough when a short code collided: validate its registration belongs to this UID.
            val code = ProfileLogic.registeredReferralCode(loaded?.get("referralCode") as? String)
            val registered = if (code.isBlank() || uid == null) false else try {
                val registration = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("referralCodes").document(code)
                    .get(com.google.firebase.firestore.Source.SERVER).await()
                registration.exists() && registration.getString("uid") == uid
            } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
            if (services.auth.user?.uid == uid) profileDoc =
                if (registered) loaded else loaded?.minus("referralCode")
        }
        val user = au?.let { ProfileLogic.userFromProfile(it.email ?: "", it.uid, it.name, profileDoc) }
        var notifMsg by rememberSaveable { mutableStateOf("") }
        // What a confirmed deletion request actually did. Null until one is confirmed.
        var delOutcome by remember { mutableStateOf<DeleteOutcome?>(null) }
        var delState by remember { mutableStateOf("") }
        var delScheduled by remember { mutableStateOf("") }
        var delCancelMsg by remember { mutableStateOf("") }
        // One writer for the whole alarm window: NotifReplan rebuilds the prayer and the advice alarms together.
        // Forced, because a setting the user just changed can leave the plan looking identical to the last one.
        val reschedule: (android.content.Context, AppServices, NotifPrefs) -> Unit = { c, svc, p ->
            eg.rafeeq.app.notif.NotifReplan.run(c, svc.store, p, svc.clock().toEpochMilli(), force = true)
        }
        // What the notification settings can honestly say about the alarms themselves, in one line.
        val ctxForAlarms = androidx.compose.ui.platform.LocalContext.current
        val alarmNote = remember(prefs) {
            when {
                !eg.rafeeq.app.core.ExactAlarms.granted(ctxForAlarms) ->
                    LanesChrome.tr("التنبيهات بتوصل قريبة من الوقت مش في وقته بالظبط. اضغط هنا واسمح بالتنبيهات الدقيقة.")
                eg.rafeeq.app.notif.ScheduleState.read(services.store) == eg.rafeeq.app.notif.ScheduleState.S.DISABLED_BY_USER ->
                    LanesChrome.tr("التنبيهات متوقفة لأنك قافل الصلوات الخمس بنفسك. شغّل أي صلاة من فوق وهيترجعوا.")
                eg.rafeeq.app.notif.ScheduleState.read(services.store) == eg.rafeeq.app.notif.ScheduleState.S.NO_FUTURE ->
                    LanesChrome.tr("مفيش مواقيت جاية محفوظة على الجهاز، فالتنبيهات مش متظبطة. افتح الرئيسية وحدّث المواقيت.")
                eg.rafeeq.app.notif.ScheduleState.read(services.store) == eg.rafeeq.app.notif.ScheduleState.S.NO_DAYS ->
                    LanesChrome.tr("المواقيت مش محفوظة على الجهاز، فالتنبيهات مش متظبطة. افتح الرئيسية وحدّث المواقيت.")
                else -> ""
            }
        }
        val exactGranted = remember { eg.rafeeq.app.core.ExactAlarms.granted(ctxForAlarms) }
        var previewPlaying by rememberSaveable { mutableStateOf(false) }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val sounds = remember { eg.rafeeq.app.notif.SoundPreviews(ctx) }
        val notifActions = remember { eg.rafeeq.app.notif.AndroidNotifActions(ctx, { prefs }, sounds, { previewPlaying = it }, { notifMsg = it }) }
        // The recorded-adhan choice lives under its own key (rfq_adhan_sound_v1) — the one notification setting
        // that travels to the account. The picker offers the full catalogue; a recording downloads on pick.
        var adhanChoice by remember { mutableStateOf(AdhanSounds.loadChoice(services.store)) }
        var adhanPreviewId by rememberSaveable { mutableStateOf<String?>(null) }
        val adhanScope = rememberCoroutineScope()
        // A row is offered only when its recording can actually play: AdhanAudioStore.isAvailable is the one
        // rule for that - bundled in res/raw, or already downloaded to the device. There is no unconditional
        // `true` anywhere on this path any more; a row that shows up here is a row that can sound.
        // Recomputed on every entry to the screen: the scheduling pass runs on open and every six hours, so
        // the line has to reflect this session, not the one before it.
        val adhanStatus = remember(ctx) { eg.rafeeq.app.notif.AdhanScheduleStatus.line(ctx) }
        val rawExists: (String) -> Boolean = remember(ctx) {
            { rawName: String -> eg.rafeeq.app.notif.AdhanAudioStore.isAvailable(ctx, rawName) }
        }
        // Android 13+ needs the runtime notification permission before the test notification can post.
        val askNotif = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) notifActions.testNotification()
        }
        val gatedActions = remember(notifActions) {
            object : NotifActions by notifActions {
                override fun testNotification() {
                    val needs = android.os.Build.VERSION.SDK_INT >= 33 &&
                        ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (needs) askNotif.launch("android.permission.POST_NOTIFICATIONS") else notifActions.testNotification()
                }
                // One sound at a time: starting a recorded preview stops the voice announcement, and starting
                // the voice announcement clears the recorded row's «إيقاف» — otherwise a row would claim to be
                // playing after its sound was stopped by the other preview.
                override fun previewAdhanSound(id: String) {
                    previewPlaying = false
                    val sound = AdhanSounds.soundById(id) ?: return
                    adhanPreviewId = id
                    adhanScope.launch {
                        val ready = eg.rafeeq.app.notif.AdhanAudioStore.ensure(ctx, sound.rawName)
                        if (adhanPreviewId != id) return@launch
                        if (!ready || !sounds.recorded(sound.rawName) { adhanPreviewId = null }) {
                            adhanPreviewId = null
                            if (!ready) notifMsg = LanesChrome.tr("تعذر تنزيل صوت الأذان. تأكد من الإنترنت وجرّب تاني.")
                        }
                    }
                }
                override fun stopAdhanSound() {
                    sounds.stop()
                    adhanPreviewId = null
                }
                override fun previewAdhan() { adhanPreviewId = null; notifActions.previewAdhan() }
                override fun stopAdhan() { adhanPreviewId = null; notifActions.stopAdhan() }
            }
        }
        var proOpen by rememberSaveable { mutableStateOf(false) }
        // Pro comes from the account, not from a build flag: the owner activates an account from the dashboard and
        // this reads that back. The answer is false until the first read lands, which is the same as "not checked
        // yet" and never a wrong yes.
        val proNow = eg.rafeeq.app.ui.kit.rememberPro(services)
        // The manual flow: prices and payment links the dashboard owns, and one request written through the same
        // ticket source the support portal uses. One implementation, shared with the Pro walls on the other screens.
        val proReq = eg.rafeeq.app.pro.ui.rememberProRequest(services)
        LaunchedEffect(proOpen) { if (proOpen) proReq.load() }
        // 1.7 support portal. ProfileScreen's «تواصل معانا» row only appears when a handler is passed, and until
        // now none was: the row was invisible rather than broken.
        var supportOpen by rememberSaveable { mutableStateOf(false) }
        var editBusy by rememberSaveable { mutableStateOf(false) }
        var editMsg by rememberSaveable { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        val urlOpener = eg.rafeeq.app.core.rememberUrlOpener()
        LaunchedEffect(au?.uid) {
            if (au == null) { delState = ""; return@LaunchedEffect }
            // One implementation of the account-deletion calls, shared with its test (main, 20 Dec): the lane
            // used to hand-write three copies of this, so a fix landed in one and was missed in the others.
            val req = eg.rafeeq.app.profile.AccountDeletionRequest.status(
                token = { services.auth.idToken() },
                http = { path, body, headers -> try { services.http.postJson(path, body, headers) } catch (e: Exception) { null } },
            )
            delState = req?.optString("state") ?: ""
            delScheduled = req?.optString("scheduledFor")?.take(10) ?: ""
        }
        val finishSignOut: suspend () -> Unit = {
            // The result is read, not dropped (21 Dec, Muse): a failed sign-out used to be reported as done.
            val closed = services.auth.signOut()
            au = services.auth.user
            signOutWarn = false
            if (eg.rafeeq.app.core.SignOutWipe.wipesAfterClose(closed, au?.uid)) {
                // Wipe only after the account actually closed; a failed logout must preserve the local copy.
                eg.rafeeq.app.core.SessionWipe.signOut(services.store)
                gErr = ""
            } else {
                gErr = LanesChrome.tr("الجلسة ما اتقفلتش. اقفل التطبيق وافتحه وجرّب تاني.")
            }
        }
        val profileActions = object : ProfileActions {
            override fun openUrl(url: String) { urlOpener.open(url) }
            override fun refreshReferral() { profileRefresh += 1 }
            override fun copy(text: String) {
                if (services.auth.user?.uid != user?.uid || text != user?.referralCode || text.isBlank()) return
                val clipboard = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Rafeeq", text))
            }
            override fun share(text: String, url: String) {
                if (services.auth.user?.uid != user?.uid || user?.referralCode.isNullOrBlank()) return
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, "$text\n$url")
                }
                try {
                    ctx.startActivity(android.content.Intent.createChooser(intent, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) { /* a device without a share target has no external fallback */ }
            }
            override suspend fun claimReferral(code: String): String? {
                val uid = user?.uid ?: return eg.rafeeq.app.i18n.HomeProfileChrome.tr("تعذر تأكيد كود الدعوة. جرّب تاني.")
                val fallback = eg.rafeeq.app.i18n.HomeProfileChrome.tr("تعذر تأكيد كود الدعوة. جرّب تاني.")
                if (services.auth.user?.uid != uid || ProfileLogic.claimReferralCode(code) != code) return fallback
                return try {
                    val token = services.auth.idToken()?.takeIf { it.isNotBlank() } ?: return fallback
                    if (services.auth.user?.uid != uid) return fallback
                    val result = services.http.postJson("/api/community", org.json.JSONObject().put("action", "claim_referral").put("code", code), mapOf("Authorization" to "Bearer $token"))
                    if (services.auth.user?.uid != uid) return fallback
                    if (result?.optBoolean("ok") == true) null else {
                        profileRefresh += 1
                        eg.rafeeq.app.i18n.HomeProfileChrome.tr(result?.optString("error")?.takeIf { it.isNotBlank() } ?: fallback)
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { fallback }
            }
            // Google sign-in: the picker hands back an ID token, the auth state trades it for a session. Backing out
            // of the picker says nothing; a refusal says so in one line under the button.
            override fun signInWithGoogle() {
                if (gBusy) return
                scope.launch {
                    gBusy = true; gErr = ""
                    val token = services.googlePicker.idToken()
                    if (token != null) {
                        if (services.auth.signInWithGoogle(token)) {
                            au = services.auth.user
                            // The account record the dashboard reads. Signing in from the phone used to leave
                            // users/{uid} with nothing but updatedAt and familyMembers, so the people list had
                            // rows with no email, no name and no provider.
                            val signedIn = services.auth.user
                            if (signedIn != null) {
                                val meta = eg.rafeeq.app.support.DeviceMetaReader.read(
                                    ctxForAlarms, eg.rafeeq.app.BuildConfig.VERSION_NAME,
                                    eg.rafeeq.app.BuildConfig.VERSION_CODE.toString()
                                )
                                eg.rafeeq.app.core.UserDoc.record(
                                    com.google.firebase.firestore.FirebaseFirestore.getInstance(),
                                    signedIn,
                                    device = meta.device,
                                    appVersion = eg.rafeeq.app.BuildConfig.VERSION_NAME,
                                    appBuild = eg.rafeeq.app.BuildConfig.VERSION_CODE.toString(),
                                )
                            }
                        }
                        else gErr = LanesChrome.tr("الدخول بجوجل ما تمش. جرّب تاني.")
                    }
                    gBusy = false
                }
            }
            override fun signOut() {
                scope.launch {
                    // Up before out. Everything this phone holds is deleted by the wipe below, and once the session is
                    // gone the account's copy is out of reach - so a pass that did not finish would take the only copy
                    // with it. The pass runs first. What it finds decides between leaving straight away and one line
                    // that says what will be lost, with a second button for leaving anyway: signing out is the
                    // person's decision, never ours to refuse.
                    val engine = eg.rafeeq.app.sync.SyncBootstrap.current()
                    val answer = if (engine == null) {
                        eg.rafeeq.app.sync.SignOutGate.Answer.WARN
                    } else {
                        // Offline Firestore writes may wait for reconnect. After a bounded attempt, warn without
                        // wiping anything; the existing explicit leave-anyway action remains available.
                        val report = try {
                            withTimeoutOrNull(8_000L) {
                                withContext(Dispatchers.IO) { engine.syncNow() }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                        eg.rafeeq.app.sync.SignOutGate.answer(report)
                    }
                    if (answer == eg.rafeeq.app.sync.SignOutGate.Answer.WARN) {
                        signOutWarn = true
                        gErr = LanesChrome.tr("فيه تعديلات على الموبايل لسه ما اترفعتش لحسابك. لو خرجت دلوقتي هتتمسح.")
                        return@launch
                    }
                    finishSignOut()
                }
            }
            override fun signOutAnyway() {
                scope.launch { finishSignOut() }
            }
            override val signOutWarning: Boolean
                get() = signOutWarn
        }
        // Firestore when the app has a Firebase config (google-services.json is gitignored and may be absent on
        // a machine that is not building for Play); otherwise the device, which says plainly that it does not send.
        // Hoisted so the Pro request and the support portal write through the same source.
        val remoteTickets = remember {
            try {
                if (com.google.firebase.FirebaseApp.getApps(ctx).isNotEmpty()) {
                    eg.rafeeq.app.support.FirestoreTicketSource(
                        com.google.firebase.firestore.FirebaseFirestore.getInstance(),
                        com.google.firebase.auth.FirebaseAuth.getInstance()
                    )
                } else null
            } catch (e: Exception) { null }
        }
        if (route == "pro") {
            // Two channels, one button. The Play build sells through Play billing and nothing else - Google refuses
            // a digital sale that goes around it. The website build has no store to sell through, so the same
            // button opens the manual route the owner designed: InstaPay or PayPal, a transfer screenshot, and his
            // activation on the other side. Showing the store paywall there was a dead end that said the store was
            // unreachable, which is exactly what the website build did.
            if (eg.rafeeq.app.BuildConfig.PLAY_BUILD) {
                val proContext = androidx.compose.ui.platform.LocalContext.current
                val billingGateway = remember { PlayBillingGateway(proContext) }
                // The connection is closed with the screen (main, 24 Dec): a gateway left connected past its route
                // keeps a Play billing client bound to a screen that is gone.
                androidx.compose.runtime.DisposableEffect(billingGateway) {
                    onDispose { billingGateway.endConnection() }
                }
                // Verified, not acknowledged blind (main, 24 Dec, P0): this route used to hand the raw gateway to
                // the paywall, so a purchase was acknowledged on the device and the server never heard about it -
                // the buyer was charged, could not restore, and stayed Free everywhere. Every purchase and restore
                // now goes through POST /api/promo {action:"play_verify"} before it counts, exactly like the wall.
                val playVerifier = remember { eg.rafeeq.app.pro.billing.HttpPlayVerifier(services.http, services.auth) }
                val verifiedGateway = remember {
                    VerifiedBillingGateway(billingGateway, playVerifier) { services.auth.user?.uid }
                }
                val entitlementStore = remember {
                    EntitlementStore(verifiedGateway, serverSubscription = {
                        // Merge, not replace: server subscription (Firestore
                        // subscriptions/{uid} via services.entitlements) OR
                        // Play purchase grants Pro. Refresh each open.
                        val active = services.entitlements.refresh()
                        if (active) ServerSubscription(active = true, expiresAtMillis = null, manualGrant = true) else null
                    })
                }
                ProPaywallScreen(
                    verifiedGateway, entitlementStore,
                    onBack = { nav.back() },
                    signedIn = {
                        eg.rafeeq.app.pro.billing.ProBuyGate.signedIn(services.auth.user?.uid, services.auth.user?.email)
                    },
                    // The same value the Pro wall sends, so both purchase paths bind the purchase to the buyer
                    // (main, 23 Dec: the server compares it with the raw uid).
                    accountId = { services.auth.user?.uid },
                )
            } else {
                eg.rafeeq.app.pro.ui.ManualProScreen(proReq, onBack = { nav.back() })
            }
            return
        }
        if (supportOpen) {
            eg.rafeeq.app.support.SupportScreen(services, onBack = { supportOpen = false }, source = remoteTickets)
            return
        }
        ProfileHost(
            adhanStatus = adhanStatus,
            nav = nav,
            actions = profileActions,
            startSheet = route,
            user = user, themeMode = s.mode, onThemeMode = s::chooseMode, hapticLevel = s.haptic, onHaptic = s::chooseHaptic,
            appTheme = s.appTheme, onAppTheme = s::chooseAppTheme, isPro = proNow, lang = s.lang, onLang = s::chooseLang,
            prayersOn = prefs.prayers.values.count { it != "off" }, silentAdhan = prefs.adhanStyle == "silent",
            versionName = eg.rafeeq.app.BuildConfig.VERSION_NAME, buildNo = eg.rafeeq.app.BuildConfig.VERSION_CODE.toString(),
            notifPrefs = prefs, notifPolicy = policy, remoteAudio = remote,
            editInitial = user?.let { ProfileDraft(it.communityName.ifEmpty { it.displayName ?: "" }, it.username, it.avatarId, it.frameId, it.gender, it.nameColor, it.backgroundId) },
            editBusy = editBusy, editMessage = editMsg,
            ownedAvatars = user?.ownedAvatars ?: emptySet(), ownedFrames = user?.ownedFrames ?: emptySet(),
            grantedThemes = user?.grantedThemes ?: emptySet(),
            onSaveProfile = { d ->
                if (user != null && !editBusy) scope.launch {
                    editBusy = true; editMsg = ""
                    val tok = services.auth.idToken()
                    val body = org.json.JSONObject().put("action", "update_profile").put("displayName", d.displayName).put("username", d.username)
                        .put("avatarId", d.avatarId).put("frameId", d.frameId).put("backgroundId", d.backgroundId).put("gender", d.gender).put("nameColor", d.nameColor)
                    // A failed save says «تعذر الحفظ» like every other refusal; an exception here would close the
                    // profile screen on someone whose signal dropped mid-edit.
                    val r = try {
                        services.http.postJson("/api/community", body, if (tok != null) mapOf("Authorization" to "Bearer $tok") else emptyMap())
                    } catch (e: Exception) { null }
                    val ok = r?.optBoolean("ok") == true
                    editMsg = if (ok) eg.rafeeq.app.i18n.HomeProfileChrome.tr("اتحفظ ملفك واتحدّثت منشوراتك.") else ProfileSaveErrors.message(r?.optString("code"), r?.optInt("minUsernameLen", -1)?.takeIf { it > 0 })
                    if (ok) profileRefresh += 1
                    editBusy = false
                }
            },
            alarmNote = alarmNote,
            onFixAlarms = if (exactGranted) null else ({ eg.rafeeq.app.core.ExactAlarms.open(ctxForAlarms) }),
            deleteOutcome = delOutcome,
            onDismissDeleteOutcome = { delOutcome = null },
            // The confirm says «تأكيد طلب الحذف», a request rather than an instant delete: the
            // server queue records it for execution after 7 days, and the outcome reports
            // whether that registration actually landed.
            hasDriveBackup = eg.rafeeq.app.vault.drive.VaultDriveBackup.lastBackupAt(services.store) != null,
            onDeleteConfirmed = {
                scope.launch {
                    // Queue, not instant delete: recorded now, executed after 7 days, cancellable until then.
                    // Nothing is wiped or signed out here. No vaultDecision is sent: the encrypted backup lives in
                    // the person's own Drive, the server cannot reach it, and the app must not promise otherwise.
                    val r = eg.rafeeq.app.profile.AccountDeletionRequest.request(
                        token = { services.auth.idToken() },
                        http = { path, body, headers -> try { services.http.postJson(path, body, headers) } catch (e: Exception) { null } },
                    )
                    val sent = r?.optBoolean("ok") == true
                    if (sent) {
                        delState = r?.optJSONObject("request")?.optString("state") ?: "requested"
                        delScheduled = r?.optJSONObject("request")?.optString("scheduledFor")?.take(10) ?: ""
                    }
                    delOutcome = DeleteOutcome(0, requestSent = sent)
                }
            },
            onNotifChange = { prefs = it; NotifPrefsStore.save(services.store, it); reschedule(ctx, services, it) },
            adhanChoice = adhanChoice,
            // Saving the choice alone used to leave the old alarms in place until the next launch, boot, or
            // six-hourly replan: the recording only took effect days later. A choice change is a notification
            // setting change, so it rebuilds the window now, forced, like every other setting in this sheet.
            onAdhanChange = { choice ->
                // Save only after the recording (and the after-adhan dua) are on the
                // device, so a failed download never schedules a silent prayer or
                // replaces a working choice. Clearing back to the default is instant.
                val wanted = listOfNotNull(
                    AdhanSounds.soundById(choice.sound),
                    AdhanSounds.SOUNDS.firstOrNull { it.afterOnly },
                ) + choice.perPrayer.values.mapNotNull { AdhanSounds.soundById(it) }
                if (choice.sound == AdhanSounds.ADHAN_NONE && choice.perPrayer.isEmpty()) {
                    adhanChoice = choice; AdhanSounds.saveChoice(services.store, choice); reschedule(ctx, services, prefs)
                } else adhanScope.launch {
                    var ok = true
                    for (sound in wanted.distinctBy { it.id }) {
                        if (!eg.rafeeq.app.notif.AdhanAudioStore.ensure(ctx, sound.rawName)) ok = false
                    }
                    if (ok) {
                        adhanChoice = choice; AdhanSounds.saveChoice(services.store, choice); reschedule(ctx, services, prefs)
                    } else {
                        notifMsg = LanesChrome.tr("تعذر تنزيل صوت الأذان. تأكد من الإنترنت وجرّب تاني.")
                    }
                }
            },
            adhanPreviewId = adhanPreviewId, rawExists = rawExists,
            // App.jsx:549: the «أذونات التطبيق» row reopens the first-run screen
            onOpenPermissions = { nav.open("perms") },
            signInBusy = gBusy, signInError = gErr, rewardsLive = services.flags.rewardsLive,
            unreadSupport = eg.rafeeq.app.support.TicketStore.unreadCount(services.store),
            onOpenSupport = { supportOpen = true },
            onSubscribe = { nav.push("pro") },
            themeProWall = {
                eg.rafeeq.app.pro.ui.ProWall(services, LanesChrome.tr("ثيمات الألوان"), LanesChrome.tr("الثيمات الحصرية ضمن رفيق Pro."))
            },
            accountTools = {
                if (delState == "requested") {
                    eg.rafeeq.app.ui.kit.RfCard {
                        eg.rafeeq.app.ui.kit.SectionTitle(LanesChrome.tr("طلب حذف الحساب"))
                        eg.rafeeq.app.ui.kit.MutedText(LanesChrome.tr("طلبك مسجل وهيتنفذ يوم {date}. تقدر تلغيه لحد يوم التنفيذ.", mapOf("date" to delScheduled)))
                        eg.rafeeq.app.ui.kit.RfButtonSecondary(LanesChrome.tr("إلغاء طلب الحذف"), onClick = {
                            scope.launch {
                                delCancelMsg = ""
                                // A failed cancel must say so: silence here reads as success
                                // while the 7-day clock keeps running.
                                val cancelled = eg.rafeeq.app.profile.AccountDeletionRequest.cancel(
                                    token = { services.auth.idToken() },
                                    http = { path, body, headers -> try { services.http.postJson(path, body, headers) } catch (e: Exception) { null } },
                                )
                                if (cancelled) delState = "cancelled"
                                else delCancelMsg = LanesChrome.tr("تعذر إلغاء طلب الحذف. الطلب لسه مسجل وهيتنفذ في معاده لو ما اتلغاش. جرّب تاني أو الغيه من الموقع.")
                            }
                        })
                        if (delCancelMsg.isNotEmpty()) eg.rafeeq.app.ui.kit.MutedText(delCancelMsg)
                    }
                }
                eg.rafeeq.app.profile.UpdateCard(services)
                eg.rafeeq.app.sync.ui.SyncStatusCard()
                eg.rafeeq.app.pro.ui.ProBanner(isPro = proNow, loading = false, upsellEnabled = true, onClick = { nav.push("pro") })
                // The card sells through the same verified Play path as the wall (main, 24 Dec, P0). It was mounted
                // with NoPlayBilling, which is why a Play user read «الاشتراك مش مفتوح» on a build that sells it.
                val cardHost = eg.rafeeq.app.ui.theme.LocalHostActivity.current
                val cardContext = androidx.compose.ui.platform.LocalContext.current
                val cardGateway = remember { PlayBillingGateway(cardContext) }
                androidx.compose.runtime.DisposableEffect(cardGateway) { onDispose { cardGateway.endConnection() } }
                val cardBilling: eg.rafeeq.app.pro.PlayBilling = remember {
                    if (!eg.rafeeq.app.BuildConfig.PLAY_BUILD) eg.rafeeq.app.pro.NoPlayBilling
                    else eg.rafeeq.app.pro.ui.WallPlayBilling(
                        gateway = cardGateway,
                        verifier = eg.rafeeq.app.pro.billing.HttpPlayVerifier(services.http, services.auth),
                        accountId = { services.auth.user?.uid },
                        signedIn = {
                            eg.rafeeq.app.pro.billing.ProBuyGate.signedIn(services.auth.user?.uid, services.auth.user?.email)
                        },
                        activity = { eg.rafeeq.app.pro.ui.resolveHostActivity(cardHost, cardContext) },
                    )
                }
                eg.rafeeq.app.pro.ui.SubscriptionCard(
                    // The account's own answer, not a build flag: a Pro user was once handed null here and saw the
                    // «اشترك عبر جوجل بلاي» prompt. The expiry date is not known on this screen, and the card says
                    // the tier without inventing one.
                    status = if (proNow) eg.rafeeq.app.pro.SubscriptionStatus(
                        isPro = true, tier = "pro", daysRemaining = 0, isExpiringSoon = false,
                        startsAt = null, expiresAt = null, packageName = "رفيق Pro"
                    ) else null,
                    loading = false, viaFamily = false, startExpanded = proOpen,
                    // The store link is gone on purpose: it opened a listing that could not complete a purchase.
                    // What replaces it is the manual route the owner designed: InstaPay or PayPal at a link the
                    // dashboard owns, the transfer screenshot, and his activation on the other side.
                    //
                    // Not on the Play build. Google refuses a digital sale that does not go through Play billing,
                    // and offering the manual route inside the store build is the reason a review gets rejected,
                    // so the Play channel sells through Play and nothing else. The website APK keeps it.
                    manualAvailable = !eg.rafeeq.app.BuildConfig.PLAY_BUILD,
                    billing = cardBilling,
                    // Code redemption is not a sale: it runs in both builds, through the same
                    // server gates as the web. Without this the seam stayed NoPromoRedeemer and
                    // the code field never rendered in the native app at all.
                    promo = remember { eg.rafeeq.app.pro.HttpPromoRedeemer(services.http, services.auth) },
                    manualPro = {
                        if (!eg.rafeeq.app.BuildConfig.PLAY_BUILD) eg.rafeeq.app.pro.ui.ManualProBlock(
                            config = proReq.config, busy = proReq.busy, result = proReq.result, sent = proReq.sent,
                            onOpen = proReq.openUrl, onSubmit = proReq.submit,
                        )
                    },
                )
                // The rewards centre is hidden until rewards are live: it is a screen that cannot move a point.
                if (services.flags.rewardsLive) eg.rafeeq.app.pro.ui.RewardsCenter(
                    authorized = user != null,
                    api = remember { eg.rafeeq.app.pro.ui.HttpRewardsApi(services.http) { services.auth.idToken() } },
                    // Dashboard-published catalog (remote-config pack) as display-only
                    // fallback; server store stays authoritative for balance/redeem.
                    fallbackCatalog = remember {
                        eg.rafeeq.app.config.RemoteConfigStore.load(ctx).visibleCatalog().map {
                            eg.rafeeq.app.pro.ui.Reward(it.id, it.kind, it.target, it.title, it.titleEn, it.days, it.cost, it.minXp)
                        }
                    },
                )
            },
            notifActions = gatedActions, notifMessage = notifMsg, notifPreviewPlaying = previewPlaying,
        )
    }
}

/**
 * The paywall's gateway, with the server's answer in the path (main, 24 Dec, P0): a purchase is verified against
 * POST /api/promo {action:"play_verify"} before it is acknowledged, so the server knows the token, the buyer's Pro
 * survives a reinstall, and a refund has something to revoke. Acknowledging on the device alone charges the person
 * and tells nobody. Everything else is the same gateway, delegated.
 */
private class VerifiedBillingGateway(
    private val gateway: eg.rafeeq.app.pro.billing.PlayBillingGateway,
    private val verifier: eg.rafeeq.app.pro.billing.HttpPlayVerifier,
    private val accountId: () -> String?,
) : eg.rafeeq.app.pro.billing.BillingGateway by gateway {
    override suspend fun launchPurchase(
        activity: android.app.Activity,
        productId: String,
        obfuscatedAccountId: String?,
    ): eg.rafeeq.app.pro.billing.PurchaseOutcome {
        val outcome = gateway.launchPurchase(activity, productId, obfuscatedAccountId ?: accountId())
        if (outcome is eg.rafeeq.app.pro.billing.PurchaseOutcome.Success) {
            val verified = verifier.verify(outcome.purchase.purchaseToken, productId)
            // Server acknowledges through the Play Developer API; the client ack is only the fallback.
            if (verified.ackPending && !outcome.purchase.acknowledged) {
                runCatching { gateway.acknowledge(outcome.purchase.purchaseToken) }
            }
        }
        return outcome
    }
}
