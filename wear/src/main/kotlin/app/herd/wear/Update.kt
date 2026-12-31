package app.herd.wear

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.*
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

private const val DOWNLOAD = 2
private const val CONFIRM = 3

private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
    connectTimeout = 15000
    readTimeout = 30000
    check(responseCode == 200) { "HTTP $responseCode" }
}

/** The newest watch release: its build number and the address of the APK. */
private fun latest(): Pair<Long, String>? {
    val all = JSONArray(open("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases?per_page=30")
        .inputStream.bufferedReader().use { it.readText() })
    return (0 until all.length()).mapNotNull { i ->
        val release = all.getJSONObject(i)
        val number = release.getString("tag_name").removePrefix("wear-").toLongOrNull()
        val asset = release.getJSONArray("assets").optJSONObject(0)
        if (!release.getString("tag_name").startsWith("wear-") || release.getBoolean("draft") || number == null || asset == null) null
        else number to asset.getString("browser_download_url")
    }.maxByOrNull { it.first }
}

private fun install(context: Context, url: String) {
    val installer = context.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
    params.setAppPackageName(context.packageName)
    // After the first update from inside the app, Android can install without asking.
    if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
    val id = installer.createSession(params)
    try {
        installer.openSession(id).use { session ->
            session.openWrite("herd.apk", 0, -1).use { out ->
                open(url).inputStream.use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallReceiver::class.java)
            // Mutable, because the installer adds the result to it.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        }
    } catch (e: Exception) {
        runCatching { installer.abandonSession(id) }
        throw e
    }
}

/** What the update is doing. It outlives the screen. */
object Updater {
    var status by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var confirm: Intent? = null
}

private fun notice(context: Context, text: String, tap: Intent): Notification {
    context.getSystemService(NotificationManager::class.java)
        .createNotificationChannel(NotificationChannel("update", "Update", NotificationManager.IMPORTANCE_DEFAULT))
    val open = PendingIntent.getActivity(context, 1, tap, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    return Notification.Builder(context, "update").setSmallIcon(R.drawable.ic_mark)
        .setContentTitle("Herd").setContentText(text).setContentIntent(open).setOnlyAlertOnce(true).build()
}

/** Checks, downloads and installs, also while the app is closed or the watch is locked. */
class UpdateService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val awake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "herd:update") }
    private var running = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(DOWNLOAD, notice(this, t("Updating…", "Memperbarui…"), Intent(this, MainActivity::class.java)))
        if (running) return START_NOT_STICKY
        running = true
        awake.acquire(30 * 60 * 1000L)
        val installed = packageManager.getPackageInfo(packageName, 0).longVersionCode
        scope.launch {
            runCatching {
                val newest = latest()
                if (newest == null || newest.first <= installed) {
                    Updater.status = "${t("Up to date", "Sudah terbaru")} ($installed)"
                    Updater.busy = false
                } else {
                    Updater.status = "${t("Downloading", "Mengunduh")} build ${newest.first}…"
                    install(this@UpdateService, newest.second)
                }
            }.onFailure {
                Updater.status = "${t("Failed", "Gagal")}: ${it.message}"
                Updater.busy = false
            }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (awake.isHeld) awake.release()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

/** The answer of the installer, which also arrives when the app is closed. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                Updater.confirm = confirm
                Updater.status = t("Tap to install", "Ketuk untuk pasang")
                notifications.notify(CONFIRM, notice(context, t("Tap to install the update", "Ketuk untuk memasang update"), confirm))
                // Opens at once if the app is on screen. If not, the notification stays.
                runCatching { context.startActivity(confirm) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Updater.confirm = null
                Updater.status = t("Installed", "Terpasang")
                notifications.cancel(CONFIRM)
            }
            else -> {
                Updater.confirm = null
                Updater.status = "${t("Failed", "Gagal")}: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"
                notifications.cancel(CONFIRM)
            }
        }
        Updater.busy = false
    }
}

@Composable
fun UpdateItem() {
    val context = LocalContext.current
    val installed = remember { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }

    fun start() {
        Updater.busy = true
        Updater.status = t("Checking…", "Mengecek…")
        runCatching { context.startForegroundService(Intent(context, UpdateService::class.java)) }.onFailure {
            Updater.status = "${t("Failed", "Gagal")}: ${it.message}"
            Updater.busy = false
        }
    }
    // The update runs with or without this permission; it is for the notification.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    fun check() {
        Updater.confirm?.let {
            runCatching { context.startActivity(it) }
            Updater.confirm = null
            return
        }
        if (Updater.busy) return
        if (!context.packageManager.canRequestPackageInstalls()) {
            Updater.status = t("Allow installs first", "Izinkan pemasangan dulu")
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            runCatching { context.startActivity(settings) }.onFailure { Updater.status = t("Grant access with ADB (appops)", "Beri izin lewat ADB (appops)") }
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        else start()
    }

    // Small and plain, so it does not look like one of the programs.
    Column(Modifier.clickable { check() }.padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(t("Check for updates", "Cek update"), color = Color(0xff4da8ff), fontSize = 12.sp)
        Text(Updater.status ?: "${t("Version", "Versi")} $installed", color = Color.Gray, fontSize = 10.sp, textAlign = TextAlign.Center)
    }
}
