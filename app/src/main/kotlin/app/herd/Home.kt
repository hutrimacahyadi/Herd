package app.herd

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private fun String.kg() = replace(',', '.').toDoubleOrNull() ?: 0.0
private fun LocalDate.short() = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
private fun List<Record>.volume() = sumOf { r ->
    r.items.filter { it.mode == "" }.sumOf { s -> s.sets.filter { it.type != "W" }.sumOf { it.kg.kg() * it.reps.kg() } }
}
private fun List<Record>.sets() = sumOf { r -> r.items.sumOf { s -> s.sets.count { it.type != "W" } } }

private class Today(val index: Int?, val note: String)

/**
 * Programs named after a weekday ("Mon · Upper A") follow that schedule.
 * Without one, the program after the last finished one is next.
 */
private fun today(programs: List<Program>, history: List<Record>, date: LocalDate): Today {
    val ready = programs.indices.filter { programs[it].steps.isNotEmpty() }
    if (ready.isEmpty()) return Today(null, "No program yet")
    // A workout finished today stays on the dashboard.
    val done = history.lastOrNull { it.day() == date }
    if (done != null) return Today(ready.find { programs[it].name == done.name }, "Done today")
    val scheduled = ready.filter { i -> (0L..6L).any { programs[i].name.startsWith(date.plusDays(it).short()) } }
    if (scheduled.isNotEmpty()) {
        scheduled.find { programs[it].name.startsWith(date.short()) }?.let { return Today(it, "Scheduled today") }
        val next = (1L..6L).firstNotNullOf { ahead -> scheduled.find { programs[it].name.startsWith(date.plusDays(ahead).short()) } }
        return Today(null, "Rest day. Next: ${programs[next].name}")
    }
    val last = history.asReversed().firstNotNullOfOrNull { r -> ready.find { programs[it].name == r.name } }
    return Today(if (last == null) ready.first() else ready[(ready.indexOf(last) + 1) % ready.size], "Next in line")
}

