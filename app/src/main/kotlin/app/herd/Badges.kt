package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private class Badge(val name: String, val goal: String, val now: Double, val need: Double, val art: Int) {
    val part get() = (now / need).toFloat().coerceIn(0f, 1f)
}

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
        Badge(tr("First step", "Langkah pertama"), tr("1 workout", "1 latihan"), count, 1.0, 0),
        Badge(tr("Regular", "Rutin"), tr("10 workouts", "10 latihan"), count, 10.0, 1),
        Badge(tr("Tough", "Tangguh"), tr("50 workouts", "50 latihan"), count, 50.0, 2),
        Badge(tr("Legend", "Legenda"), tr("100 workouts", "100 latihan"), count, 100.0, 3),
        Badge(tr("Consistent", "Konsisten"), tr("4-week streak", "Streak 4 minggu"), weeks, 4.0, 4),
        Badge(tr("Strong bull", "Banteng kuat"), tr("Lift 10 tons", "Total angkatan 10 ton"), kg, 10000.0, 5),
        Badge(tr("Herd leader", "Pemimpin kawanan"), tr("Lift 100 tons", "Total angkatan 100 ton"), kg, 100000.0, 6),
    )
    val next = badges.filter { it.now < it.need }.maxByOrNull { it.now / it.need }
    val won = badges.count { it.now >= it.need }
    var picked by remember { mutableStateOf<Int?>(null) }
    val shown = picked?.let { badges[it] } ?: next ?: badges.last()
    Block {
        Text(tr("Badges · $won of ${badges.size}", "Lencana · $won dari ${badges.size}"), color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Black)
        Text(
            if (shown.part < 1f) "${shown.name} · ${shown.goal} · ${(shown.part * 100).toInt()}%" else "${shown.name} · ${shown.goal} ✓",
            color = Quiet, fontSize = 13.sp,
        )
        badges.indices.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                for (i in row) Sticker(badges[i], i == picked, Modifier.weight(1f).press { picked = i })
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A tilted sticker. An earned one is bright; the others are faded, with a little bar. */
@Composable
private fun Sticker(badge: Badge, chosen: Boolean, modifier: Modifier) {
    val won = badge.part >= 1f
    val emoji = listOf("👟", "🔁", "💪", "👑", "🔥", "🐂", "🏆")[badge.art]
    val tint = Color(listOf(0xffd8f5e3, 0xffdbeafe, 0xffede4ff, 0xfffff0c2, 0xffffe1d6, 0xffffdde6, 0xffd9e8ff)[badge.art])
    val tilt by animateFloatAsState(if (chosen) 0f else if (badge.art % 2 == 0) -6f else 6f, spring(dampingRatio = 0.4f), label = "tilt")
    Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).rotate(tilt).background(if (won) tint else Mist, RoundedCornerShape(22.dp))
                .border(3.dp, if (chosen) Primary else Color.White, RoundedCornerShape(22.dp))
                .semantics { contentDescription = badge.name },
            Alignment.Center,
        ) { Text(emoji, Modifier.alpha(if (won) 1f else 0.35f), fontSize = 30.sp) }
        Text(badge.name, color = if (won) Ink else Quiet, fontSize = 11.sp, maxLines = 2, textAlign = TextAlign.Center, lineHeight = 13.sp)
        if (!won) Box(Modifier.width(36.dp).height(4.dp).background(Mist, CircleShape)) {
            Box(Modifier.fillMaxWidth(badge.part).fillMaxHeight().background(Primary, CircleShape))
        }
    }
}
