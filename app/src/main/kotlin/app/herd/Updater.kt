package app.herd

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URL

/** Looks for a newer release, downloads it and hands it to Android to install. */
object Updater {
    var label by mutableStateOf("Check for updates")
        private set
    private var apk: String? = null
    private var busy = false
    private val scope = CoroutineScope(Dispatchers.IO)

    fun check() = work("Checking", "Could not check. Tap to retry") {
        val address = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"
        val release = JSONObject(URL(address).readText())
        val build = release.getString("tag_name").removePrefix("build-").toInt()
        apk = if (build > BuildConfig.VERSION_CODE) {
            release.getJSONArray("assets").getJSONObject(0).getString("browser_download_url")
        } else null
        label = if (apk != null) "Update to build $build" else "Up to date. Tap to check again"
    }

    fun tap(context: Context) {
        val address = apk ?: return check()
        val app = context.applicationContext
        work("Downloading", "Update failed. Tap to retry") {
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

@Composable
fun UpdateBar() {
    val context = LocalContext.current
    Chip(Updater.label, false, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), idle = Color.White) {
        Updater.tap(context)
    }
}
