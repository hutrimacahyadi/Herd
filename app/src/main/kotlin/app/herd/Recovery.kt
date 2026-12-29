package app.herd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise

/** muscle, x, y, width, height on a 200 x 200 grid: front on the left, back on the right. Left halves are mirrored. */
private val Parts = """
Neck,44,22,12,8;Front Delts,30,32,10,14;Side Delts,23,34,6,14;Chest,41,32,8,20;Biceps,23,50,9,24;Forearms,18,76,9,28;
Core,43,55,7,36;Obliques,36,55,6,30;Hip Flexors,37,88,10,9;Quads,34,99,11,46;Adductors,46,101,3,30;Tibialis,36,150,9,40;
Traps,140,24,9,20;Rear Delts,127,32,11,14;Upper Back,139,46,10,14;Lats,134,61,11,22;Lower Back,142,84,8,14;Triceps,121,48,10,26;
Forearms,117,76,9,28;Glutes,135,100,14,20;Abductors,129,100,5,20;Hamstrings,134,123,14,32;Calves,135,159,12,32
""".trim().split(';').map { it.trim().split(',') }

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
    val colors = Parts.associate { (name) ->
        val ago = hours[name]
        name to if (ago == null || ago >= 48) ready else if (ago >= 24) half else tired
    }
    val skin = Quiet.copy(alpha = 0.35f)
    Panel {
        Text(tr("Muscle recovery", "Pemulihan otot"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val u = size.width / 200
            fun box(color: Color, x: Float, y: Float, w: Float, h: Float) =
                drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(minOf(w, h) * u / 2))
            for (center in listOf(50f, 150f)) box(skin, center - 9, 2f, 18f, 19f)
            for ((name, x, y, w, h) in Parts) {
                val left = x.toFloat()
                val center = if (left < 100) 50f else 150f
                val color = colors.getValue(name)
                box(color, left, y.toFloat(), w.toFloat(), h.toFloat())
                box(color, 2 * center - left - w.toFloat(), y.toFloat(), w.toFloat(), h.toFloat())
            }
        }
        Text(tr("Red: under 24 h · Yellow: 24–48 h · Green: ready", "Merah: di bawah 24 jam · Kuning: 24–48 jam · Hijau: siap"), color = Quiet, fontSize = 12.sp)
        Text(tr("An estimate from your log, not a medical measure.", "Perkiraan dari catatan latihan, bukan ukuran medis."), color = Quiet, fontSize = 12.sp)
    }
}
