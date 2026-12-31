package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle

private fun String.amount() = replace(',', '.').toDoubleOrNull() ?: 0.0
private fun Double.short() = "%.1f".format(this).removeSuffix(".0").removeSuffix(",0")

private class Metric(val name: String, val unit: String, val of: (List<SetRow>) -> Double)

private fun metrics(mode: String, weighted: Boolean): List<Metric> = when {
    mode == "time" -> listOf(Metric("Longest", "seconds") { s -> s.maxOf { it.reps.amount() } })
    mode == "distance" -> listOf(Metric("Farthest", "km") { s -> s.maxOf { it.kg.amount() } })
    weighted -> listOf(
        Metric("Top weight", "kg") { s -> s.maxOf { it.kg.amount() } },
        Metric("Est. 1RM", "kg") { s -> s.maxOf { it.kg.amount() * (1 + it.reps.amount() / 30) } },
        Metric(tr("Volume", "Volume"), "kg") { s -> s.sumOf { it.kg.amount() * it.reps.amount() } },
    )
    else -> listOf(
        Metric("Most reps", "reps") { s -> s.maxOf { it.reps.amount() } },
        Metric("Total reps", "reps") { s -> s.sumOf { it.reps.amount() } },
    )
}

private fun SetRow.label(mode: String) = when (mode) {
    "time" -> "${reps} seconds" + if (kg.isEmpty()) "" else " with $kg kg"
    "distance" -> "$kg km in $reps seconds"
    else -> "${kg.ifEmpty { "0" }} kg × $reps"
}.let { if (type.isEmpty()) it else "$type  $it" }

/** Every session of one exercise: a chart of the chosen number, then the sets by date. */
@Composable
fun ExerciseProgress(history: List<Record>, id: String, mode: String) {
    // One entry per workout, even when the exercise appears twice in it.
    val sessions = history.sortedBy { it.start }.mapNotNull { r ->
        val sets = r.items.filter { it.id == id && it.mode == mode }.flatMap { it.sets }
        if (sets.isEmpty()) null else r.start to sets
    }
    // Warm-ups do not count towards any number.
    val counted = sessions.map { (date, sets) -> date to sets.filter { it.type != "W" } }.filter { it.second.isNotEmpty() }
    if (counted.isEmpty()) return
    val choices = metrics(mode, counted.any { (_, sets) -> sets.any { it.kg.amount() > 0 } })
    var chosen by remember(id, mode) { mutableIntStateOf(0) }
    val metric = choices[chosen.coerceAtMost(choices.lastIndex)]
    val points = counted.takeLast(12).map { (date, sets) -> date to metric.of(sets) }
    val top = maxOf(points.maxOf { it.second }, 0.001)
    val day = DateFormat.getDateInstance(DateFormat.MEDIUM)

    if (choices.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
        choices.forEachIndexed { i, m -> Chip(m.name, i == chosen, color = Primary) { chosen = i } }
    }
    val (lastDate, last) = points.last()
    Text("${last.short()} ${metric.unit}", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Text("Last session, ${day.format(Date(lastDate))}. Best shown: ${top.short()} ${metric.unit}", color = Quiet, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().height(112.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
        for ((_, value) in points) Box(
            Modifier.weight(1f).fillMaxHeight((value / top).toFloat().coerceIn(0.02f, 1f))
                .background(Primary, RoundedCornerShape(4.dp))
        )
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(day.format(Date(points.first().first)), color = Quiet, fontSize = 11.sp)
        if (points.size > 1) Text(day.format(Date(lastDate)), color = Quiet, fontSize = 11.sp)
    }
    for ((date, sets) in sessions.asReversed().take(10)) Column {
        Text(day.format(Date(date)), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(sets.joinToString("\n") { it.label(mode) }, color = Quiet, fontSize = 13.sp)
    }
}

/** The note that stays with an exercise in every program, then its records and sessions. */
@Composable
fun ExerciseLog(id: String) {
    val context = LocalContext.current
    val saved: SharedPreferences = remember { context.getSharedPreferences("herd", Context.MODE_PRIVATE) }
    val history = remember(id) { saved.history() }
    var note by remember(id) { mutableStateOf(saved.getString("note:$id", "").orEmpty()) }
    BasicTextField(
        note, {
            note = it
            saved.edit().putString("note:$id", it).apply()
        },
        Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(12.dp)).padding(12.dp),
        textStyle = TextStyle(Ink, 14.sp), cursorBrush = SolidColor(Primary),
        decorationBox = { field -> Box { if (note.isEmpty()) Text("Pinned note, e.g. seat position 3", color = Quiet, fontSize = 14.sp); field() } },
    )
    val modes = history.flatMap { it.items }.filter { it.id == id }.map { it.mode }.distinct()
    if (modes.isEmpty()) Text("No sessions yet. Finish a workout with this exercise to see it here.", color = Quiet, fontSize = 13.sp)
    for (mode in modes) ExerciseProgress(history, id, mode)
}
