package app.herd.wear

import android.content.Intent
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
            fun toggle() {
                if (Live.running) stopService(service) else if (allowed()) startForegroundService(service) else ask.launch(needed)
            }
            if (!Live.running) Days(::toggle)
            else Column(Modifier.fillMaxSize().background(Color.Black), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("♥ ${if (Live.bpm > 0) Live.bpm else "–"}", color = Color.White, fontSize = 40.sp)
                Text("${Live.kcal} kcal", color = Color.LightGray, fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                Button(
                    ::toggle,
                    Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xff1275d2), contentColor = Color.White),
                ) { Text("Stop") }
            }
        }
    }
}
