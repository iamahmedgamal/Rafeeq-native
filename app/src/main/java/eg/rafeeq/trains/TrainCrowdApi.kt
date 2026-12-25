package eg.rafeeq.trains

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal object TrainCrowdApi {
    fun signedInUid(): String? = runCatching {
        FirebaseAuth.getInstance().currentUser?.takeIf { !it.isAnonymous && it.isEmailVerified }?.uid
    }.getOrNull()

    /** No raw GPS, free text, device identifier or caller UID is in a body. Firebase JWT only in HTTPS Authorization.
     * A fixed endpoint and disabled redirects prevent a credential being forwarded to a different host. */
    suspend fun request(ride: CrowdRide, action: String, signal: StationSignal? = null, expectedUid: String, stillConsented: () -> Boolean = { true }): JSONObject? {
        if (action !in setOf("train_crowd_probe","train_crowd_report","train_crowd_read") ||
            (action == "train_crowd_report") != (signal != null)) return null
        val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return null
        if (user.uid != expectedUid || user.isAnonymous || !user.isEmailVerified) return null
        val token = user.getIdToken(false).await().token ?: return null
        if (!stillConsented() || signedInUid() != expectedUid) return null
        val body = JSONObject()
            .put("action",action).put("trainNumber",ride.number).put("fromId",ride.fromId).put("toId",ride.toId)
            .put("departMs",ride.departMs).put("arriveMs",ride.arriveMs)
        if (signal != null) body.put("stationId",signal.stationId).put("observedMinute",signal.observedMinute)
            .put("previousStationId",signal.previousStationId).put("previousObservedMinute",signal.previousObservedMinute)
        return withContext(Dispatchers.IO) {
            if (!stillConsented() || signedInUid() != expectedUid) return@withContext null
            val c = URL("https://rafeeq-eg.pages.dev/api/transit").openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects=false
                c.connectTimeout=8_000
                c.readTimeout=18_000
                c.requestMethod="POST"
                c.doOutput=true
                c.setRequestProperty("Content-Type","application/json")
                c.setRequestProperty("Authorization","Bearer $token")
                if (!stillConsented() || signedInUid() != expectedUid) return@withContext null
                c.outputStream.use {
                    if (!stillConsented() || signedInUid() != expectedUid) return@withContext null
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }
                if (c.responseCode != 200) return@withContext null
                c.inputStream.use { input ->
                    val bytes = ByteArray(4096)
                    val out = java.io.ByteArrayOutputStream()
                    while (true) {
                        val n=input.read(bytes)
                        if(n<0) break
                        if(out.size()+n>8192) return@withContext null
                        out.write(bytes,0,n)
                    }
                    runCatching { JSONObject(out.toString("UTF-8")) }.getOrNull()?.takeIf { it.optBoolean("ok",false) }
                }
            } finally { c.disconnect() }
        }
    }
}
