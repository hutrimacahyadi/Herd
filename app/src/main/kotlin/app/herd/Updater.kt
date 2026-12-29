package app.herd

import android.app.PendingIntent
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

    fun tap(context: Context) {
        val address = apk ?: return check()
        val app = context.applicationContext
        work("Downloading", "Retry update") {
            val installer = app.packageManager.packageInstaller
            val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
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

    private fun work(doing: String, failed: String, block: () -> Unit) {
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
            }
        }
    }
}

/** Android asks the person to confirm the install. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1) != PackageInstaller.STATUS_PENDING_USER_ACTION) return
        @Suppress("DEPRECATION")
        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
