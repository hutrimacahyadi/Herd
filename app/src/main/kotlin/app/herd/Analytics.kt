package app.herd

import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.Wearable
import java.time.LocalDate
import kotlin.math.roundToInt

private val Burn = Color(0xfff2762e)

/** Totals for a week, a month or all time, and the weekly goal for calories burned. */
@Composable
fun Analytics(saved: SharedPreferences, history: List<Record>) {
    var range by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val trained = history.filter { it.items.isNotEmpty() }

    var goal by remember { mutableIntStateOf(saved.getInt("burnGoal", 1500)) }
    var setting by remember { mutableStateOf(false) }
    val burned = trained.filter { it.day().week() == today.week() }.sumOf { it.kcal }
    Block {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(tr("Calories burned this week", "Kalori terbakar minggu ini"), color = Quiet, fontSize = 13.sp)
                Text("$burned / $goal kcal", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text(
                    if (burned >= goal) tr("Goal reached 🎉", "Target tercapai 🎉") else tr("${goal - burned} kcal to go", "Kurang ${goal - burned} kcal"),
                    color = Quiet, fontSize = 13.sp,
                )
            }
            Canvas(Modifier.size(76.dp)) {
                val line = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                val box = Size(size.width - line.width, size.height - line.width)
                val corner = Offset(line.width / 2, line.width / 2)
                drawArc(Burn.copy(alpha = 0.15f), 0f, 360f, false, corner, box, style = line)
                drawArc(Burn, -90f, 360f * (burned / goal.toFloat()).coerceAtMost(1f), false, corner, box, style = line)
            }
        }
        Action(if (setting) tr("Done", "Selesai") else tr("Set calorie goal", "Atur target kalori"), Modifier.fillMaxWidth(), Style.NEUTRAL) { setting = !setting }
        Reveal(setting) {
            Stepper(tr("Weekly goal (kcal)", "Target mingguan (kcal)"), goal, 100, 100) {
                goal = it
                saved.edit().putInt("burnGoal", it).apply()
            }
        }
    }

    Segmented(listOf(tr("Week", "Minggu"), tr("Month", "Bulan"), tr("All time", "Semua")), range, Card) { range = it }

    // Each point of the chart is a day, or a month for all time.
    val labels: List<LocalDate> = when (range) {
        0 -> (6L downTo 0L).map { today.minusDays(it) }
        1 -> (29L downTo 0L).map { today.minusDays(it) }
        else -> (11L downTo 0L).map { today.minusMonths(it).withDayOfMonth(1) }
    }
    fun inside(r: Record, point: LocalDate) = if (range == 2) r.day().withDayOfMonth(1) == point else r.day() == point
    val shown = if (range == 2) trained else trained.filter { it.day() >= labels.first() }
    val minutes = labels.map { point -> shown.filter { inside(it, point) }.sumOf { it.end - it.start } / 60000f }
    var picked by remember(range) { mutableIntStateOf(labels.lastIndex) }
    val top = maxOf(minutes.max(), 1f)

    Block {
        val day = labels[picked]
        Text(if (range == 2) "${day.monthValue}/${day.year}" else "${day.dayOfMonth}/${day.monthValue}", color = Quiet, fontSize = 13.sp)
        Text(tr("${minutes[picked].roundToInt()} minutes", "${minutes[picked].roundToInt()} menit"), color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Canvas(Modifier.fillMaxWidth().height(130.dp).pointerInput(range) {
            detectTapGestures { picked = (it.x / size.width * labels.lastIndex).roundToInt().coerceIn(0, labels.lastIndex) }
        }) {
            val pad = 6.dp.toPx()
            val at = minutes.mapIndexed { i, v ->
                Offset(pad + (size.width - pad * 2) * i / labels.lastIndex, size.height - pad - (size.height - pad * 2) * v / top)
            }
            val line = Path().apply { moveTo(at[0].x, at[0].y); at.drop(1).forEach { lineTo(it.x, it.y) } }
            val area = Path().apply { addPath(line); lineTo(at.last().x, size.height); lineTo(at[0].x, size.height); close() }
            drawPath(area, Brush.verticalGradient(listOf(Primary.copy(alpha = 0.22f), Color.Transparent)))
            drawPath(line, Primary, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            drawLine(Primary.copy(alpha = 0.35f), Offset(at[picked].x, 0f), Offset(at[picked].x, size.height), 1.dp.toPx())
            drawCircle(Color.White, 6.dp.toPx(), at[picked])
            drawCircle(Primary, 6.dp.toPx(), at[picked], style = Stroke(3.dp.toPx()))
        }
    }

    val count = shown.size
    val beats = shown.map { it.bpm }.filter { it > 0 }
    val volume = shown.sumOf { r ->
        r.items.filter { it.mode == "" }.sumOf { s ->
            s.sets.filter { it.type != "W" }.sumOf { (it.kg.replace(',', '.').toDoubleOrNull() ?: 0.0) * (it.reps.toIntOrNull() ?: 0) }
        }
    }.toLong()
    val stats = listOf(
        tr("Workouts", "Latihan") to "$count",
        tr("Average time", "Rata-rata waktu") to (if (count == 0) "–" else "${shown.sumOf { it.end - it.start } / 60000 / count} " + tr("minutes", "menit")),
        "Volume" to "$volume kg",
        tr("Sets", "Set") to "${shown.sumOf { r -> r.items.sumOf { it.sets.size } }}",
        tr("Calories", "Kalori") to "${shown.sumOf { it.kcal }} kcal",
        tr("Average heart rate", "Rata-rata bpm") to (if (beats.isEmpty()) "–" else "${beats.average().roundToInt()} bpm"),
    )
    stats.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, value) in pair) Column(
                Modifier.weight(1f).background(Card, RoundedCornerShape(16.dp)).border(1.dp, Mist, RoundedCornerShape(16.dp)).padding(14.dp),
            ) {
                Text(label, color = Quiet, fontSize = 12.sp)
                Text(value, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
        }
    }
    Text(tr("Records per exercise", "Rekor per latihan"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
}

/** The name of the Wear OS watch that is connected now. */
@Composable
fun WatchRow() {
    val context = LocalContext.current
    var watch by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        Wearable.getNodeClient(context).connectedNodes.addOnSuccessListener { nodes ->
            watch = nodes.joinToString { it.displayName }
        }.addOnFailureListener { watch = "" }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(tr("Wear OS watch", "Jam Wear OS"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(
            when (watch) {
                null -> tr("Looking…", "Mencari…")
                "" -> tr("No watch connected", "Tidak ada jam tersambung")
                else -> tr("Connected: $watch", "Tersambung: $watch")
            },
            color = Quiet, fontSize = 13.sp,
        )
    }
}
