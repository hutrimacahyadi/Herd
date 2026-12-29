package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    Panel {
        Text(tr("Badges", "Lencana") + " ${badges.count { it.now >= it.need }}/${badges.size}", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        for (b in badges) {
            val won = b.now >= b.need
            Row(Modifier.fillMaxWidth().background(if (won) Cobalt else Mist, RoundedCornerShape(12.dp)).padding(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(b.name, color = if (won) Color.White else Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(b.goal, color = if (won) Color.White else Quiet, fontSize = 12.sp)
                }
                Text(if (won) "✓" else "${(b.now / b.need * 100).toInt()}%", color = if (won) Color.White else Quiet)
            }
        }
    }
}
