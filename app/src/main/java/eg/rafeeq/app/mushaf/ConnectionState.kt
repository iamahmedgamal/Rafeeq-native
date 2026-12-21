package eg.rafeeq.app.mushaf

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * هل الاتصال الحالي مش محاسَب (واي فاي/إيثرنت)؟ — بتتسأل قبل تنزيل صوت السورة، لأن
 * [DownloadPolicy] بيطلب تأكيد صريح فوق ٢٠ ميجا على البيانات بس.
 *
 * الافتراضي لما الشبكة مش معروفة: false (بيتعامل كمحاسَب)، عشان التنزيل الكبير ما يمشيش
 * من غير سؤال لو الحالة مش واضحة.
 */
fun isUnmeteredConnection(context: Context): Boolean {
    return try {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = manager?.activeNetwork
        val caps = if (network == null) null else manager.getNetworkCapabilities(network)
        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ?: false
    } catch (_: Exception) {
        false
    }
}
