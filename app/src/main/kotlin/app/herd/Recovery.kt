package app.herd

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise

private val MapMuscles = listOf(
    "Neck", "Traps", "Front Delts", "Side Delts", "Rear Delts", "Chest", "Upper Back", "Lats", "Lower Back",
    "Biceps", "Triceps", "Forearms", "Core", "Obliques", "Hip Flexors", "Glutes", "Abductors", "Adductors",
    "Quads", "Hamstrings", "Calves", "Tibialis",
)

@Composable
fun RecoveryPanel(history: List<Record>, exercises: List<Exercise>) {
    val byId = exercises.associateBy { it.id }
    val now = System.currentTimeMillis()
    val hours = mutableMapOf<String, Long>()
    for (record in history) for (step in record.items) {
        if (step.sets.none { it.type != "W" }) continue
        val ago = (now - record.end) / 3600000
        for (m in byId[step.id]?.muscles.orEmpty()) if (m.share >= 0.5f) hours[m.name] = minOf(ago, hours[m.name] ?: ago)
    }
    val tired = Color(0xFFE5484D)
    val half = Color(0xFFF5A524)
    val ready = Color(0xFF30A46C)
    val resting = MapMuscles.count { (hours[it] ?: 48) < 48 }
    Fold(tr("Muscle recovery", "Pemulihan otot"), if (resting == 0) tr("All muscles ready", "Semua otot siap") else tr("$resting muscles still recovering", "$resting otot masih pulih")) {
        // The body of the animations, drawn by motions/thumbs.py during the build.
        Row(Modifier.fillMaxWidth()) {
            for (side in listOf("front", "back")) Box(Modifier.weight(1f).aspectRatio(0.5f)) {
                Picture("recovery-$side", Modifier.fillMaxSize(), scale = ContentScale.Crop)
                for (muscle in MapMuscles) {
                    val ago = hours[muscle]
                    val color = if (ago == null || ago >= 48) ready else if (ago >= 24) half else tired
                    Picture("recovery-$side-$muscle", Modifier.fillMaxSize(), tint = color, scale = ContentScale.Crop)
                }
            }
        }
        Text(tr("Red: under 24 h · Yellow: 24–48 h · Green: ready", "Merah: di bawah 24 jam · Kuning: 24–48 jam · Hijau: siap"), color = Quiet, fontSize = 12.sp)
        Text(tr("An estimate from your log, not a medical measure.", "Perkiraan dari catatan latihan, bukan ukuran medis."), color = Quiet, fontSize = 12.sp)
    }
}
