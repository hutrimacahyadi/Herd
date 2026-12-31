package app.herd

import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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

internal class Today(val index: Int?, val note: String, val next: Int? = null)

/**
 * Programs named after a weekday ("Mon · Upper A") follow that schedule.
 * Without one, the program after the last finished one is next.
 */
internal fun today(programs: List<Program>, history: List<Record>, date: LocalDate): Today {
    val ready = programs.indices.filter { programs[it].steps.isNotEmpty() }
    if (ready.isEmpty()) return Today(null, "No program yet")
    // A workout finished today stays on the dashboard.
    val done = history.lastOrNull { it.day() == date }
    if (done != null) return Today(ready.find { programs[it].name == done.name }, "Done today")
    val scheduled = ready.filter { i -> (0L..6L).any { programs[i].name.startsWith(date.plusDays(it).short()) } }
    if (scheduled.isNotEmpty()) {
        scheduled.find { programs[it].name.startsWith(date.short()) }?.let { return Today(it, "Scheduled today") }
        val next = (1L..6L).firstNotNullOf { ahead -> scheduled.find { programs[it].name.startsWith(date.plusDays(ahead).short()) } }
        return Today(null, "Rest day. Next: ${programs[next].name}", next)
    }
    val last = history.asReversed().firstNotNullOfOrNull { r -> ready.find { programs[it].name == r.name } }
    return Today(if (last == null) ready.first() else ready[(ready.indexOf(last) + 1) % ready.size], "Next in line")
}


@Composable
private fun Number(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Text(label, color = Quiet, fontSize = 12.sp)
    Text(value, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Result(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
    Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Bar(part: Float) = Box(Modifier.fillMaxWidth().height(10.dp).background(Mist, CircleShape)) {
    Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().background(Primary, CircleShape))
}

@Composable
private fun HeroButton(text: String, onClick: () -> Unit) = Box(
    Modifier.press(onClick).fillMaxWidth().height(Touch).background(Color.White, CircleShape), Alignment.Center,
) { Text(text, color = Primary, fontSize = 15.sp, fontWeight = FontWeight.Black) }

@Composable
fun HomeScreen(
    saved: SharedPreferences, history: List<Record>, programs: List<Program>, exercises: List<Exercise>,
    onStart: (Int) -> Unit, onPrograms: () -> Unit, onHistory: () -> Unit, modifier: Modifier, padding: PaddingValues,
) {
    val names = remember(exercises) { exercises.associate { it.id to it.name } }
    val trained = history.filter { it.items.isNotEmpty() }
    val date = LocalDate.now()
    val plan = today(programs, trained, date)
    val program = plan.index?.let { programs[it] }
    val monday = date.week()
    val thisWeek = trained.filter { it.day().week() == monday }

    Column(modifier.verticalScroll(rememberScrollState()).padding(padding), Arrangement.spacedBy(14.dp)) {
        Block(Primary) {
            val done = trained.filter { it.day() == date }
            Text(plan.note, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
            Text(
                if (done.isNotEmpty()) done.joinToString { it.name } else program?.name ?: tr("Free day", "Hari bebas"),
                color = Color.White, fontSize = 34.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black,
            )
            if (done.isNotEmpty()) {
                // Finished: the result takes the place of the start button.
                val beats = done.map { it.bpm }.filter { it > 0 }
                val kcal = done.sumOf { it.kcal }
                Row(Modifier.fillMaxWidth()) {
                    Result(tr("Time", "Waktu"), "${done.sumOf { it.end - it.start } / 60000}m", Modifier.weight(1f))
                    Result("Volume", "${done.volume().toLong()} kg", Modifier.weight(1.4f))
                    Result("Bpm", if (beats.isEmpty()) "–" else "${beats.average().toInt()}", Modifier.weight(1f))
                    Result(tr("Calories", "Kalori"), if (kcal == 0) "–" else "$kcal", Modifier.weight(1f))
                }
                HeroButton(tr("See details", "Lihat detail"), onHistory)
            } else if (program != null) {
                Text(tr("${program.steps.size} moves, ${program.minutes()} min", "${program.steps.size} gerakan, ${program.minutes()} mnt"), color = Color.White, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (step in program.steps.take(5)) Picture(step.id, Modifier.size(44.dp).clip(CircleShape).background(Color.White))
                }
                HeroButton(tr("Let's go", "Gas, mulai")) { onStart(plan.index) }
            } else if (plan.next != null) {
                // A rest day still shows what comes next, and can start it early.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (step in programs[plan.next].steps.take(5)) Picture(step.id, Modifier.size(44.dp).clip(CircleShape).background(Color.White))
                }
                HeroButton(tr("Train anyway", "Tetap latihan")) { onStart(plan.next) }
            } else if (programs.none { it.steps.isNotEmpty() }) HeroButton(tr("Build a program", "Bikin program"), onPrograms)
        }

        Block {
            val days = trained.map { it.day() }.toSet()
            val scheduled = programs.map { it.name.take(3) }.filter { it in listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") }.distinct().size
            var goal by remember { mutableIntStateOf(saved.getInt("weeklyTarget", if (scheduled > 0) scheduled else 3)) }
            val trainedDays = days.count { it.week() == monday }
            var setting by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text("$trainedDays/$goal", Modifier.clickable(onClickLabel = tr("Change target", "Ubah target")) { setting = !setting }, color = Ink, fontSize = 44.sp, fontWeight = FontWeight.Black)
                Text(tr("days this week ✎", "hari minggu ini ✎"), Modifier.weight(1f).padding(start = 10.dp, bottom = 10.dp), color = Quiet, fontSize = 14.sp)
                Text(tr("${streak(days)} wk streak", "streak ${streak(days)} mgg"), Modifier.padding(bottom = 10.dp), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            if (setting) Stepper(tr("Weekly target (days)", "Target mingguan (hari)"), goal, 1, 1) {
                goal = it.coerceAtMost(7)
                saved.edit().putInt("weeklyTarget", goal).apply()
            }
            var picked by remember { mutableStateOf(date) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                for (i in 0L..6L) {
                    val day = monday.plusDays(i)
                    val done = day in days
                    Column(
                        Modifier.weight(1f).press { picked = day }.background(if (done) Primary else Mist, CircleShape)
                            .border(2.dp, if (day == picked) Accent else Color.Transparent, CircleShape).padding(vertical = 12.dp),
                        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
                    ) {
                        Text(day.short().take(1), color = if (done) Color.White else Quiet, fontSize = 11.sp)
                        Text("${day.dayOfMonth}", color = if (done) Color.White else Ink, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            val there = trained.filter { it.day() == picked }
            Text(
                if (there.isNotEmpty()) there.joinToString { it.name } + ", ${there.sets()} set"
                else if (picked > date) tr("Coming up", "Belum waktunya")
                else if (picked == date) tr("Not trained yet today", "Hari ini belum latihan")
                else tr("No workout this day", "Nggak latihan hari itu"),
                color = Ink, fontSize = 14.sp,
            )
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
                        .background(Primary, RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        BadgePanel(trained)

        RecoveryPanel(trained, exercises)

        NutritionPanel(saved)
    }
}
