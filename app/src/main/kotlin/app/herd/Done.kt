package app.herd

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) = Column(
    modifier.background(Card, RoundedCornerShape(20.dp)).padding(vertical = 16.dp, horizontal = 8.dp),
    Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
) {
    Text(value, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    Text(label, color = Quiet, fontSize = 12.sp, maxLines = 1)
}

@Composable
fun DoneScreen(record: Record, notes: List<String>, exercises: List<Exercise>, saved: SharedPreferences, onClose: () -> Unit) {
    val context = LocalContext.current
    var connected by remember { mutableStateOf(Health.allowed(context) && saved.getBoolean("health", false)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Health.allowed(context)) {
            saved.edit().putBoolean("health", true).apply()
            connected = true
            Health.write(context, record)
        }
    }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Mist).pointerInput(Unit) {}.safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Box(Modifier.size(88.dp).clip(RoundedCornerShape(26.dp)).background(Primary), Alignment.Center) {
                // The launcher foreground has wide margins, so it is drawn larger than its box.
                Image(painterResource(R.drawable.ic_logo), "Herd", Modifier.requiredSize(148.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Workout done", "Latihan selesai"), color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(record.name, color = Quiet, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
            val seconds = (record.end - record.start) / 1000
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Tile(tr("Time", "Waktu"), if (seconds >= 3600) "${seconds / 3600}h ${seconds / 60 % 60}m" else if (seconds >= 60) "${seconds / 60}m" else "${seconds}s", Modifier.weight(1f))
                Tile(tr("Lifted (kg)", "Beban (kg)"), "%,d".format(record.volume().toLong()), Modifier.weight(1f))
                Tile("Set", "${record.items.sumOf { it.sets.size }}", Modifier.weight(1f))
            }
            if (record.bpm > 0) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Tile(tr("Average bpm", "Rata-rata bpm"), "${record.bpm}", Modifier.weight(1f))
                Tile(tr("Highest bpm", "Bpm tertinggi"), "${record.maxBpm}", Modifier.weight(1f))
                Tile("kcal", "${record.kcal}", Modifier.weight(1f))
            }
            for (note in notes) Text("🏆 $note", color = Accent, fontSize = 14.sp, textAlign = TextAlign.Center)
            Panel {
                Text(tr("Share your workout", "Bagikan latihanmu"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(tr("Add your numbers to a photo.", "Tempel hasil latihan di fotomu."), color = Quiet, fontSize = 13.sp)
                ShareButton(record, exercises)
            }
            if (android.os.Build.VERSION.SDK_INT >= 34 && !connected) Panel {
                Text("Health Connect", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(tr("Send this and later workouts to Health Connect.", "Kirim latihan ini dan berikutnya ke Health Connect."), color = Quiet, fontSize = 13.sp)
                Action(tr("Connect", "Sambungkan"), Modifier.fillMaxWidth()) {
                    ask.launch(arrayOf("android.permission.health.WRITE_EXERCISE") + WatchPermissions)
                }
            }
        }
        Action(tr("Done", "Selesai"), Modifier.fillMaxWidth().padding(top = 16.dp), Style.PRIMARY, onClick = onClose)
    }
}
