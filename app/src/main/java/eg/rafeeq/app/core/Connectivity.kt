package eg.rafeeq.app.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Whether the phone has a network right now. Legacy reads navigator.onLine and listens for the browser's online and
 * offline events (utils/onlineStatus.js); this is the same question asked of Android, with the same kind of listener.
 */
interface Connectivity {
    fun isOffline(): Boolean
    /** Calls [onChange] whenever the answer flips, and returns a function that stops listening. */
    fun observe(onChange: (Boolean) -> Unit): () -> Unit = { }
}

/** Always online: the default, so a test or a preview never shows the banner by accident. */
object AlwaysOnline : Connectivity { override fun isOffline() = false }

/**
 * The one rule behind the banner, kept out of the Android class so it can be tested: a missing answer is NOT a
 * negative answer. `activeNetwork` and `getNetworkCapabilities` both return null while the system has not bound a
 * default network to the app yet - at cold start, and on some OEM builds while Wi-Fi re-associates - and reading
 * that null as «offline» told a person with a working connection that the app was broken from the first second
 * (Ahmed, build 460: «مفيش نت» while Wi-Fi was on). Only a network the system actually answered for, without the
 * INTERNET capability, is offline.
 */
object ConnectivityLogic {
    fun isOffline(hasNetwork: Boolean, hasCapabilities: Boolean, hasInternet: Boolean): Boolean =
        hasNetwork && hasCapabilities && !hasInternet
}

class AndroidConnectivity(private val ctx: Context) : Connectivity {
    override fun isOffline(): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return ConnectivityLogic.isOffline(
            hasNetwork = true,
            hasCapabilities = true,
            hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        )
    }

    override fun observe(onChange: (Boolean) -> Unit): () -> Unit {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return {}
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { onChange(isOffline()) }
            override fun onLost(network: Network) { onChange(isOffline()) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { onChange(isOffline()) }
        }
        val registered = runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess
        if (!registered) return { }
        return { runCatching { cm.unregisterNetworkCallback(cb) }; Unit }
    }
}
