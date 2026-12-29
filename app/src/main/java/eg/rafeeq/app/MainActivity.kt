package eg.rafeeq.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import eg.rafeeq.app.core.AndroidLocationProvider
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.AppHost
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.sync.SyncBootstrap
import eg.rafeeq.app.sync.SyncingKeyValueStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
class MainActivity : ComponentActivity() {
  // A nonce rides with the route (21 Dec, Muse): a second widget press for the same section set an equal
  // string, so nothing recomposed and the LaunchedEffect never re-fired.
  private val widgetRoute = androidx.compose.runtime.mutableStateOf<Pair<String?, Long>?>(null)
  // A dead account's wipe reads and deletes files, so it runs on Dispatchers.IO instead of whatever thread the token
  // refresh arrived on (main, 27 Dec). SupervisorJob, so a screen going away can never cancel the wipe: the account is
  // gone whatever this activity does next.
  private val deadAccountScope = kotlinx.coroutines.CoroutineScope(
    kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
  )
  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    widgetRoute.value = intent.getStringExtra("rafeeq_route") to System.nanoTime()
  }
  // A queue, not one field (21 Dec, Muse): a second location request overwrote the first deferred, so the
  // first await never came back. Any result now settles every waiter, since the system dialog is shared.
  private val pendingLocation = java.util.ArrayDeque<CompletableDeferred<Boolean>>()
  private var googlePicker: eg.rafeeq.app.core.AndroidGooglePicker? = null
  private val googleSignIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
    googlePicker?.deliver(r.data)
  }
  private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
    val granted = r.values.any { it }
    val waiters = synchronized(pendingLocation) { pendingLocation.toList().also { pendingLocation.clear() } }
    waiters.forEach { it.complete(granted) }
  }
  // The microphone prompt, asked from the expense screen's tap and nowhere else. Same queue shape as the others:
  // a second tap joins the prompt already on screen instead of opening a second one.
  private val pendingMic = java.util.ArrayDeque<CompletableDeferred<Boolean>>()
  private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    val waiters = synchronized(pendingMic) { pendingMic.toList().also { pendingMic.clear() } }
    waiters.forEach { it.complete(granted) }
  }
  private val pendingNotif = java.util.ArrayDeque<CompletableDeferred<Boolean>>()
  private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    val waiters = synchronized(pendingNotif) { pendingNotif.toList().also { pendingNotif.clear() } }
    waiters.forEach { it.complete(granted) }
  }
  override fun onCreate(b: Bundle?) {
    // The launch screen (plan 4.4): must run before super.onCreate so the splash owns the window from the first
    // frame, and it hands over to Theme.Rafeeq by itself (postSplashScreenTheme).
    installSplashScreen()
    super.onCreate(b)
    // Installed before the first screen exists, so a crash on the very first frame is still written down.
    eg.rafeeq.app.core.CrashReports.install(this)
    // The prayer channels used to be created only inside a scheduling pass, so an install whose plan came out empty
    // had no channels at all — and Android 8+ drops a notification whose channel does not exist without telling the
    // app anything. They exist before anything can post now; the call is idempotent and costs one pass per process.
    try { eg.rafeeq.app.notif.NotifChannels.ensureOnce(applicationContext) } catch (e: Exception) { }
    // The last subscription state this device read cleanly, so one garbled expiry cannot cost a paying
    // subscriber Pro (Ahmed, 24 Dec).
    eg.rafeeq.app.core.LastKnownEntitlement.init(applicationContext)
    val location = AndroidLocationProvider(applicationContext) {
      CompletableDeferred<Boolean>().also { d ->
        synchronized(pendingLocation) { pendingLocation.addLast(d) }
        askLocation.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
      }.await()
    }
    // The account picker exists only when the app has a Firebase config; without one the sign-in row hides itself.
    val picker: eg.rafeeq.app.core.GooglePicker = try {
      if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty() && eg.rafeeq.app.BuildConfig.WEB_CLIENT_ID.isNotBlank()) {
        val client = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(
          this,
          com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
            com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
          ).requestIdToken(eg.rafeeq.app.BuildConfig.WEB_CLIENT_ID).requestEmail().build()
        )
        eg.rafeeq.app.core.AndroidGooglePicker({ client.signInIntent }, { googleSignIn.launch(it) })
          .also { googlePicker = it }
      } else eg.rafeeq.app.core.NoGooglePicker
    } catch (e: Exception) { eg.rafeeq.app.core.NoGooglePicker }
    // The store every lane reads and writes goes through this wrapper, so a local write can
    // mark its sync document dirty without touching any lane (see SyncingKeyValueStore).
    val syncStore = SyncingKeyValueStore(PrefsStore(applicationContext))
    val services = AppServices(
      flags = eg.rafeeq.app.core.Flags(playBuild = eg.rafeeq.app.BuildConfig.PLAY_BUILD),
      googlePicker = picker,
      store = syncStore,
      // The live network seam: the same Pages deployment the web app talks to. Without it every backend call in the
      // app falls through to its offline branch, which is why the Ask Rafeeq sheet had no engine.
      http = eg.rafeeq.app.core.AndroidHttp(),
      // The real connectivity answer for the offline banner. Without this the
      // shell kept the AlwaysOnline default and the banner could never show.
      connectivity = eg.rafeeq.app.core.AndroidConnectivity(applicationContext),
      location = location,
      exportIo = eg.rafeeq.app.core.AndroidFileExportIo(applicationContext),
      // The expense screen draws its «بالصوت» button only when this answers true; without it the button was
      // hidden and the restored copy had nothing to drive.
      voice = eg.rafeeq.app.core.AndroidVoiceInput(
        applicationContext,
        askPermission = {
          CompletableDeferred<Boolean>().also { d ->
            synchronized(pendingMic) { pendingMic.addLast(d) }
            askMic.launch(android.Manifest.permission.RECORD_AUDIO)
          }.await()
        },
      ),
      urlOpener = eg.rafeeq.app.core.AndroidUrlOpener(applicationContext),
      appSettings = eg.rafeeq.app.core.AndroidAppSettings(applicationContext),
      // Android 13+ will not let the app post anything until the system prompt is answered. Without this the seam's
      // request() had nothing to ask with, so a first-run user was recorded as having refused a prompt that was
      // never shown, and prayer notifications stayed off. Below 33 there is nothing to ask: the gate then reads
      // DENIED and offers the route to system settings.
      notifPermission = eg.rafeeq.app.core.AndroidNotifPermission(applicationContext) {
        if (android.os.Build.VERSION.SDK_INT < 33) false
        else CompletableDeferred<Boolean>().also { d ->
          synchronized(pendingNotif) { pendingNotif.addLast(d) }
          askNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }.await()
      },
      audio = eg.rafeeq.app.core.AndroidAudioEngine(applicationContext),
      // The khatma reminder is the app's only repeating local notification. It had no implementation, so the control
      // in WorshipScreen could only ever answer "not scheduled".
      notifier = eg.rafeeq.app.core.AndroidDailyNotifier(applicationContext),
      // Firebase auth when the app has a config (google-services.json is gitignored, so a machine without it builds
      // with SignedOut instead of crashing). The picker above produces the Google ID token and this trades it for a
      // Firebase session, so sign-in completes; what it still depends on is the APK's signing SHA-1 being registered
      // in the Firebase project, which a CI debug build's throwaway keystore is not.
      auth = run {
        try {
          if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty() && eg.rafeeq.app.BuildConfig.WEB_CLIENT_ID.isNotBlank()) {
            val fb = com.google.firebase.auth.FirebaseAuth.getInstance()
            eg.rafeeq.app.core.FirebaseAuthState(
              fb, eg.rafeeq.app.core.FirebaseGoogleExchange(fb), eg.rafeeq.app.BuildConfig.WEB_CLIENT_ID,
              // A deleted account's sealed documents are unreachable for ever, so they go instead of riding into
              // whatever account signs in next. Removed on an IO thread, then told; the toast is the telling.
              onDeadAccount = {
                val docs = eg.rafeeq.app.vault.FileVaultDocuments(
                  java.io.File(applicationContext.filesDir, "vault_docs.json"),
                  eg.rafeeq.app.storage.seal.LocalSealProvider.of(applicationContext),
                )
                // Ask, never act (main, 28 Dec 2026): the vault is sealed with the person's own PIN and deleting it
                // cannot be undone, so one signal from an outside service is not a reason to delete it. The dialog is
                // the only place the wipe can start, and it starts only on the button that says so.
                runOnUiThread {
                  android.app.AlertDialog.Builder(this)
                    .setMessage(eg.rafeeq.app.sync.DeadAccount.question())
                    .setPositiveButton(eg.rafeeq.app.sync.DeadAccount.wipeLabel()) { _, _ ->
                      deadAccountScope.launch {
                        eg.rafeeq.app.sync.DeadAccount.wipe(syncStore, docs)
                        runOnUiThread {
                          android.widget.Toast.makeText(applicationContext, eg.rafeeq.app.sync.DeadAccount.wipedNotice(), android.widget.Toast.LENGTH_LONG).show()
                        }
                      }
                    }
                    .setNegativeButton(eg.rafeeq.app.sync.DeadAccount.keepLabel(), null)
                    .show()
                }
                Unit
              },
            )
          } else eg.rafeeq.app.core.SignedOut
        } catch (e: Exception) { eg.rafeeq.app.core.SignedOut }
      },
      // The Pro answer the owner sets from the dashboard, read from subscriptions/{uid}. With no Firebase config there
      // is nothing to read, and NoEntitlements keeps answering "free" rather than pretending otherwise.
      entitlements = run {
        try {
          if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty()) {
            eg.rafeeq.app.core.FirestoreEntitlements(
              com.google.firebase.firestore.FirebaseFirestore.getInstance(),
              com.google.firebase.auth.FirebaseAuth.getInstance()
            )
          } else eg.rafeeq.app.core.NoEntitlements
        } catch (e: Exception) { eg.rafeeq.app.core.NoEntitlements }
      }
    )
    // User-data sync (Instinct review, item 2): offline-first Firestore backup under
    // users/{uid}/sync/*, local stores staying the source of truth. Runs in the
    // background and never blocks launch; without a Firebase config the backend is
    // a no-op, and the legacy one-shot import runs here too (no-op until a dump
    // producer exists — see sync/LegacyRestore.kt). The vault documents live in
    // the same file VaultLane reads (filesDir/vault_docs.json).
    SyncBootstrap.ensure(
      applicationContext, services, syncStore,
      firestore = try {
        if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty()) com.google.firebase.firestore.FirebaseFirestore.getInstance() else null
      } catch (e: Exception) { null },
      auth = try {
        if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty()) com.google.firebase.auth.FirebaseAuth.getInstance() else null
      } catch (e: Exception) { null },
      vaultDocs = eg.rafeeq.app.vault.FileVaultDocuments(
        java.io.File(applicationContext.filesDir, "vault_docs.json"),
        eg.rafeeq.app.storage.seal.LocalSealProvider.of(applicationContext)
      )
    )
    // The seal (local encryption, 19 Dec): everything the app kept on this device in plain text -
    // preferences, the vault's document list, crash reports - is sealed under a Keystore-wrapped key.
    // The sweep that seals what was already there runs once, on its own thread, so launch never waits
    // for it; a value written by this build is sealed by the store itself.
    eg.rafeeq.app.storage.seal.SealMigration.start(applicationContext)
    // The alarm window is seven days long, and it used to be rebuilt only on a reboot or a settings change. A launch
    // is the moment that reliably happens, so a user who never reboots still hears the next prayer after day seven.
    // Off the main thread: it reads the store, parses the cached calendar and sets up to thirty-five alarms.
    Thread {
      try {
        eg.rafeeq.app.notif.NotifReplan.fromStore(applicationContext, services.store, System.currentTimeMillis())
      } catch (e: Exception) { }
    }.start()
    // And the six-hourly floor under it: WorkManager's store survives a reboot and its scheduler retries, so a window
    // eaten by a battery manager or a force-stop comes back without the user touching the app.
    eg.rafeeq.app.notif.ReplanWork.ensure(applicationContext)
    // Data packs (Ahmed direction 2026-12-11): one small manifest check on
    // start, throttled to six hours, diffs only. Never per screen, never
    // Firebase, never blocking launch; bundled data is the floor.
    // Dar al-Ifta month file: stored rows load synchronously so the home
    // card names occasions from the announced table, then a throttled
    // refresh of the same published file the web reads — no release needed
    // when a new month is announced.
    eg.rafeeq.app.worship.HijriMonthsSync.startAsync(applicationContext)
    eg.rafeeq.app.config.RemoteConfigStore.refresh(applicationContext)
    eg.rafeeq.app.datapacks.DataPackUpdater.checkAsync(
      applicationContext,
      runCatching {
        @Suppress("DEPRECATION") packageManager.getPackageInfo(packageName, 0).versionCode
      }.getOrDefault(0)
    )
    // Transport prices (2026-12-19): the dated snapshot the site publishes — one small index plus one chunk per
    // origin — is fetched here, verified, and kept on disk, so a dashboard/site publish reaches a phone without a
    // new APK. Same shape as the packs above: off the main thread, throttled to six hours, never per screen, and
    // the copy inside the APK stays the floor when there is no network or the published batch does not verify.
    eg.rafeeq.app.transit.TransportPriceStore.refreshAsync(applicationContext)
    // Mushaf pack: not in the APK, and NOT started here / not downloaded at
    // app launch (Muse review 2026-12-14) — the 604 pages start on first
    // opening the Mushaf itself (the Mushaf section / reader host call
    // MushafPackDownloader.startAsync), into filesDir so APK updates never
    // re-download them.
    // The trains module's daily refresh (saved routes only, Wi-Fi only) + weekly summary.
    eg.rafeeq.trains.TrainsAutomations.scheduleAll(applicationContext)
    // The account record the dashboard reads. It was written from the profile lane's sign-in button only, so an
    // install that signed in and never opened that screen had no `native` row and a frozen appVersion. Written
    // here, every open, for whoever is already signed in; the sign-in path keeps its own call.
    eg.rafeeq.app.core.SessionRecord.recordOnOpen(
      applicationContext,
      services.auth,
      appVersion = BuildConfig.VERSION_NAME,
      appBuild = BuildConfig.VERSION_CODE.toString(),
    )
    setContent {
      val st = services.settings
      // A single foreground subscription feeds all Pro surfaces. Stop it in the background and on disposal.
      androidx.compose.runtime.DisposableEffect(services.entitlements) {
        val source = services.entitlements as? eg.rafeeq.app.core.FirestoreEntitlements
        var active: AutoCloseable? = null
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
          when (event) {
            androidx.lifecycle.Lifecycle.Event.ON_START -> { if (active == null) active = source?.observe() }
            androidx.lifecycle.Lifecycle.Event.ON_STOP -> { active?.close(); active = null }
            else -> Unit
          }
        }
        lifecycle.addObserver(observer)
        onDispose {
          lifecycle.removeObserver(observer)
          active?.close()
        }
      }
      // A locked colour theme has to render for a Pro account, so this reads the live answer from the account rather
      // than the build flag: the owner activates Pro from the dashboard and the theme follows.
      val proNow = eg.rafeeq.app.ui.kit.rememberPro(services)
      val unlocked = { _: String -> proNow }
      eg.rafeeq.app.i18n.Strings.lang = st.lang
      // The app's own copy follows st.lang, but everything Material draws for itself — the date picker's «Select
      // date», «Dec 20, 2026», «S M T W T F S», the month names — reads the COMPOSITION's locale, which was the
      // phone's. An Arabic app on an English phone showed English inside our own dialog (Ahmed's video, 19 Dec).
      // The composition now carries the app's language, so «عربي جوه عربي» holds with no exceptions.
      val appLocale = androidx.compose.runtime.remember(st.lang) {
        java.util.Locale.forLanguageTag(if (st.lang == "en") "en" else "ar-EG")
      }
      val localizedContext = androidx.compose.runtime.remember(st.lang) {
        val config = android.content.res.Configuration(resources.configuration)
        config.setLocale(appLocale)
        createConfigurationContext(config)
      }
      androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalContext provides localizedContext,
        androidx.compose.ui.platform.LocalConfiguration provides localizedContext.resources.configuration,
        // The locale-wrapped context above is not an Activity, so the host is named explicitly: without it
        // every system-bar colour assignment returned early and a night screen kept a paper status strip.
        eg.rafeeq.app.ui.theme.LocalHostActivity provides this@MainActivity,
        // The account screen asks for a runtime permission (the adhan test notification), and
        // `rememberLauncherForActivityResult` needs an ActivityResultRegistryOwner. Inside this composition it was
        // missing: tapping «حسابي» killed the app with
        //   IllegalStateException: No ActivityResultRegistryOwner was provided via LocalActivityResultRegistryOwner
        // (screens run 50602915582, crash log at AppHost.kt:146). The Activity is that owner, and it is named here
        // the same way LocalHostActivity already is.
        androidx.activity.compose.LocalActivityResultRegistryOwner provides this@MainActivity,
      ) {
      // كيبورد النظام بياخد وضعه من نافذة التطبيق مش من ألوان كومبوز، فكان بيفتح أبيض فاقع
      // وسط الثيم الغامق (b6-7). المزامنة هنا على مستوى التطبيق كله (API 31+).
      androidx.compose.runtime.LaunchedEffect(st.mode) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
          val umm = getSystemService(android.app.UiModeManager::class.java) ?: return@LaunchedEffect
          val currentNight = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
          when (st.mode) {
            "dark", "amoled" -> if (currentNight != android.content.res.Configuration.UI_MODE_NIGHT_YES) {
              umm.setApplicationNightMode(android.app.UiModeManager.MODE_NIGHT_YES)
            }
            "light" -> if (currentNight != android.content.res.Configuration.UI_MODE_NIGHT_NO) {
              umm.setApplicationNightMode(android.app.UiModeManager.MODE_NIGHT_NO)
            }
            else -> umm.setApplicationNightMode(android.app.UiModeManager.MODE_NIGHT_AUTO)
          }
        }
      }
      androidx.compose.runtime.LaunchedEffect(st.mode) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
          eg.rafeeq.app.widget.WidgetPalette.refreshAll(applicationContext)
        }
      }
      RafeeqTheme(theme = st.effectiveTheme(unlocked), mode = st.mode, lang = st.lang) {
        // first run shows the permissions screen before the app, once (rfq_perms_done)
        // The first frame of a first launch is the brand, not a permission dialog (Muse, 24 Dec): symbol over
        // wordmark, theme background, no words and no button, once per install.
        val (firstRunDue, markFirstRunSeen) = eg.rafeeq.app.tutorial.rememberFirstRunDue()
        if (firstRunDue) {
            eg.rafeeq.app.tutorial.FirstRunWelcome(onDone = markFirstRunSeen)
        } else {
            eg.rafeeq.app.tutorial.PermsGateHost(services, eg.rafeeq.app.core.AndroidBatteryExemption(applicationContext)) { AppHost(services, initialRoute = intent.getStringExtra("rafeeq_route"), routeRequest = widgetRoute.value?.first, routeNonce = widgetRoute.value?.second ?: 0L) }
        }
      }
      }
    }
  }
  /**
   * A system prompt still open when the activity goes away leaves its caller suspended for ever (Gemini review,
   * 24 Dec): the result callback is registered on the instance that asked, so a recreated activity never delivers
   * it and the coroutine waiting on the deferred never resumes - the screen stays "asking" with nothing coming.
   * Settling every waiter as refused on destroy is the honest answer: nothing was granted.
   */
  override fun onDestroy() {
    synchronized(pendingLocation) { pendingLocation.forEach { if (!it.isCompleted) it.complete(false) }; pendingLocation.clear() }
    synchronized(pendingMic) { pendingMic.forEach { if (!it.isCompleted) it.complete(false) }; pendingMic.clear() }
    synchronized(pendingNotif) { pendingNotif.forEach { if (!it.isCompleted) it.complete(false) }; pendingNotif.clear() }
    super.onDestroy()
  }

  override fun onResume() {
    super.onResume()
    // Resume-time sync, at most every 15 minutes (see SyncBootstrap): this is what
    // picks up a restore after a sign-in that happened after launch.
    SyncBootstrap.maybeSyncOnResume()
    eg.rafeeq.app.config.RemoteConfigStore.checkLiveAsync(applicationContext)
    // The alarm window is seven days long and was rebuilt only when the activity was CREATED. An app that stays in
    // memory and is opened from recents for ten days never rebuilds it: the window runs out, the phone goes silent,
    // and the only other refill is a six-hourly WorkManager job an OEM battery manager is free to skip. Resume is the
    // one moment the app is certainly running, so the window is rebuilt here too — ReplanGuard drops a repeat inside
    // the same minute, and a pass that finds the same plan costs nothing.
    Thread {
      val store = eg.rafeeq.app.storage.PrefsStore(applicationContext)
      try {
        eg.rafeeq.app.notif.NotifReplan.fromStore(applicationContext, store, System.currentTimeMillis())
        eg.rafeeq.app.notif.NotifReplanStatus.clear(store)
      } catch (e: Exception) {
        // A throw here is a week with no prayer alarms (main, 24 Dec): it used to be caught and dropped, so the
        // phone went silent and nothing anywhere said why. Logged, recorded, and «صلاتك» shows it.
        android.util.Log.e("RafeeqReplan", "the alarm window could not be rebuilt", e)
        eg.rafeeq.app.notif.NotifReplanStatus.recordFailure(store, e.toString())
      }
    }.start()
    askNotificationPermissionOnce()
    // Widgets are snapshots: refresh both whenever the app comes forward so
    // expenses saved in the app and the prayer snapshot never sit stale.
    try { eg.rafeeq.app.widget.ExpensesWidgetProvider.refreshAll(applicationContext) } catch (e: Exception) { }
    Thread { try { eg.rafeeq.app.widget.PrayerCardBackground.sync(applicationContext) } catch (e: Exception) { } }.start()
    try { eg.rafeeq.app.widget.PrayerWidgetProvider.refreshAll(applicationContext) } catch (e: Exception) { }
  }

  /**
   * Asks for POST_NOTIFICATIONS once per install, on Android 13+, from the activity that owns the launcher.
   *
   * The first-run permissions screen asks too, but it only ever appears when `rfq_perms_done` is unset — and an
   * install that upgraded from the previous app carries that flag already. Those phones were never asked at all:
   * Android 13+ posts nothing without the permission, so every prayer, reminder and alert arrived as silence, and
   * nothing in the app said the question had never been put. Asked once here, the answer is the user's; the prayer
   * screen still shows its amber notice when the answer is no.
   */
  private fun askNotificationPermissionOnce() {
    if (android.os.Build.VERSION.SDK_INT < 33) return
    if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) return
    try {
      val store = eg.rafeeq.app.storage.PrefsStore(applicationContext)
      if (store.get(ASKED_NOTIF_PERMISSION_KEY) != null) return
      // The first-run screen asks on its own, with the rest of the permissions and the reason for each: while it is
      // up it owns the question, and it counts as this install's one ask — so a refusal there is never asked again.
      if (eg.rafeeq.app.tutorial.PermsGate.shouldShow(store)) {
        store.set(ASKED_NOTIF_PERMISSION_KEY, "1")
        return
      }
      askNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS)
      // Marked only after the prompt actually went out: a launch that throws (an activity that is not resumed yet)
      // must not cost this install its one question.
      store.set(ASKED_NOTIF_PERMISSION_KEY, "1")
    } catch (e: Exception) { }
  }

  private companion object {
    /** One question per install: a second system prompt after a refusal is never shown anyway. */
    const val ASKED_NOTIF_PERMISSION_KEY = "rfq_notif_permission_asked"
  }
}
