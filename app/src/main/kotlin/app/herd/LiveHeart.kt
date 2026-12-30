package app.herd

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable

/** Heart rate and calories sent by the watch app. Hidden when the watch is silent. */
@Composable
fun LiveHeart(now: Long) {
    val context = LocalContext.current
    var reading by remember { mutableStateOf("" to 0L) }
    DisposableEffect(Unit) {
        val listener = MessageClient.OnMessageReceivedListener {
            if (it.path == "/herd/live") reading = String(it.data) to System.currentTimeMillis()
        }
        val client = Wearable.getMessageClient(context)
        client.addListener(listener)
        onDispose { client.removeListener(listener) }
    }
    val parts = reading.first.split(",")
    if (parts.size == 2 && now - reading.second < 15000) {
        val bpm = if (parts[0] == "0") "–" else parts[0]
        Text("♥ $bpm bpm · ${parts[1]} kcal", color = Danger, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}
