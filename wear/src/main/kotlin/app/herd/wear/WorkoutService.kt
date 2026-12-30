package app.herd.wear

import android.app.*
import android.content.Intent
import android.os.IBinder
import androidx.compose.runtime.*
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.*
import com.google.android.gms.wearable.Wearable

object Live {
    var running by mutableStateOf(false)
    var bpm by mutableIntStateOf(0)
    var kcal by mutableIntStateOf(0)
}

/** Runs in the foreground so that the sensor keeps reporting with the screen off. */
class WorkoutService : Service() {
    private val client by lazy { HealthServices.getClient(this).exerciseClient }

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            update.latestMetrics.getData(DataType.HEART_RATE_BPM).lastOrNull()?.let { Live.bpm = it.value.toInt() }
            update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.let { Live.kcal = it.total.toInt() }
            send()
            if (update.exerciseStateInfo.state.isEnded) stopSelf()
        }
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {}
        override fun onRegistered() {}
        override fun onRegistrationFailed(throwable: Throwable) = stopSelf()
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {}
    }

    private fun send() {
        val data = "${Live.bpm},${Live.kcal}".toByteArray()
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            for (node in nodes) Wearable.getMessageClient(this).sendMessage(node.id, "/herd/live", data)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Live.running) return START_NOT_STICKY
        Live.running = true
        Live.bpm = 0
        Live.kcal = 0
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("workout", "Workout", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, Notification.Builder(this, "workout").setSmallIcon(R.drawable.ic_mark)
            .setContentTitle("Herd").setContentIntent(open).setOngoing(true).build())
        client.setUpdateCallback(callback)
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
        Live.running = false
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
