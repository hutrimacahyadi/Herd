package app.herd

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private class Badge(val name: String, val goal: String, val now: Double, val need: Double)

@Composable
fun BadgePanel(history: List<Record>) {
    val count = history.size.toDouble()
    val weeks = streak(history.map { it.day() }.toSet()).toDouble()
    val kg = history.sumOf { r ->
        r.items.filter { it.mode == "" }.sumOf { step ->
            step.sets.filter { it.type != "W" }.sumOf {
                (it.kg.replace(',', '.').toDoubleOrNull() ?: 0.0) * (it.reps.toIntOrNull() ?: 0)
            }
        }
    }
    val badges = listOf(
        Badge(tr("First step", "Langkah pertama"), tr("1 workout", "1 latihan"), count, 1.0),
        Badge(tr("Regular", "Rutin"), tr("10 workouts", "10 latihan"), count, 10.0),
        Badge(tr("Tough", "Tangguh"), tr("50 workouts", "50 latihan"), count, 50.0),
        Badge(tr("Legend", "Legenda"), tr("100 workouts", "100 latihan"), count, 100.0),
        Badge(tr("Consistent", "Konsisten"), tr("4-week streak", "Streak 4 minggu"), weeks, 4.0),
        Badge(tr("Strong bull", "Banteng kuat"), tr("Lift 10 tons", "Total angkatan 10 ton"), kg, 10000.0),
        Badge(tr("Herd leader", "Pemimpin kawanan"), tr("Lift 100 tons", "Total angkatan 100 ton"), kg, 100000.0),
    )
    var picked by remember { mutableStateOf<Int?>(null) }
    Panel {
        Text(tr("Badges", "Lencana") + " ${badges.count { it.now >= it.need }}/${badges.size}", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        // Four medals a row; the ring shows how far along each one is.
        for (row in badges.indices.chunked(4)) Row(Modifier.fillMaxWidth()) {
            for (i in row) {
                val b = badges[i]
                val part = (b.now / b.need).toFloat().coerceIn(0f, 1f)
                val track = Mist
                Column(Modifier.weight(1f).clickable { picked = if (picked == i) null else i }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(48.dp).drawBehind {
                            if (part >= 1f) drawCircle(Cobalt) else {
                                val ring = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                                drawCircle(track, size.minDimension / 2 - ring.width / 2, style = ring)
                                if (part > 0f) drawArc(Cobalt, -90f, 360 * part, false, Offset(ring.width / 2, ring.width / 2), Size(size.width - ring.width, size.height - ring.width), style = ring)
                            }
                        },
                        Alignment.Center,
                    ) {
                        Text(if (part >= 1f) "✓" else "${(part * 100).toInt()}%", color = if (part >= 1f) Color.White else Quiet, fontSize = 12.sp)
                    }
                    Text(b.name, color = if (picked == i) Accent else Ink, fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        picked?.let { Text("${badges[it].name}: ${badges[it].goal}", color = Quiet, fontSize = 13.sp) }
    }
}
