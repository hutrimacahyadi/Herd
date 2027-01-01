package app.herd.wear

import android.app.*
import android.content.Intent
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataMapItem
import androidx.compose.runtime.*
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.*
import com.google.android.gms.wearable.Wearable

object Live {
    var running by mutableStateOf(false)
    /** Goes up when the watch face indicator is tapped. */
    var reopen by mutableIntStateOf(0)
    var bpm by mutableIntStateOf(0)
    var kcal by mutableIntStateOf(0)
    var max = 0
    private var sum = 0L
    private var count = 0
    val average get() = if (count > 0) (sum / count).toInt() else 0

    fun beat(value: Int) {
        bpm = value
        if (value <= 0) return
        sum += value
        count++
        max = maxOf(max, value)
    }

    fun clear() {
        max = 0
        sum = 0
        count = 0
    }
}

/** Runs in the foreground so that the sensor keeps reporting with the screen off. */
class WorkoutService : Service() {
    private val client by lazy { HealthServices.getClient(this).exerciseClient }

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            update.latestMetrics.getData(DataType.HEART_RATE_BPM).lastOrNull()?.let { Live.beat(it.value.toInt()) }
            update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.let { Live.kcal = it.total.toInt() }
            send()
            if (update.exerciseStateInfo.state.isEnded) stopSelf()
        }
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {}
        override fun onRegistered() {}
        override fun onRegistrationFailed(throwable: Throwable) = stopSelf()
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {}
    }

    private val handler = Handler(Looper.getMainLooper())
    private var restEnd = 0L
    private val awake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "herd:rest") }
    private val phone = DataClient.OnDataChangedListener { loadRest() }

    private fun loadRest() {
        Wearable.getDataClient(this).dataItems.addOnSuccessListener { items ->
            val end = items.firstOrNull { it.uri.path == "/herd/state" }
                ?.let { DataMapItem.fromDataItem(it).dataMap.getLong("restEnd") } ?: 0L
            items.release()
            if (Solo.text == null && end != restEnd) schedule(end)
        }
    }

    /** A short buzz at 3, 2 and 1 seconds, a long one when the rest is over. */
    private fun schedule(end: Long) {
        restEnd = end
        handler.removeCallbacksAndMessages(null)
        if (awake.isHeld) awake.release()
        val left = end - System.currentTimeMillis()
        if (left <= 0) return
        awake.acquire(left + 2000)
        for (second in 1..3) if (left > second * 1000) handler.postDelayed({ buzz(longArrayOf(0, 120)) }, left - second * 1000)
        handler.postDelayed({ buzz(longArrayOf(0, 600, 200, 600)) }, left)
    }

    private fun buzz(pattern: LongArray) {
        val vibrator = getSystemService(Vibrator::class.java)
        val effect = VibrationEffect.createWaveform(pattern, -1)
        // Marked as an alarm, or the watch drops it while the app is not on screen.
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else vibrator.vibrate(effect)
    }

    private fun send() {
        // A watch workout must not count towards one that runs on the phone.
        if (Solo.text != null) return
        val data = "${Live.bpm},${Live.kcal}".toByteArray()
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            for (node in nodes) Wearable.getMessageClient(this).sendMessage(node.id, "/herd/live", data)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.hasExtra("skip") == true) {
            schedule(0)
            // Remembered, so the next news from the phone does not set the same rest again.
            restEnd = intent.getLongExtra("skip", 0)
            return START_NOT_STICKY
        }
        if (intent?.hasExtra("pause") == true) {
            if (intent.getBooleanExtra("pause", false)) client.pauseExerciseAsync() else client.resumeExerciseAsync()
            return START_NOT_STICKY
        }
        if (intent?.hasExtra("restEnd") == true) {
            schedule(intent.getLongExtra("restEnd", 0))
            return START_NOT_STICKY
        }
        if (Live.running) return START_NOT_STICKY
        Live.running = true
        Live.bpm = 0
        Live.kcal = 0
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("workout", "Workout", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("workout", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(this, "workout").setSmallIcon(R.drawable.ic_mark)
            .setContentTitle("Herd").setContentIntent(open).setOngoing(true).setCategory(NotificationCompat.CATEGORY_WORKOUT)
        // Shows the running workout on the watch face; a tap on it comes back here.
        OngoingActivity.Builder(applicationContext, 1, notification).setStaticIcon(R.drawable.ic_mark).setTouchIntent(open)
            .setStatus(Status.Builder().addTemplate(t("Workout", "Latihan")).build()).build().apply(applicationContext)
        startForeground(1, notification.build())
        client.setUpdateCallback(callback)
        Wearable.getDataClient(this).addListener(phone)
        loadRest()
        val config = ExerciseConfig.builder(ExerciseType.STRENGTH_TRAINING)
            .setDataTypes(setOf(DataType.HEART_RATE_BPM, DataType.CALORIES_TOTAL))
            .setIsAutoPauseAndResumeEnabled(false)
            .build()
        val started = client.startExerciseAsync(config)
        started.addListener({ if (runCatching { started.get() }.isFailure) stopSelf() }, mainExecutor)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        client.endExerciseAsync()
        Wearable.getDataClient(this).removeListener(phone)
        schedule(0)
        Live.running = false
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
