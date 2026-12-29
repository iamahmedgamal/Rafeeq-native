package eg.rafeeq.app.support

import org.json.JSONObject

/**
 * What a ticket carries about the device it was written on (App.jsx:842-850).
 *
 * Legacy read these out of the browser's user agent and a `/api/ip` lookup. Two of them have no native source and
 * stay empty on purpose rather than being guessed: the IP and the country/city it resolved to. Everything else is
 * read from Android itself.
 *
 * Empty here does not mean empty everywhere: the web build fills `ip`, `country`, `countryName` and `city` from
 * `/api/ip` (App.jsx:842-850), so a ticket written on the site does describe where it came from. A native ticket
 * leaves those four blank by decision, not because the fields are unused.
 */
data class DeviceMeta(
    val appType: String,
    val appVersion: String,
    val deviceModel: String,
    val timezone: String,
    val screenRes: String,
    val device: String,
    val ip: String = "",
    val country: String = "",
    val countryName: String = "",
    val city: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("appType", appType); put("appVersion", appVersion); put("deviceModel", deviceModel)
        put("timezone", timezone); put("screenRes", screenRes); put("device", device)
        put("ip", ip); put("country", country); put("countryName", countryName); put("city", city)
    }

    companion object {
        /** App.jsx:844, the native branch of legacy's own label. */
        const val APP_TYPE_NATIVE = "تطبيق أندرويد (APK)"

        /**
         * The pure half, so the shaping is testable without a device. `androidRelease` is Build.VERSION.RELEASE and
         * `model` Build.MODEL, which is what legacy parsed out of the user agent: "Android 14 · Pixel 5".
         */
        fun from(
            androidRelease: String,
            model: String,
            timezoneId: String,
            widthPx: Int,
            heightPx: Int,
            appVersion: String,
            buildNo: String,
            userAgent: String = ""
        ): DeviceMeta {
            val release = androidRelease.trim()
            val m = model.trim()
            val model_ = when {
                release.isBlank() && m.isBlank() -> "جهاز أندرويد"
                release.isBlank() -> "Android · $m"
                m.isBlank() -> "Android $release"
                else -> "Android $release · $m"
            }
            return DeviceMeta(
                appType = APP_TYPE_NATIVE,
                appVersion = "v$appVersion (Build $buildNo)",
                deviceModel = model_,
                timezone = timezoneId,
                screenRes = if (widthPx > 0 && heightPx > 0) "${widthPx}x$heightPx" else "",
                device = userAgent.take(160)
            )
        }
    }
}

/** Reads the same fields off the running device. Anything the platform will not answer stays empty. */
object DeviceMetaReader {
    fun read(context: android.content.Context, appVersion: String, buildNo: String): DeviceMeta {
        val dm = try {
            context.resources.displayMetrics
        } catch (e: Exception) { null }
        val ua = try { System.getProperty("http.agent").orEmpty() } catch (e: Exception) { "" }
        return DeviceMeta.from(
            androidRelease = android.os.Build.VERSION.RELEASE.orEmpty(),
            model = android.os.Build.MODEL.orEmpty(),
            timezoneId = java.util.TimeZone.getDefault()?.id.orEmpty(),
            widthPx = dm?.widthPixels ?: 0,
            heightPx = dm?.heightPixels ?: 0,
            appVersion = appVersion,
            buildNo = buildNo,
            userAgent = ua
        )
    }
}
