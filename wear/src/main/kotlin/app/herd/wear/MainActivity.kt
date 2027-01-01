package app.herd.wear

import android.content.Intent
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import org.json.JSONObject
import kotlinx.coroutines.delay
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val needed = listOfNotNull(
    if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else "android.permission.BODY_SENSORS",
    "android.permission.ACTIVITY_RECOGNITION",
    if (Build.VERSION.SDK_INT >= 33) "android.permission.POST_NOTIFICATIONS" else null,
).toTypedArray()

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra("workout")) Live.reopen++
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        Solo.load(this)
        getSharedPreferences("solo", MODE_PRIVATE).getString("lang", null)?.let { Lang = it }
        setContent {
            val service = Intent(this, WorkoutService::class.java)
            fun allowed() = needed.take(2).all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
            val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                if (allowed()) startForegroundService(service)
            }
            fun record() {
                if (allowed()) startForegroundService(service) else ask.launch(needed)
            }
            val state = phoneState()
            val solo = Solo.text
            val workout = state?.getLong("start") ?: 0L
            // The workout that the watch already follows, so Stop is not undone at once.
            var followed by rememberSaveable { mutableStateOf(0L) }
            LaunchedEffect(workout, solo == null) {
                if (solo != null) return@LaunchedEffect
                if (workout != 0L && workout != followed) {
                    followed = workout
                    if (!Live.running) record()
                } else if (workout == 0L && followed != 0L) {
                    followed = 0L
                    stopService(service)
                }
            }
            // Home can be shown over a running workout, which keeps going.
            var home by rememberSaveable { mutableStateOf(false) }
            var soloAt by rememberSaveable { mutableStateOf(0) }
            val running = solo != null || Live.running
            LaunchedEffect(running, solo == null) {
                if (!running) home = false
                if (solo == null) soloAt = 0
            }
            LaunchedEffect(Live.reopen) { if (Live.reopen > 0) home = false }
            val paused = solo != null && JSONObject(solo).optLong("pausedAt") > 0
            LaunchedEffect(paused, Live.running) {
                if (solo != null && Live.running) startService(Intent(service).putExtra("pause", paused))
            }
            val restEnd = solo?.let { JSONObject(it).getLong("restEnd") } ?: 0L
            LaunchedEffect(restEnd, Live.running) {
                if (solo != null && Live.running) startService(Intent(service).putExtra("restEnd", restEnd))
            }
            // With sync on, the phone gets a moment to start the workout. If it does not, the watch runs it alone.
            var asked by remember { mutableStateOf<Pair<Int, Day>?>(null) }
            val phoneStart by rememberUpdatedState(workout)
            LaunchedEffect(asked) {
                val (program, day) = asked ?: return@LaunchedEffect
                toPhone(this@MainActivity, "start:$program")
                delay(3000)
                if (phoneStart == 0L) Solo.begin(this@MainActivity, day)
                asked = null
            }
            if (asked != null) Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                Text(t("Starting…", "Memulai…"), color = Color.White, fontSize = 16.sp)
            }
            else if (solo != null && !home) SoloScreen(solo, soloAt, { soloAt = it }, { home = true }) { stopService(service) }
            else if (solo == null && Live.running && !home) Session(state, { home = true }) { stopService(service) }
            else Days(if (running) ({ home = false }) else null) { program, day, sync ->
                if (running) {
                    // One workout at a time.
                    Toast.makeText(this, t("Finish the current workout first", "Selesaikan latihan yang berjalan dulu"), Toast.LENGTH_SHORT).show()
                    home = false
                }
                else if (!sync && day.moves.isNotEmpty()) Solo.begin(this, day)
                else if (workout == 0L) {
                    // An older phone app sends no exercises, so only the phone can start those.
                    if (day.moves.isEmpty()) toPhone(this, "start:$program") else asked = program to day
                }
                if (!running) record()
            }
        }
    }
}
