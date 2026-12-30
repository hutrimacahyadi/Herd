package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    val next = badges.filter { it.now < it.need }.maxByOrNull { it.now / it.need }
    val won = badges.count { it.now >= it.need }
    Block {
        if (next != null) {
            Text(tr("Next badge: ${next.name}", "Lencana berikutnya: ${next.name}"), color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Black)
            Box(Modifier.fillMaxWidth().height(10.dp).background(Mist, CircleShape)) {
                Box(Modifier.fillMaxWidth((next.now / next.need).toFloat()).fillMaxHeight().background(Primary, CircleShape))
            }
            Text(next.goal, color = Quiet, fontSize = 13.sp)
        }
        FoldRow(tr("All badges", "Semua lencana"), tr("$won of ${badges.size} earned", "$won dari ${badges.size} didapat")) {
            for (badge in badges) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(badge.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(badge.goal, color = Quiet, fontSize = 13.sp)
                }
                if (badge.now >= badge.need) Glyph(Icon.CHECK, Accent)
                else Text("${(badge.now / badge.need * 100).toInt()}%", color = Quiet, fontSize = 14.sp)
            }
        }
    }
}
