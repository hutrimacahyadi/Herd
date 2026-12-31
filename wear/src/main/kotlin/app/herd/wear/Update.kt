package app.herd.wear

import android.app.PendingIntent
import android.content.*
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

private const val RESULT = "app.herd.wear.INSTALL"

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
    val id = installer.createSession(params)
    installer.openSession(id).use { session ->
        session.openWrite("herd.apk", 0, -1).use { out ->
            open(url).inputStream.use { it.copyTo(out) }
            session.fsync(out)
        }
        val intent = Intent(RESULT).setPackage(context.packageName)
        // Mutable, because the installer adds the result to it.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
    }
}

@Composable
fun UpdateItem() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed = remember { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }
    var status by remember { mutableStateOf("Versi $installed") }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        @Suppress("DEPRECATION")
                        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                        status = "Konfirmasi pemasangan"
                        context.startActivity(confirm)
                    }
                    PackageInstaller.STATUS_SUCCESS -> status = "Terpasang"
                    else -> status = "Gagal: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"
                }
                busy = false
            }
        }
        val filter = IntentFilter(RESULT)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver, filter)
        onDispose { context.unregisterReceiver(receiver) }
    }

    Item("Cek update", status) {
        if (busy) return@Item
        if (!context.packageManager.canRequestPackageInstalls()) {
            status = "Izinkan pemasangan dulu"
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            runCatching { context.startActivity(settings) }.onFailure { status = "Beri izin lewat ADB (appops)" }
            return@Item
        }
        busy = true
        status = "Mengecek…"
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val newest = latest()
                    if (newest == null || newest.first <= installed) false
                    else {
                        withContext(Dispatchers.Main) { status = "Mengunduh build ${newest.first}…" }
                        install(context, newest.second)
                        true
                    }
                }
            }.onSuccess { found ->
                if (!found) {
                    status = "Sudah versi terbaru ($installed)"
                    busy = false
                }
            }.onFailure {
                status = "Gagal: ${it.message}"
                busy = false
            }
        }
    }
}
