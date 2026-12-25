package eg.rafeeq.trains

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import com.google.firebase.auth.FirebaseAuth
import eg.rafeeq.app.BuildConfig
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.NotificationsChrome
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean

/** One explicitly consented, website pilot session. No restart, no persisted GPS, no queued report. */
class TrainCrowdService : Service() {
    data class Status(val ride: CrowdRide? = null, val running: Boolean = false, val failed: Boolean = false, val routeConfirmed: Boolean = false)

    companion object {
        private const val CHANNEL = "train-rider-sharing"
        private const val ID = 4202
        private const val STOP = "eg.rafeeq.trains.STOP_CROWD"
        private val state = MutableStateFlow(Status())
        private val liveConsent = AtomicBoolean(false)
        val status = state.asStateFlow()

        fun permitted(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()

        private fun foregroundActivity(context: Context): Activity? {
            var current = context
            repeat(12) {
                if (current is Activity) return current as Activity
                val wrapper=current as? ContextWrapper ?: return null
                val base=wrapper.baseContext ?: return null
                if(base===current)return null
                current=base
            }
            return null
        }

        fun start(context: Context, ride: CrowdRide, consent: Boolean): Boolean {
            val activity = foregroundActivity(context) ?: return false
            if (activity.isFinishing || activity.isDestroyed || !activity.hasWindowFocus()) return false
            if (!BuildConfig.TRAIN_CROWD_PILOT || BuildConfig.PLAY_BUILD || !consent || !ride.activeAt(Instant.now()) ||
                !permitted(context) || state.value.running) return false
            val uid = TrainCrowdApi.signedInUid() ?: return false
            val intent=Intent(context,TrainCrowdService::class.java).apply {
                putExtra("number",ride.number); putExtra("date",ride.date)
                putExtra("from",ride.fromId); putExtra("to",ride.toId)
                putExtra("depart",ride.departMs); putExtra("arrive",ride.arriveMs)
                putExtra("expectedUid",uid); putExtra("consent",true)
            }
            return try {
                val info=context.packageManager.getServiceInfo(intent.component!!,0)
                if(!info.enabled) return false
                liveConsent.set(true)
                state.value=Status(ride,true)
                ContextCompat.startForegroundService(context,intent)
                true
            } catch (_: Exception) { liveConsent.set(false); state.value=Status(ride,false,true); false }
        }

        fun stop(context: Context) {
            // Stop action is explicitly routed through the running service before teardown.
            liveConsent.set(false) // synchronous even before Android delivers onDestroy.
            if (!context.stopService(Intent(context,TrainCrowdService::class.java))) state.value=Status()
        }
    }

    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val consent=AtomicBoolean(false)
    private var uid: String?=null
    private var ride: CrowdRide?=null
    private var train: Train?=null
    private var stops: List<TrainStop> = emptyList()
    private val tracker=TrackerState()
    private val gate=CrowdStationGate()
    private var startedMs=0L
    private var lastFixMs: Long?=null
    private var reporting=false
    private var failed=false
    private lateinit var fused:FusedLocationProviderClient
    private var listener:FirebaseAuth.AuthStateListener?=null
    private val callback=object:LocationCallback(){
        override fun onLocationResult(result:LocationResult) { result.lastLocation?.let(::onFix) }
    }
    override fun onCreate() {
        super.onCreate(); fused=LocationServices.getFusedLocationProviderClient(this)
    }
    override fun onStartCommand(intent: Intent?, flags:Int, startId:Int):Int {
        if(intent?.action==STOP){finish(false); return START_NOT_STICKY}
        if(consent.get()) return START_NOT_STICKY
        val r=try {
            CrowdRide(intent?.getStringExtra("number")?:error("number"),intent.getStringExtra("date")?:error("date"),
                intent.getStringExtra("from")?:error("from"),intent.getStringExtra("to")?:error("to"),
                intent.getLongExtra("depart",0L),intent.getLongExtra("arrive",0L))
        } catch (_:Exception){finish(true); return START_NOT_STICKY}
        val expected=intent?.getStringExtra("expectedUid")
        if(!BuildConfig.TRAIN_CROWD_PILOT||BuildConfig.PLAY_BUILD||intent?.getBooleanExtra("consent",false)!=true||
            expected.isNullOrBlank()||!liveConsent.get()||TrainCrowdApi.signedInUid()!=expected||!permitted(this)||!r.activeAt(Instant.now())){
            finish(true);return START_NOT_STICKY
        }
        ride=r;uid=expected;consent.set(true);startedMs=SystemClock.elapsedRealtime()
        try {
            val manager=getSystemService(NotificationManager::class.java)
            if(Build.VERSION.SDK_INT>=26){
                manager.createNotificationChannel(NotificationChannel(CHANNEL, NotificationsChrome.trIn(this,"مشاركة رحلة القطار"),NotificationManager.IMPORTANCE_LOW))
                if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE){finish(true);return START_NOT_STICKY}
            }
            val stop=PendingIntent.getService(this,0,Intent(this,TrainCrowdService::class.java).setAction(STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification=NotificationCompat.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_rafeeq)
                .setContentTitle(NotificationsChrome.trIn(this,"بتشارك آخر محطة للقطار {number}",mapOf("number" to r.number)))
                .setContentText(NotificationsChrome.trIn(this,"المشاركة شغالة بإذنك — تقدر توقفها دلوقتي."))
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel,NotificationsChrome.trIn(this,"إيقاف المشاركة"),stop).build()
            if(Build.VERSION.SDK_INT>=29) startForeground(ID,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(ID,notification)
            listener=FirebaseAuth.AuthStateListener { if (TrainCrowdApi.signedInUid()!=expected) finish(false) }
            listener?.let{FirebaseAuth.getInstance().addAuthStateListener(it)}
        } catch (_:Exception){finish(true);return START_NOT_STICKY}
        state.value=Status(r,true)
        scope.launch {
            while(isActive&&consent.get()){
                delay(10_000L)
                if(!mayContinue()||TripTracker.sessionExpired(startedMs,lastFixMs,SystemClock.elapsedRealtime())) {
                    finish(false);break
                }
            }
        }
        scope.launch {
            // Refuse location collection before the enabled backend accepts this exact run.
            val probe=runCatching{TrainCrowdApi.request(r,"train_crowd_probe",expectedUid=expected,stillConsented={liveConsent.get()&&consent.get()})}.getOrNull()
            if(probe==null||!mayContinue()){finish(true);return@launch}
            val repository=defaultRepository(this@TrainCrowdService)
            val board=runCatching{repository.dayBoardByIds(r.fromId,r.toId,LocalDate.parse(r.date))}.getOrNull() as? TrainsUiState.Live
            val chosen=board?.board?.let{(it.onSale+it.timetableOnly)}?.singleOrNull{CrowdRide.from(it)==r}
            if(chosen==null||!mayContinue()){finish(true);return@launch}
            val segment=runCatching{repository.trainStops(chosen)}.getOrNull()?:chosen.stops
            if(segment.none{it.stationId==r.fromId}||segment.none{it.stationId==r.toId}||!mayContinue()){
                finish(true);return@launch
            }
            train=chosen;stops=segment
            try {
                val request=LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY,20_000L)
                    .setMinUpdateIntervalMillis(10_000L).build()
                fused.requestLocationUpdates(request,callback,mainLooper).addOnFailureListener{finish(true)}
            } catch (_:Exception){finish(true)}
        }
        return START_NOT_STICKY
    }
    private fun notificationVisible(): Boolean = if(Build.VERSION.SDK_INT<26) true else
        getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance
            ?.let{it!=NotificationManager.IMPORTANCE_NONE}==true
    private fun mayContinue():Boolean = liveConsent.get()&&consent.get()&&permitted(this)&&notificationVisible()&&
        uid!=null&&TrainCrowdApi.signedInUid()==uid&&ride?.activeAt(Instant.now())==true

