package app.herd

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.os.IBinder
import android.os.PowerManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URL

/** Looks for a newer release, downloads it and hands it to Android to install. */
object Updater {
    var label by mutableStateOf(tr("Check update", "Cek pembaruan"))
        private set
    private var apk by mutableStateOf<String?>(null)
    val available get() = apk != null
    private var busy by mutableStateOf(false)
    val working get() = busy
    private val scope = CoroutineScope(Dispatchers.IO)

    fun check() = work("Checking", "Retry check") {
        val address = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"
        val release = JSONObject(URL(address).readText())
        val build = release.getString("tag_name").removePrefix("build-").toInt()
        apk = if (build > BuildConfig.VERSION_CODE) {
            release.getJSONArray("assets").getJSONObject(0).getString("browser_download_url")
        } else null
        label = if (apk != null) "Update to build $build" else tr("Up to date", "Sudah versi terbaru")
    }

    /** The download runs in a service, so it goes on with the app closed or the phone locked. */
    fun tap(context: Context) {
        confirm?.let {
            context.startActivity(it)
            confirm = null
            return
        }
        if (apk == null) return check()
        if (busy) return
        runCatching { context.startForegroundService(Intent(context, UpdateService::class.java)) }
            .onFailure { label = "Retry update" }
    }

    var confirm: Intent? = null

    fun asking(intent: Intent) {
        confirm = intent
        label = tr("Tap to install", "Ketuk untuk pasang")
    }

    fun download(app: Context, done: () -> Unit) {
        val address = apk ?: return done()
        work("Downloading", "Retry update", done) {
            val installer = app.packageManager.packageInstaller
            val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            })
            installer.openSession(id).use { session ->
                val connection = URL(address).openConnection()
                val total = connection.contentLengthLong
                connection.getInputStream().use { input ->
                    session.openWrite("herd.apk", 0, total).use { output ->
                        val buffer = ByteArray(1 shl 16)
                        var done = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            done += count
                            if (total > 0) label = "Downloading ${done * 100 / total}%"
                        }
                        session.fsync(output)
                    }
                }
                val result = PendingIntent.getBroadcast(
                    app, id, Intent(app, UpdateReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(result.intentSender)
            }
            label = "Tap to download again"
        }
    }

    private fun work(doing: String, failed: String, done: () -> Unit = {}, block: () -> Unit) {
        if (busy) return
        busy = true
        label = doing
        scope.launch {
            try {
                block()
            } catch (error: Exception) {
                label = failed
            } finally {
                busy = false
                done()
            }
        }
    }
}

private fun notice(context: Context, text: String, tap: Intent): Notification {
    context.getSystemService(NotificationManager::class.java)
        .createNotificationChannel(NotificationChannel("update", "Update", NotificationManager.IMPORTANCE_DEFAULT))
    val open = PendingIntent.getActivity(context, 3, tap, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    return Notification.Builder(context, "update").setSmallIcon(R.drawable.ic_mark)
        .setContentTitle("Herd").setContentText(text).setContentIntent(open).setOnlyAlertOnce(true).build()
}

class UpdateService : Service() {
    private val awake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "herd:update") }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(3, notice(this, tr("Updating…", "Memperbarui…"), Intent(this, MainActivity::class.java)))
        if (!awake.isHeld) awake.acquire(30 * 60 * 1000L)
        Updater.download(applicationContext) { stopSelf() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (awake.isHeld) awake.release()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

/** Android asks the person to confirm the install. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1) != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Updater.confirm = null
            notifications.cancel(4)
            return
        }
        @Suppress("DEPRECATION")
        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        Updater.asking(confirm)
        notifications.notify(4, notice(context, tr("Tap to install the update", "Ketuk untuk memasang pembaruan"), confirm))
        // Opens at once if the app is on screen. If not, the notification stays.
        runCatching { context.startActivity(confirm) }
    }
}
