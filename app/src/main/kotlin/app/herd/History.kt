package app.herd

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

data class Record(val name: String, val start: Long, val end: Long, val items: List<Step>) {
    fun json(): JSONObject = JSONObject().put("name", name).put("start", start).put("end", end)
        .put("items", JSONArray(items.map { it.json() }))
}

fun Workout.record() = Record(name, start, System.currentTimeMillis(),
    items.map { s -> s.copy(sets = s.sets.filter { it.done }) }.filter { it.sets.isNotEmpty() })

fun SharedPreferences.history(): List<Record> {
    val all = JSONArray(getString("history", "[]"))
    return List(all.length()) {
        all.getJSONObject(it).run { Record(getString("name"), getLong("start"), getLong("end"), getJSONArray("items").toSteps()) }
    }
}

private fun String.num() = replace(',', '.').toDoubleOrNull() ?: 0.0

/** The best of one exercise in one session: estimated 1RM, else reps, seconds or km. Warm-ups do not count. */
private fun Step.best(): Double = sets.filter { it.type != "W" }.maxOfOrNull {
    when {
        mode == "time" -> it.reps.num()
        mode == "distance" -> it.kg.num()
        it.kg.num() > 0 -> it.kg.num() * (1 + it.reps.num() / 30)
        else -> it.reps.num()
    }
} ?: 0.0

private fun Step.unit() = when {
    mode == "time" -> "sec"
    mode == "distance" -> "km"
    sets.any { it.kg.num() > 0 } -> "kg est. 1RM"
    else -> "reps"
}

/** Exercises that beat every earlier session. The first session of an exercise is not a record. */
fun SharedPreferences.records(new: Record): List<String> {
    val before = history().flatMap { it.items }
    return new.items.filter { s ->
        val old = before.filter { it.id == s.id && it.mode == s.mode }
        old.isNotEmpty() && s.best() > old.maxOf { it.best() }
    }.map { it.id }.distinct()
}

@Composable
fun HistoryScreen(saved: SharedPreferences, exercises: List<Exercise>, modifier: Modifier, padding: PaddingValues) {
    val history = remember { saved.history() }
    val names = remember(exercises) { exercises.associate { it.id to it.name } }
    var progress by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(padding), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Workouts", !progress, Modifier.weight(1f), Cobalt, Card) { progress = false; open = null }
            Chip("Progress & PR", progress, Modifier.weight(1f), Cobalt, Card) { progress = true; open = null }
        }
        if (history.isEmpty()) Text("Finish a workout and it shows up here.", color = Quiet)
        if (!progress) for (r in history.asReversed()) Panel {
            val key = "${r.start}"
            Column(Modifier.fillMaxWidth().press { open = if (open == key) null else key }) {
                Text(r.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.start))} · ${(r.end - r.start) / 60000} min · ${r.items.sumOf { it.sets.size }} sets", color = Quiet, fontSize = 13.sp)
            }
            if (open == key) for (s in r.items) {
                Text(names[s.id] ?: s.id, color = Cobalt, fontSize = 14.sp)
                Text(s.sets.joinToString("\n") {
                    val value = when (s.mode) {
                        "time" -> "${it.kg.ifEmpty { "0" }} kg · ${it.reps} sec"
                        "distance" -> "${it.kg} km · ${it.reps} sec"
                        else -> "${it.kg.ifEmpty { "0" }} kg × ${it.reps}"
                    }
                    if (it.type.isEmpty()) value else "${it.type}  $value"
                }, color = Quiet, fontSize = 13.sp)
            }
        } else for ((key, sessions) in history.flatMap { it.items }.filter { it.best() > 0 }.groupBy { it.id to it.mode }) Panel {
            val id = "${key.first}:${key.second}"
            val top = sessions.maxBy { it.best() }
            Column(Modifier.fillMaxWidth().press { open = if (open == id) null else id }) {
                Text(names[key.first] ?: key.first, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("PR ${"%.1f".format(top.best())} ${top.unit()}", color = Quiet, fontSize = 13.sp)
            }
            if (open == id) Row(Modifier.fillMaxWidth().height(96.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
                for (s in sessions.takeLast(12)) Box(Modifier.weight(1f).fillMaxHeight((s.best() / top.best()).toFloat()).background(Cobalt))
            }
        }
    }
}
