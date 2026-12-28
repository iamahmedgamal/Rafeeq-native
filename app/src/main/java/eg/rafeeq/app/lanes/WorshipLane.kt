package eg.rafeeq.app.lanes

import eg.rafeeq.app.i18n.TransitServicesChrome
import androidx.compose.runtime.*
import eg.rafeeq.app.worship.PrayerCities
import eg.rafeeq.app.worship.PrayerPicker
import eg.rafeeq.app.worship.qibla.QiblaScreen
import eg.rafeeq.app.worship.ui.WorshipCache
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.worship.WorshipStore
import eg.rafeeq.app.worship.ui.WorshipScreen
import kotlinx.coroutines.launch

/** Lane A. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object WorshipLane : LaneEntry {
    override val tabId = "worship"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        if (route == "qibla") {
            // Same place rule as prayer times: GPS only on an explicit
            // «حسب موقعي» choice; a chosen city/country next; Cairo (136°)
            // by default — never «الموقع مش معروف» with a foreign fix.
            val store = services.store
            var autoMode by remember { mutableStateOf(store.get(WorshipCache.CITY_MODE_KEY) == "auto") }
            var fix by remember { mutableStateOf<eg.rafeeq.app.core.GeoFix?>(null) }
            LaunchedEffect(autoMode) {
                if (autoMode && services.location.permitted) fix = services.location.current()
            }
            val countryKey = store.get(PrayerPicker.COUNTRY_KEY).orEmpty()
            val countryCity = store.get(PrayerPicker.COUNTRY_CITY_KEY).orEmpty()
            val cityKey = WorshipCache.cityPreference(KvWorship(store))
            val cairo = PrayerCities.coordsOf("Cairo")!!
            val (lat, lng, label) = when {
                autoMode && fix != null -> Triple(fix!!.lat, fix!!.lng, TransitServicesChrome.tr("حسب موقعك"))
                countryKey.isNotEmpty() && countryKey != "EG" -> {
                    val place = PrayerPicker.resolve(countryKey, countryCity, cityKey, null)
                    Triple(place.latitude ?: cairo.first, place.longitude ?: cairo.second,
                        PrayerPicker.placeLabel(countryKey, countryCity, cityKey, false))
                }
                cityKey.isNotBlank() -> {
                    val coords = PrayerCities.coordsOf(cityKey) ?: cairo
                    Triple(coords.first, coords.second, PrayerCities.label(cityKey))
                }
                else -> Triple(cairo.first, cairo.second, "القاهرة")
            }
            // QiblaScreen is a standalone full-screen root (own insets + header with
            // back): mount it directly, no wrapper column/button above it.
            val scope = rememberCoroutineScope()
            QiblaScreen(lat, lng, label, onBack = { nav.back() },
                usingGps = autoMode && fix != null,
                onAskLocation = {
                    scope.launch {
                        if (services.location.state == eg.rafeeq.app.core.PermState.DENIED) {
                            services.appSettings.openLocationSettings()
                        } else if (services.location.requestPermission()) {
                            store.set(WorshipCache.CITY_MODE_KEY, "auto")
                            // Only a person who never picked a city gets the default (build review, 25 Dec): the
                            // line wrote "Cairo" unconditionally, so granting the permission silently replaced
                            // Alexandria - or any other choice - before the first fix could arrive.
                            if (store.get(WorshipCache.CITY_KEY).isNullOrBlank()) {
                                store.set(WorshipCache.CITY_KEY, "Cairo")
                            }
                            autoMode = true
                            fix = services.location.current()
                        }
                    }
                })
        } else {
            // The qibla entry is inside WorshipScreen; nothing sits above its scaffold.
            WorshipScreen(services, nav, onOpenQibla = { nav.push("qibla") }, startRoute = route)
        }
    }
}

/**
 * Bridges the shared store to the worship logic. The legacy keys are the same strings the
 * old WebView wrote, so an imported store resumes where the old app left off.
 */
class KvWorship(private val kv: KeyValueStore) : WorshipStore, KeyValueStore {
    override fun get(key: String): String? = kv.get(key)
    override fun set(key: String, value: String) { kv.set(key, value) }
    override fun remove(key: String) { kv.remove(key) }
    override fun keys(): Set<String> = kv.keys()
}
