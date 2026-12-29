package app.herd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Calendar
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

/** Saves an edited history, and makes "previous" in the next workout follow it. */
fun SharedPreferences.saveHistory(all: List<Record>, touched: Record) {
    val editor = edit().putString("history", JSONArray(all.map { it.json() }).toString())
    for (id in touched.items.map { it.id }) {
        val last = all.flatMap { it.items }.lastOrNull { it.id == id }
        if (last == null) editor.remove("last:$id")
        else editor.putString("last:$id", last.sets.joinToString(";") { "${it.kg}|${it.reps}" })
    }
    editor.apply()
}

/** The weight to try next: 2.5 kg more, once every working set of last time reached the planned reps. */
fun SharedPreferences.suggestion(program: Int, id: String): Double? {
    val target = programs().getOrNull(program)?.steps?.find { it.id == id }?.sets?.mapNotNull { it.reps.toIntOrNull() }?.maxOrNull() ?: return null
    val last = history().flatMap { it.items }.lastOrNull { it.id == id && it.mode == "" } ?: return null
    val working = last.sets.filter { it.type == "" }
    if (working.isEmpty() || working.any { (it.reps.toIntOrNull() ?: 0) < target }) return null
    val top = working.maxOf { it.kg.num() }
    return if (top > 0) top + 2.5 else null
}

/** Sets per muscle in the last 7 days. A muscle that only helps counts for its share. */
@Composable
private fun Muscles(history: List<Record>, exercises: List<Exercise>) {
    val byId = remember(exercises) { exercises.associateBy { it.id } }
    val since = System.currentTimeMillis() - 7 * 86400000L
    val total = Groups.values.flatten().associateWith { 0.0 }.toMutableMap()
    for (step in history.filter { it.start >= since }.flatMap { it.items }) {
        val sets = step.sets.count { it.type != "W" }
        for (m in byId[step.id]?.muscles.orEmpty()) total[m.name]?.let { total[m.name] = it + sets * m.share.toDouble() }
    }
    val most = maxOf(total.values.max(), 1.0)
    val trained = total.count { it.value > 0 }
    Panel {
        Text(tr("Last 7 days", "7 hari terakhir"), color = Quiet, fontSize = 13.sp)
        Text("$trained of ${total.size} muscles trained", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth().height(10.dp).background(Mist, CircleShape)) {
            Box(Modifier.fillMaxWidth(trained / total.size.toFloat()).fillMaxHeight().background(Cobalt, CircleShape))
        }
        Text("The ring compares each muscle with your most trained one. Numbers are sets.", color = Quiet, fontSize = 12.sp)
    }
    for ((group, muscles) in Groups) Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picture("group-$group", Modifier.size(32.dp))
            Text(group, Modifier.weight(1f).padding(start = 8.dp), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("${muscles.sumOf { total[it] ?: 0.0 }.sets()} sets", color = Quiet, fontSize = 13.sp)
        }
        for (row in muscles.chunked(4)) Row(Modifier.fillMaxWidth()) {
            for (name in row) {
                val sets = total[name] ?: 0.0
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val track = Mist
                    val fill = Cobalt
                    Box(Modifier.size(64.dp), Alignment.Center) {
                        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                            drawArc(track, 0f, 360f, false, style = Stroke(5.dp.toPx()))
                            drawArc(fill, -90f, (360 * sets / most).toFloat(), false, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                        }
                        Picture("muscle-$name", Modifier.size(44.dp).clip(CircleShape).alpha(if (sets > 0) 1f else 0.35f))
                    }
                    Text(name, color = if (sets > 0) Ink else Quiet, fontSize = 11.sp, maxLines = 1)
                    Text(sets.sets(), color = if (sets > 0) Cobalt else Coral, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private fun Double.sets() = "%.1f".format(this).removeSuffix(".0").removeSuffix(",0")

/** This week's workouts and minutes, for the header. Follows edits and deletes. */
@Composable
fun WeekSummary(saved: SharedPreferences) {
    var history by remember { mutableStateOf(saved.history()) }
    DisposableEffect(saved) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "history") history = saved.history()
        }
        saved.registerOnSharedPreferenceChangeListener(listener)
        onDispose { saved.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val monday = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val week = history.filter { it.start >= monday }
    val minutes = week.sumOf { (it.end - it.start) / 60000 }
    Text("${week.size} ${if (week.size == 1) "workout" else "workouts"} · $minutes min this week", color = Quiet, fontSize = 13.sp)
}

@Composable
fun HistoryScreen(saved: SharedPreferences, exercises: List<Exercise>, modifier: Modifier, padding: PaddingValues) {
    var history by remember { mutableStateOf(saved.history()) }
    var muscles by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    fun store(new: List<Record>, touched: Record) {
        history = new
        saved.saveHistory(new, touched)
        LogWidget.refresh(context)
    }
    val names = remember(exercises) { exercises.associate { it.id to it.name } }
    var progress by remember { mutableStateOf(false) }
    var calendar by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    fun show(p: Boolean, m: Boolean, c: Boolean) { progress = p; muscles = m; calendar = c; open = null }
    Column(modifier.verticalScroll(rememberScrollState()).padding(padding), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().background(Card, CircleShape).padding(4.dp)) {
            val at = if (calendar) 1 else if (progress) 2 else if (muscles) 3 else 0
            listOf(tr("Workouts", "Latihan selesai"), tr("Calendar", "Kalender"), tr("Progress", "Perkembangan"), tr("Muscles", "Otot")).forEachIndexed { n, label ->
                Box(
                    Modifier.weight(1f).press { show(n == 2, n == 3, n == 1) }.background(if (at == n) Cobalt else Card, CircleShape)
                        .semantics { selected = at == n }.height(40.dp),
                    Alignment.Center,
                ) { Text(label, color = if (at == n) Color.White else Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
            }
        }
        if (history.isEmpty()) Text(tr("Finish a workout and it shows up here.", "Selesaikan latihan dan hasilnya muncul di sini."), color = Quiet)
        if (calendar) CalendarView(history.filter { it.items.isNotEmpty() })
        else if (muscles) Muscles(history, exercises)
        else if (!progress) for (r in history.asReversed()) Panel {
            val key = "${r.start}"
            Column(Modifier.fillMaxWidth().press { open = if (open == key) null else key }) {
                Text(r.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.start))} · ${(r.end - r.start) / 60000} min · ${r.items.sumOf { it.sets.size }} sets", color = Quiet, fontSize = 13.sp)
            }
            if (open == key) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action(if (editing == r.start) tr("Done", "Selesai") else tr("Edit", "Ubah"), Modifier.weight(1f), Style.NEUTRAL) {
                        editing = if (editing == r.start) null else r.start
                    }
                    Action(if (deleting == r.start) "Tap again" else tr("Delete", "Hapus"), Modifier.weight(1f), Style.DANGER) {
                        if (deleting == r.start) {
                            deleting = null
                            store(history.filter { it.start != r.start }, r)
                        } else deleting = r.start
                    }
                }
            }
            if (open == key && editing == r.start) r.items.forEachIndexed { i, s ->
                Text(names[s.id] ?: s.id, color = Cobalt, fontSize = 14.sp)
                SetTable(s.sets, { sets ->
                    val new = r.copy(items = r.items.mapIndexed { j, old -> if (i == j) s.copy(sets = sets) else old })
                    store(history.map { if (it.start == r.start) new else it }, new)
                }, mode = s.mode)
            } else if (open == key) for (s in r.items) {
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
            if (open == id) ExerciseProgress(history, key.first, key.second)
        }
    }
}
