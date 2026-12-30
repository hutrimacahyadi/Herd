package app.herd.wear

import android.content.Intent
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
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
            val workout = state?.getLong("start") ?: 0L
            // The workout that the watch already follows, so Stop is not undone at once.
            var followed by rememberSaveable { mutableStateOf(0L) }
            LaunchedEffect(workout) {
                if (workout != 0L && workout != followed) {
                    followed = workout
                    if (!Live.running) record()
                } else if (workout == 0L && followed != 0L) {
                    followed = 0L
                    stopService(service)
                }
            }
            if (Live.running) Session(state) { stopService(service) }
            else Days { program ->
                if (workout == 0L && program >= 0) toPhone(this, "start:$program")
                record()
            }
        }
    }
}
