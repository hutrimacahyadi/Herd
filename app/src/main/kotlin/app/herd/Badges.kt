package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            Medal(shown, Modifier.size(128.dp))
            Text(shown.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(shown.goal + if (shown.part < 1f) " · ${(shown.part * 100).toInt()}%" else " ✓", color = Quiet, fontSize = 13.sp)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            badges.forEachIndexed { i, badge ->
                Medal(badge, Modifier.size(60.dp).press { picked = i })
            }
        }
    }
}

/** A drawn medal: in color once earned, grey with a ring that fills until then. */
@Composable
private fun Medal(badge: Badge, modifier: Modifier) {
    val pop by animateFloatAsState(badge.part, tween(600), label = "ring")
    Canvas(modifier.semantics { contentDescription = badge.name }) {
        val u = size.minDimension / 100
        val won = badge.part >= 1f
        val colors = listOf(0xff2fbf71, 0xff2f8fe8, 0xff8a5cf6, 0xfff2a51a, 0xfff2603b, 0xffd63c5e, 0xff0f3d6e)
        val face = if (won) Color(colors[badge.art]) else Color(0xffaab3bf)
        fun at(x: Int, y: Int) = Offset(x * u, y * u)
        fun shape(color: Color, vararg p: Int) = drawPath(Path().apply {
            moveTo(p[0] * u, p[1] * u)
            for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u)
            close()
        }, color)
        drawCircle(face.copy(alpha = 0.25f), 48 * u, at(50, 50))
        drawArc(face, -90f, 360f * pop, false, at(5, 5), Size(90 * u, 90 * u), style = Stroke(6 * u, cap = StrokeCap.Round))
        drawCircle(face, 36 * u, at(50, 50))
        val w = Color.White
        when (badge.art) {
            0 -> { shape(w, 38, 28, 70, 38, 38, 50); drawLine(w, at(37, 27), at(37, 74), 5 * u, StrokeCap.Round) }
            1 -> {
                drawLine(w, at(32, 50), at(68, 50), 6 * u)
                for (x in listOf(34, 66)) drawLine(w, at(x, 36), at(x, 64), 9 * u, StrokeCap.Round)
            }
            2 -> shape(w, 50, 26, 72, 34, 68, 60, 50, 75, 32, 60, 28, 34)
            3 -> shape(w, 29, 36, 41, 48, 50, 30, 59, 48, 71, 36, 66, 68, 34, 68)
            4 -> { shape(w, 52, 24, 68, 48, 67, 64, 50, 75, 33, 64, 33, 49, 43, 55); shape(face, 50, 52, 58, 64, 50, 72, 42, 64) }
            else -> {
                shape(w, 26, 30, 38, 42, 62, 42, 74, 30, 72, 50, 62, 52, 56, 72, 44, 72, 38, 52, 28, 50)
                for (x in listOf(44, 56)) drawCircle(face, 3 * u, at(x, 55))
                if (badge.art == 6) shape(w, 40, 36, 38, 22, 45, 28, 50, 20, 55, 28, 62, 22, 60, 36)
            }
        }
    }
}