@Composable
private fun Heading(text: String) = Text(text, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Number(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Text(label, color = Quiet, fontSize = 12.sp)
    Text(value, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Bar(part: Float) = Box(Modifier.fillMaxWidth().height(10.dp).background(Mist, CircleShape)) {
    Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().background(Cobalt, CircleShape))
}

@Composable
fun HomeScreen(
    saved: SharedPreferences, history: List<Record>, programs: List<Program>, exercises: List<Exercise>,
    onStart: (Int) -> Unit, onPrograms: () -> Unit, modifier: Modifier, padding: PaddingValues,
) {
    val names = remember(exercises) { exercises.associate { it.id to it.name } }
    val trained = history.filter { it.items.isNotEmpty() }
    val date = LocalDate.now()
    val plan = today(programs, trained, date)
    val program = plan.index?.let { programs[it] }
    val monday = date.week()
    val thisWeek = trained.filter { it.day().week() == monday }

    Column(modifier.verticalScroll(rememberScrollState()).padding(padding), Arrangement.spacedBy(8.dp)) {
        Panel {
            Heading(tr("Today's plan", "Rencana hari ini"))
            Text(plan.note, color = Quiet, fontSize = 13.sp)
            if (program != null) {
                Text(program.name, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text(tr("${program.steps.size} exercises, about ${program.minutes()} min", "${program.steps.size} latihan, sekitar ${program.minutes()} mnt"), color = Quiet, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (step in program.steps.take(5)) Picture(step.id, Modifier.size(40.dp).clip(CircleShape).background(Mist))
                }
                Action(tr("Start workout", "Mulai latihan"), Modifier.fillMaxWidth(), Style.PRIMARY) { onStart(plan.index) }
            } else if (programs.none { it.steps.isNotEmpty() }) Action(tr("Create a program", "Buat program"), Modifier.fillMaxWidth(), Style.PRIMARY, onClick = onPrograms)
            Action(tr("Start empty workout", "Mulai latihan kosong"), Modifier.fillMaxWidth()) { onStart(-1) }
            if (program != null) {
                val planned = program.steps.sumOf { s -> s.sets.count { it.type != "W" } }
                val done = trained.filter { it.day() == date }.sets()
                FoldRow(tr("Today's target", "Target hari ini"), tr("$done of $planned sets done", "$done dari $planned set selesai")) {
                    Bar(done / maxOf(planned, 1).toFloat())
                    for (step in program.steps) {
                        val working = step.sets.filter { it.type != "W" }.ifEmpty { step.sets }
                        val kg = saved.suggestion(plan.index, step.id) ?: working.maxOf { it.kg.kg() }
                        val reps = working.first().reps.ifEmpty { "0" }
                        val load = if (kg > 0) ", ${kg.toString().removeSuffix(".0")} kg" else ""
                        Row(Modifier.fillMaxWidth()) {
                            Text(names[step.id] ?: step.id, Modifier.weight(1f).padding(end = 8.dp), color = Ink, fontSize = 14.sp)
                            Text(
                                when (step.mode) {
                                    "time" -> "${working.size} × $reps sec"
                                    "distance" -> "${working.size} × ${working.first().kg.ifEmpty { "0" }} km"
                                    else -> "${working.size} × $reps$load"
                                },
                                color = Quiet, fontSize = 14.sp,
                            )
                        }
                    }
                }
            }
        }

        Panel {
            val days = trained.map { it.day() }.toSet()
            val scheduled = programs.map { it.name.take(3) }.filter { it in listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") }.distinct().size
            var goal by remember { mutableIntStateOf(saved.getInt("weeklyTarget", if (scheduled > 0) scheduled else 3)) }
            val trainedDays = days.count { it.week() == monday }
            Heading(tr("This week: $trainedDays of $goal days", "Minggu ini: $trainedDays dari $goal hari"))
            Text(tr("Streak: ${streak(days)} weeks", "Streak: ${streak(days)} minggu"), color = Quiet, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth()) {
                for (i in 0L..6L) {
                    val day = monday.plusDays(i)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(day.short().take(2), color = Quiet, fontSize = 11.sp)
                        Box(
                            Modifier.size(32.dp).background(if (day in days) Cobalt else Mist, CircleShape),
                            Alignment.Center,
                        ) {
                            Text("${day.dayOfMonth}", color = if (day in days) Color.White else Ink, fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            FoldRow(tr("Progress", "Perkembangan"), tr("${thisWeek.sets()} sets, ${thisWeek.volume().toLong()} kg", "${thisWeek.sets()} set, ${thisWeek.volume().toLong()} kg")) {
                val before = trained.filter { it.day().week() == monday.minusWeeks(1) }
                Row(Modifier.fillMaxWidth()) {
                    Number(tr("Workouts", "Latihan selesai"), "${thisWeek.size}", Modifier.weight(1f))
                    Number(tr("Sets", "Set"), "${thisWeek.sets()}", Modifier.weight(1f))
                    Number(tr("Volume", "Volume"), "${thisWeek.volume().toLong()} kg", Modifier.weight(1.4f))
                }
                Text(tr("Last week: ${before.size} workouts, ${before.sets()} sets, ${before.volume().toLong()} kg", "Minggu lalu: ${before.size} latihan, ${before.sets()} set, ${before.volume().toLong()} kg"), color = Quiet, fontSize = 12.sp)
                val weeks = (5L downTo 0L).map { ago -> trained.filter { it.day().week() == monday.minusWeeks(ago) }.volume() }
                val top = maxOf(weeks.max(), 1.0)
                Text(tr("Volume, last 6 weeks", "Volume, 6 minggu terakhir"), color = Quiet, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().height(72.dp), Arrangement.spacedBy(6.dp), Alignment.Bottom) {
                    for (v in weeks) Box(
                        Modifier.weight(1f).fillMaxHeight((v / top).toFloat().coerceIn(0.03f, 1f))
                        .background(Cobalt, RoundedCornerShape(4.dp))
                    )
                }
                Stepper(tr("Weekly target (days)", "Target mingguan (hari)"), goal, 1, 1) {
                    goal = it.coerceAtMost(7)
                    saved.edit().putInt("weeklyTarget", goal).apply()
                }
            }
        }

        BadgePanel(trained)

        RecoveryPanel(trained, exercises)

        WeightPanel(saved)

        NutritionPanel(saved, exercises)
    }
}
