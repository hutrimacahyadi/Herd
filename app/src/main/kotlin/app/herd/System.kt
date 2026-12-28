package app.herd

import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.InsertRecordsResponse
import android.health.connect.datatypes.ExerciseSessionRecord
import android.health.connect.datatypes.ExerciseSessionType
import android.health.connect.datatypes.Metadata
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.OutcomeReceiver
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.util.Calendar

private fun open(context: Context) = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

object RestTimer {
    fun schedule(context: Context, end: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(context, 3, Intent(context, RestReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        alarms.cancel(pending)
        if (end <= System.currentTimeMillis()) return
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pending)
    }
}

class RestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("rest", "Rest timer", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        manager.notify(2, Notification.Builder(context, "rest").setSmallIcon(R.drawable.ic_mark).setContentTitle("Rest is over")
            .setContentIntent(open(context)).setAutoCancel(true).setTimeoutAfter(60000).build())
        val result = goAsync()
        Thread {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
            Thread.sleep(600)
            tone.release()
            result.finish()
        }.start()
    }
}

private const val WRITE = "android.permission.health.WRITE_EXERCISE"

object Health {
    fun write(context: Context, record: Record) {
        if (Build.VERSION.SDK_INT < 34 || context.checkSelfPermission(WRITE) != PackageManager.PERMISSION_GRANTED) return
        if (!context.getSharedPreferences("herd", Context.MODE_PRIVATE).getBoolean("health", false)) return
        val session = ExerciseSessionRecord.Builder(
            Metadata.Builder().build(), Instant.ofEpochMilli(record.start), Instant.ofEpochMilli(record.end),
            ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING,
        ).setTitle(record.name).build()
        context.getSystemService(HealthConnectManager::class.java).insertRecords(
            listOf(session), context.mainExecutor,
            object : OutcomeReceiver<InsertRecordsResponse, HealthConnectException> {
                override fun onResult(result: InsertRecordsResponse) {}
                override fun onError(error: HealthConnectException) {
                    android.widget.Toast.makeText(context, "Health Connect sync failed", android.widget.Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

@Composable
fun HealthPanel(saved: SharedPreferences) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(saved.getBoolean("health", false)) }
    fun set(new: Boolean) {
        on = new
        saved.edit().putBoolean("health", new).apply()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { set(it) }
    Panel {
        if (Build.VERSION.SDK_INT < 34) Text("Health Connect needs Android 14 or newer.", color = Quiet)
        else Action(if (on) "Health Connect: on" else "Sync workouts to Health Connect", style = Style.SECONDARY) {
            if (on) set(false) else ask.launch(WRITE)
        }
    }
}

class LogWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    companion object {
        fun refresh(context: Context) {
            val history = context.getSharedPreferences("herd", Context.MODE_PRIVATE).history()
            val week = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
            }.timeInMillis
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setTextViewText(R.id.week, "${history.count { it.start >= week }} workouts this week")
            views.setTextViewText(R.id.last, history.lastOrNull()?.let { "Last: ${it.name}" } ?: "No workout yet")
            views.setOnClickPendingIntent(R.id.root, open(context))
            AppWidgetManager.getInstance(context).updateAppWidget(ComponentName(context, LogWidget::class.java), views)
        }
    }
}
