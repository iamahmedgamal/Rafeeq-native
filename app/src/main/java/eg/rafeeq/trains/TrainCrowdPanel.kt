package eg.rafeeq.trains

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.BuildConfig
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.ZoneId

/** No location permission or network requests on composition. Every read and per-trip share is explicit. */
@Composable
internal fun TrainCrowdPanel(train: Train) {
    if (!BuildConfig.TRAIN_CROWD_PILOT || BuildConfig.PLAY_BUILD) {
        UnavailableTrainCrowdCard("تقارير الركاب لسه مش مفعّلة في النسخة دي. المواعيد المعروضة من الجدول.")
        return
    }
    val ride=remember(train){CrowdRide.from(train)}
    if (ride == null) {
        UnavailableTrainCrowdCard("تقارير الركاب مش متاحة للرحلة دي. المواعيد المعروضة من الجدول.")
        return
    }
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val status by TrainCrowdService.status.collectAsState()
    var now by remember { mutableStateOf(Instant.now()) }
    val at = now.toEpochMilli()
    if (!status.running && (ride.departMs > at + 24*60*60_000L || ride.departMs + 24*60*60_000L < at)) {
        UnavailableTrainCrowdCard("تقارير الركاب مش متاحة للرحلة دي. المواعيد المعروضة من الجدول.")
        return
    }
    var consentOpen by remember(ride){mutableStateOf(false)}
    var pendingGrant by remember(ride){mutableStateOf<CrowdConsentGrant?>(null)}
    var dialogUid by remember(ride){mutableStateOf<String?>(null)}
    var message by remember(ride){mutableStateOf<String?>(null)}
    var loading by remember(ride){mutableStateOf(false)}
    var nextReadMs by remember(ride){mutableStateOf(0L)}
    var result by remember(ride){mutableStateOf<org.json.JSONObject?>(null)}
    LaunchedEffect(Unit){while(true){delay(15_000);now=Instant.now()}}
    fun start(grant: CrowdConsentGrant?){
        if(grant?.permits(ride,TrainCrowdApi.signedInUid())!=true){
            message="المشاركة محتاجة موافقة من جديد للرحلة والحساب الحاليين."
            return
        }
        if(!TrainCrowdService.start(context,ride,consent=true))
            message="المشاركة ما بدأتش. اتأكد من إذن الموقع والإشعارات وتسجيل الدخول."
    }
    val permissions=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
        // The person tapped and accepted the per-trip explanation immediately before this permission request.
        val grant=pendingGrant
        pendingGrant=null
        if(TrainCrowdService.permitted(context))start(grant)
        else message="المشاركة ما بدأتش. اتأكد من إذن الموقع والإشعارات وتسجيل الدخول."
    }
    val observed=result?.optLong("observedMinute",-1L)?:-1
    val fresh = observed>=0 && now.toEpochMilli()-observed*60_000L in 0L until (10*60_000L)
    val station=if(result?.optString("state")=="riders" && fresh) EnrStations.findById(result?.optString("stationId").orEmpty()) else null
    val active=status.running && status.ride==ride
    RfCard(modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)){
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(TransitServicesChrome.tr("آخر محطة من تقارير الركاب"))
            if(station!=null){
                Text(station.displayName())
                val time=DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Africa/Cairo"))
                    .format(Instant.ofEpochSecond(observed*60L))
                MutedText(TransitServicesChrome.tr("حوالي {time} — أكتر من راكب، مش بيانات الهيئة",mapOf("time" to time)))
                val delay=result?.optInt("delayMinutes",-1)?:-1
                if(delay>0) MutedText(TransitServicesChrome.tr("متأخر حوالي {minutes} دقيقة حسب تقارير الركاب",mapOf("minutes" to delay)))
            } else MutedText(TransitServicesChrome.tr("مفيش تحديث موثوق حديث من الركاب. المواعيد حسب الجدول."))
            RfButtonSecondary(TransitServicesChrome.tr(if(loading) "بنراجع تقارير الركاب…" else "حدّث تقارير الركاب"),
                onClick={
                    val uid=TrainCrowdApi.signedInUid()
                    if(uid==null){message="سجّل الدخول بحسابك عشان تستخدم تقارير الركاب.";return@RfButtonSecondary}
                    if(loading||SystemClockNow()<nextReadMs)return@RfButtonSecondary
                    loading=true;nextReadMs=SystemClockNow()+120_000
                    scope.launch {
                        result=runCatching{TrainCrowdApi.request(ride,"train_crowd_read",expectedUid=uid)}.getOrNull()
                        message=if(result==null)"مش قادرين نحدّث تقارير الركاب دلوقتي." else null
                        loading=false
                    }
                },modifier=Modifier.fillMaxWidth(),enabled=!loading&&now.toEpochMilli()>=nextReadMs)
            if(status.running){
                if(active) MutedText(TransitServicesChrome.tr(
                    if(status.routeConfirmed) "المشاركة شغالة للرحلة دي فقط."
                    else "بنأكد إنك على المسار — محتاجين تحقق من محطتين قبل إرسال تقرير."
                ))
                else MutedText(TransitServicesChrome.tr("فيه رحلة تانية بتشارك فيها دلوقتي."))
                RfButtonSecondary(TransitServicesChrome.tr("إيقاف المشاركة"), {TrainCrowdService.stop(context)},Modifier.fillMaxWidth())
            } else if(ride.activeAt(now)) RfButton(
                TransitServicesChrome.tr("أنا راكب القطار — شارك آخر محطة"),
                {
                    if(TrainCrowdApi.signedInUid()==null)message="سجّل الدخول بحسابك عشان تستخدم تقارير الركاب."
                    else { dialogUid=TrainCrowdApi.signedInUid(); consentOpen=true }
                }, Modifier.fillMaxWidth()
            )
            if(status.ride==ride&&status.failed) MutedText(TransitServicesChrome.tr("المشاركة وقفت؛ الخدمة مش متاحة دلوقتي."))
            message?.let{MutedText(TransitServicesChrome.tr(it))}
        }
    }
    if(consentOpen){
        AlertDialog(onDismissRequest={consentOpen=false},
            title={Text(TransitServicesChrome.tr("تأكيد مشاركة آخر محطة"))},
            text={Text(TransitServicesChrome.tr("رفيق هيستخدم موقع الموبايل أثناء الرحلة عشان يطابق المحطات. اللي بيطلع من الجهاز هو رقمي محطتين ووقت تقريبي لكل واحدة للتحقق من اتجاه الرحلة، مش إحداثياتك أو اسمك. بنتحقق من حسابك لمنع تكرار البلاغات، لكن حسابك مش بيظهر للركاب. المشاركة بتفضل واضحة في إشعار وتقدر توقفها في أي وقت، وبتقف لو خرجت من الحساب أو انتهت الرحلة."))},
            confirmButton={TextButton(onClick={
                consentOpen=false
                val uid=dialogUid
                dialogUid=null
                val grant=uid?.let { CrowdConsentGrant(ride,it) }
                if(grant?.permits(ride,TrainCrowdApi.signedInUid())!=true){
                    message="المشاركة محتاجة موافقة من جديد للرحلة والحساب الحاليين."
                    return@TextButton
                }
                if(TrainCrowdService.permitted(context))start(grant)
                else { pendingGrant=grant; permissions.launch(buildList{
                    add(Manifest.permission.ACCESS_FINE_LOCATION);add(Manifest.permission.ACCESS_COARSE_LOCATION)
                    if(Build.VERSION.SDK_INT>=33)add(Manifest.permission.POST_NOTIFICATIONS)
                }.toTypedArray()) }
            }){Text(TransitServicesChrome.tr("موافق على المشاركة"))}},
            dismissButton={TextButton(onClick={consentOpen=false}){Text(TransitServicesChrome.tr("إلغاء"))}})
    }
}
/** Pure display state: no GPS, auth, service, network or permissions. */
@Composable
private fun UnavailableTrainCrowdCard(message: String) {
    RfCard(modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(TransitServicesChrome.tr("آخر محطة من تقارير الركاب"))
            MutedText(TransitServicesChrome.tr(message))
        }
    }
}
private fun SystemClockNow()=System.currentTimeMillis()

@Composable internal fun ActiveTrainCrowdStrip(){
    if(!BuildConfig.TRAIN_CROWD_PILOT||BuildConfig.PLAY_BUILD)return
    val context=LocalContext.current
    val status by TrainCrowdService.status.collectAsState()
    if(status.running){
        RfCard(modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)){
            MutedText(TransitServicesChrome.tr("مشاركة رحلة قطار شغالة — تقدر توقفها."))
            RfButtonSecondary(TransitServicesChrome.tr("إيقاف المشاركة"),{TrainCrowdService.stop(context)},Modifier.fillMaxWidth())
        }
    }
}