    private fun onFix(location:Location) {
        val tr=train?:return
        val r=ride?:return
        val owner=uid?:return
        if(!mayContinue()){finish(false);return}
        val elapsed=SystemClock.elapsedRealtime()
        if(TripTracker.sessionExpired(startedMs,lastFixMs,elapsed)){finish(false);return}
        val fixMs=location.elapsedRealtimeNanos/1_000_000L
        val age=SystemClock.elapsedRealtimeNanos()-location.elapsedRealtimeNanos
        if(fixMs<startedMs||fixMs<=(lastFixMs?:Long.MIN_VALUE)||age<0||age>TripTracker.MAX_FIX_AGE_MS*1_000_000L) return
        // A mock fix is not report evidence. Provider flags are not attestation; the server still corroborates.
        val mock=if(Build.VERSION.SDK_INT>=31) location.isMock else location.isFromMockProvider
        if(mock)return
        val now=Instant.now()
        val fix=GpsFix(location.latitude,location.longitude,now.minusNanos(age),location.accuracy.takeIf{location.hasAccuracy()})
        if(!TripTracker.usableFix(fix,now))return
        lastFixMs=fixMs
        val result=TripTracker.evaluate(tr,stops,fix,tracker,now)
        // A user's destination ends sharing immediately; do not keep following beyond the trip.
        if(result.events.any{it is TripUpdate.Arrived && it.station.stationId==r.toId}){
            finish(false);return
        }
        val signal=gate.accept(result.position,fix,now)?:return
        if (gate.routeConfirmed && mayContinue()) state.value=Status(r,true,routeConfirmed=true)
        if(reporting||!mayContinue())return
        reporting=true
        scope.launch {
            val answer=runCatching{TrainCrowdApi.request(r,"train_crowd_report",signal,owner,{liveConsent.get()&&consent.get()})}.getOrNull()
            reporting=false
            if(answer==null&&consent.get())finish(true) // no background retry/outbox
        }
    }
    private fun finish(error:Boolean){
        liveConsent.set(false);consent.set(false);failed=error
        stopSelf()
    }
    override fun onDestroy() {
        liveConsent.set(false);consent.set(false);scope.cancel()
        listener?.let{runCatching{FirebaseAuth.getInstance().removeAuthStateListener(it)}}
        if(::fused.isInitialized) runCatching{fused.removeLocationUpdates(callback)}
        stopForeground(STOP_FOREGROUND_REMOVE)
        state.value=Status(ride,false,failed)
        ride=null;uid=null;train=null;stops=emptyList()
        super.onDestroy()
    }
    override fun onBind(intent:Intent?):IBinder?=null
}
