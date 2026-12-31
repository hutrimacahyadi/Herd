package app.herd

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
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
        loadLang(context)
        LiveUpdate.show(context, context.getSharedPreferences("herd", Context.MODE_PRIVATE).workout())
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("rest", tr("Rest timer", "Timer istirahat"), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        manager.notify(2, Notification.Builder(context, "rest").setSmallIcon(R.drawable.ic_mark).setContentTitle(tr("Rest is over", "Istirahat selesai"))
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
        if (context.getSharedPreferences("herd", Context.MODE_PRIVATE).getBoolean("health", false)) send(context, listOf(record))
    }

    fun allowed(context: Context) = Build.VERSION.SDK_INT >= 34 && context.checkSelfPermission(WRITE) == PackageManager.PERMISSION_GRANTED

    /** The client id makes a second upload of the same workout replace it, not add a copy. */
    fun send(context: Context, records: List<Record>, onDone: () -> Unit = {}) {
        if (Build.VERSION.SDK_INT < 34 || !allowed(context) || records.isEmpty()) return
        val sessions = records.filter { it.end > it.start }.map {
            ExerciseSessionRecord.Builder(
                Metadata.Builder().setClientRecordId("herd-${it.start}").build(), Instant.ofEpochMilli(it.start), Instant.ofEpochMilli(it.end),
                ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING,
            ).setTitle(it.name).build()
        }
        context.getSystemService(HealthConnectManager::class.java).insertRecords(
            sessions, context.mainExecutor,
            object : OutcomeReceiver<InsertRecordsResponse, HealthConnectException> {
                override fun onResult(result: InsertRecordsResponse) {
                    context.getSharedPreferences("herd", Context.MODE_PRIVATE).edit().putLong("healthSync", System.currentTimeMillis()).apply()
                    onDone()
                }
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
    var on by remember { mutableStateOf(saved.getBoolean("health", false) && Health.allowed(context)) }
    var synced by remember { mutableLongStateOf(saved.getLong("healthSync", 0)) }
    val history = remember { saved.history() }
    fun set(new: Boolean) {
        on = new
        saved.edit().putBoolean("health", new).apply()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { set(it) }
    val watch = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    Panel {
        Text("Health Connect", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (Build.VERSION.SDK_INT < 34) Text("Needs Android 14 or newer.", color = Quiet, fontSize = 13.sp)
        else {
            SwitchRow("Sync workouts", if (on) "New workouts are sent when you finish" else tr("Off", "Mati"), on) {
                if (!it) set(false) else ask.launch(WRITE)
            }
            Text("Sent: workout name, start and end time, as strength training. Sets and weights are not sent.", color = Quiet, fontSize = 13.sp)
            val last = if (synced == 0L) "Never" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(synced))
            Text("Last sync: $last\nWorkouts on this phone: ${history.size}", color = Ink, fontSize = 14.sp)
            if (on) Action("Send past workouts", Modifier.fillMaxWidth()) {
                Health.send(context, history) { synced = System.currentTimeMillis() }
            }
            Text(tr("Watch: heart rate and calories are read for the time of each workout.", "Jam: detak jantung dan kalori dibaca sesuai waktu latihan."), color = Quiet, fontSize = 13.sp)
            Action(tr("Connect watch data", "Sambungkan data jam"), Modifier.fillMaxWidth()) { watch.launch(WatchPermissions) }
            Action("Manage Health Connect access", Modifier.fillMaxWidth(), Style.NEUTRAL) {
                // Some phones refuse the first screen, so fall back to the next one.
                val screens = listOf(
                    Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName),
                    Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"),
                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)),
                )
                if (screens.none { runCatching { context.startActivity(it) }.isSuccess }) {
                    android.widget.Toast.makeText(context, tr("Couldn't open settings", "Pengaturan tidak bisa dibuka"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

class LogWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    companion object {
        fun refresh(context: Context) {
            loadLang(context)
            val history = context.getSharedPreferences("herd", Context.MODE_PRIVATE).history()
            val days = history.map { it.day() }.toSet()
            val thisWeek = history.count { it.day().week() == java.time.LocalDate.now().week() }
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setTextViewText(R.id.week, tr("🔥 ${streak(days)}-week streak", "🔥 Streak ${streak(days)} minggu"))
            views.setTextViewText(R.id.last, tr("$thisWeek workouts this week", "$thisWeek latihan minggu ini"))
            views.setOnClickPendingIntent(R.id.root, open(context))
            AppWidgetManager.getInstance(context).updateAppWidget(ComponentName(context, LogWidget::class.java), views)
        }
    }
}
