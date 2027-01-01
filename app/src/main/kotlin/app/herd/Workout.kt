package app.herd

import androidx.compose.runtime.saveable.rememberSaveable
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** A running workout: a copy of the program that is filled in set by set. */
data class Workout(val program: Int, val name: String, val start: Long, val items: List<Step>, val restEnd: Long = 0)

fun Program.begin(index: Int) =
    Workout(index, name, System.currentTimeMillis(), steps.map { s -> s.copy(sets = s.sets.map { it.copy(done = false) }) })

// Kept on the phone, so a workout survives the app being closed between sets.
fun SharedPreferences.workout(): Workout? {
    val text = getString("workout", null) ?: return null
    val w = JSONObject(text)
    return Workout(w.getInt("program"), w.getString("name"), w.getLong("start"), w.getJSONArray("items").toSteps(), w.getLong("restEnd"))
}

fun SharedPreferences.save(workout: Workout?) {
    val text = workout?.let { w ->
        JSONObject().put("program", w.program).put("name", w.name).put("start", w.start).put("restEnd", w.restEnd)
            .put("items", JSONArray(w.items.map { it.json() })).toString()
    }
    edit().putString("workout", text).apply()
}

private fun String.number() = replace(',', '.').toDoubleOrNull() ?: 0.0

private val Workout.sets get() = items.sumOf { item -> item.sets.count { it.done } }
private val Workout.volume get() = items.filter { it.mode == "" }.sumOf { item -> item.sets.filter { it.done && it.type != "W" }.sumOf { it.kg.number() * it.reps.number() } }

private fun duration(from: Long, to: Long): String {
    val s = (to - from) / 1000
    return if (s < 60) "${s}s" else if (s < 3600) "${s / 60}m ${s % 60}s" else "${s / 3600}h ${s / 60 % 60}m"
}

fun Workout.report() = "${duration(start, System.currentTimeMillis())}, $sets sets, ${volume.toLong()} kg lifted"

/**
 * Remembers what was lifted, to show as "previous" next time, and returns the programs with
 * the weights and sets of this workout as the new plan.
 */
fun SharedPreferences.finish(workout: Workout, programs: List<Program>): List<Program> {
    val editor = edit()
    for (item in workout.items) {
        val done = item.sets.filter { it.done }
        if (done.isNotEmpty()) editor.putString("last:${item.id}", done.joinToString(";") { "${it.kg}|${it.reps}" })
    }
    editor.putString("history", JSONArray(history().map { it.json() } + workout.record().json()).toString())
    editor.apply()
    // Programs may have been deleted since the start, so the name has to match too.
    // An empty workout never changes a program, whatever the programs are called.
    val target = if (workout.program < 0) -1
        else if (programs.getOrNull(workout.program)?.name == workout.name) workout.program
        else programs.indexOfFirst { it.name == workout.name }
    return programs.mapIndexed { index, program ->
        if (index != target) return@mapIndexed program
        val left = workout.items.toMutableList()
        // An exercise removed during the workout was only skipped, so it stays in the program.
        val steps = program.steps.map { step ->
            val at = left.indexOfFirst { it.id == step.id }
            if (at < 0) step else left.removeAt(at).let { done ->
                if (done.mode != step.mode) done
                else done.copy(sets = done.sets.mapIndexed { n, s -> s.copy(reps = (step.sets.getOrNull(n) ?: step.sets.last()).reps) })
            }
        }
        program.copy(steps = (steps + left.filterNot { it.swapped }).map { s -> s.copy(sets = s.sets.map { it.copy(done = false) }) })
    }
}

private val Types = listOf("", "W", "D", "F")

@Composable
fun ModeButton(step: Step, onChange: (Step) -> Unit) {
    val modes = listOf("", "time", "distance")
    val names = listOf("Weight × reps", "Time", "Distance + time")
    val at = modes.indexOf(step.mode).coerceAtLeast(0)
    Action("Log: ${names[at]}", style = Style.NEUTRAL) {
        // Numbers of one kind mean nothing in another, so they are cleared.
        onChange(step.copy(mode = modes[(at + 1) % 3], sets = step.sets.map { it.copy(kg = "", reps = "", done = false) }))
    }
}

private fun String.bump(by: Double) = (number() + by).coerceAtLeast(0.0).toString().removeSuffix(".0")

@Composable
private fun Adjust(label: String, modifier: Modifier, onLess: () -> Unit, onMore: () -> Unit) =
    Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Text(label, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Action("−", Modifier.weight(1f), Style.NEUTRAL, onClick = onLess)
            Action("+", Modifier.weight(1f), Style.NEUTRAL, onClick = onMore)
        }
    }

@Composable
private fun QuickInput(step: Step, onChange: (Step) -> Unit) {
    val at = step.sets.indexOfFirst { !it.done }
    if (at < 0) return
    val row = step.sets[at]
    val fill = rememberFillDown(step.id to step.sets.size)
    fun set(new: SetRow) = onChange(step.copy(sets = fill.apply(step.sets, at, new)))
    val far = step.mode == "distance"
    val load = if (far) 0.5 else 2.5
    val count = if (step.mode == "") 1.0 else 5.0
    Column(Modifier.background(Mist, RoundedCornerShape(16.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) {
        Text(tr("Adjust set ${at + 1}", "Atur set ${at + 1}"), color = Quiet, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Adjust("${row.kg.ifEmpty { "0" }} ${if (far) "km" else "kg"}", Modifier.weight(1f),
                { set(row.copy(kg = row.kg.bump(-load))) }, { set(row.copy(kg = row.kg.bump(load))) })
            Adjust("${row.reps.ifEmpty { "0" }} ${if (step.mode == "") "reps" else "seconds"}", Modifier.weight(1f),
                { set(row.copy(reps = row.reps.bump(-count))) }, { set(row.copy(reps = row.reps.bump(count))) })
        }
    }
}

/** Exercises that work the same main muscles, closest first. */
private fun alternatives(of: Exercise, all: List<Exercise>): List<Exercise> {
    fun score(e: Exercise) = e.muscles.sumOf { a -> of.muscles.filter { it.name == a.name }.sumOf { (it.share * a.share).toDouble() } }
    val main = of.muscles.filter { it.share >= 0.75f }.map { it.name }.toSet()
    return all.filter { e -> e.id != of.id && e.muscles.any { it.share >= 0.75f && it.name in main } }
        .sortedByDescending(::score).take(12)
}

@Composable
private fun Field(value: String, decimal: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    BasicTextField(
        value, { new -> if (new.length <= 7 && new.all { it.isDigit() || (decimal && (it == '.' || it == ',')) }) onChange(new) },
        modifier, singleLine = true, cursorBrush = SolidColor(Primary),
        textStyle = TextStyle(Ink, 16.sp, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        decorationBox = { field ->
            Box(Modifier.background(Mist, RoundedCornerShape(12.dp)).height(Touch).padding(horizontal = 4.dp), Alignment.Center) {
                if (value.isEmpty()) Text("–", color = Quiet)
                field()
            }
        },
    )
}

@Composable
private fun Cell(text: String, modifier: Modifier) =
    Text(text, modifier, color = Quiet, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)

/**
 * The sets of one exercise. With [previous] it is the log of a workout, with a tick for
 * each set, and without it the plan of a program.
 */
@Composable
fun SetTable(sets: List<SetRow>, onChange: (List<SetRow>) -> Unit, previous: List<String>? = null, mode: String = "", onDone: (List<SetRow>) -> Unit = onChange) {
    val fill = rememberFillDown(sets.size)
    fun set(i: Int, new: SetRow) = onChange(fill.apply(sets, i, new))
    val gap = Arrangement.spacedBy(8.dp)
    Column(verticalArrangement = gap) {
        Row(horizontalArrangement = gap) {
            Cell("Set", Modifier.width(36.dp))
            if (previous != null) Cell("Previous", Modifier.weight(1.2f))
            Cell(if (mode == "distance") "km" else "kg", Modifier.weight(1f))
            Cell(if (mode == "") "Reps" else "Sec", Modifier.weight(1f))
            Box(Modifier.width(Touch))
        }
        sets.forEachIndexed { i, row ->
            Row(
                Modifier.background(if (row.done) Mint.copy(alpha = 0.25f) else Color.Transparent, RoundedCornerShape(12.dp)),
                gap, Alignment.CenterVertically,
            ) {
                Cell(row.type.ifEmpty { "${i + 1}" }, Modifier.width(36.dp).press {
                    set(i, row.copy(type = Types[(Types.indexOf(row.type) + 1) % Types.size]))
                }.padding(vertical = 16.dp))
                if (previous != null) Cell(previous.getOrNull(i) ?: "–", Modifier.weight(1.2f))
                Field(row.kg, true, Modifier.weight(1f)) { set(i, row.copy(kg = it)) }
                Field(row.reps, false, Modifier.weight(1f)) { set(i, row.copy(reps = it)) }
                if (previous != null) IconButton(
                    Icon.CHECK, if (row.done) "Untick set ${i + 1}" else "Set ${i + 1} done",
                    if (row.done) Mint else Mist, if (row.done) Color.White else Quiet, 48,
                ) {
                    val new = sets.mapIndexed { j, s -> if (i == j) row.copy(done = !row.done) else s }
                    // Ticking can also start the rest timer, so both go to the caller in one step.
                    if (row.done) onChange(new) else onDone(new)
                } else IconButton(Icon.CLOSE, "Remove set ${i + 1}", size = 48) {
                    if (sets.size > 1) onChange(sets.filterIndexed { j, _ -> j != i })
                }
            }
        }
        // A new set starts with the weight and reps of the one before it.
        Action(tr("+ Add set", "+ Tambah set"), Modifier.fillMaxWidth()) { onChange(sets + (sets.lastOrNull()?.copy(done = false) ?: SetRow())) }
    }
}

private val Rests = listOf(0, 30, 45, 60, 90, 120, 150, 180)

@Composable
fun WorkoutScreen(
    workout: Workout, exercises: List<Exercise>, saved: SharedPreferences, list: LazyListState,
    onChange: (Workout) -> Unit, onForm: (Exercise) -> Unit, onAddExercise: () -> Unit,
    onMinimize: () -> Unit, onDiscard: () -> Unit, onFinish: () -> Unit,
) {
    val byId = remember(exercises) { exercises.associateBy { it.id } }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var menu by remember { mutableStateOf<Int?>(null) }
    var swapping by remember { mutableStateOf<Int?>(null) }
    var resting by remember { mutableStateOf<Int?>(null) }
    var noting by remember { mutableStateOf(setOf<Int>()) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    // One exercise is open at a time: the one tapped, or else the first with sets left.
    var focus by rememberSaveable { mutableStateOf<Int?>(null) }
    val current = focus ?: workout.items.indexOfFirst { step -> step.sets.any { !it.done } }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    BackHandler(onBack = onMinimize)

    fun setItems(new: List<Step>) = onChange(workout.copy(items = new))
    fun setItem(i: Int, new: Step) = setItems(workout.items.mapIndexed { j, s -> if (i == j) new else s })
    fun rest(seconds: Int) = onChange(workout.copy(restEnd = System.currentTimeMillis() + seconds * 1000L))

    Box(Modifier.fillMaxSize().background(Mist).pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.padding(12.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                BackButton(onMinimize)
                Text(workout.name, Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                IconButton(Icon.CLOCK, "Start rest timer", Card) { rest(saved.getInt("rest", 60)) }
                Action(if (confirmFinish) "Nothing ticked. Finish?" else tr("Finish", "Selesai"), style = if (workout.sets > 0) Style.PRIMARY else Style.SECONDARY) {
                    if (workout.sets > 0 || confirmFinish) onFinish() else confirmFinish = true
                }
            }
            Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth().background(Card, RoundedCornerShape(20.dp)).padding(20.dp), Arrangement.spacedBy(10.dp)) {
                val total = workout.items.sumOf { it.sets.size }
                val done = workout.items.sumOf { step -> step.sets.count { it.done } }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(duration(workout.start, now), Modifier.weight(1f), color = Ink, style = TextStyle(fontFeatureSettings = "tnum"), fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Text("$done/$total set, ${workout.volume.toLong()} kg", Modifier.padding(bottom = 6.dp), color = Quiet, fontSize = 14.sp)
                }
                LiveHeart(now)
                Box(Modifier.fillMaxWidth().height(8.dp).background(Mist, CircleShape)) {
                    Box(Modifier.fillMaxWidth(done / maxOf(total, 1).toFloat()).fillMaxHeight().background(Primary, CircleShape))
                }
            }
            LazyColumn(Modifier.weight(1f), list, PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(workout.items) { i, step ->
                    val exercise = byId[step.id]
                    val previous = remember(step.id) {
                        saved.getString("last:${step.id}", null)?.split(";")?.map {
                            val (kg, reps) = it.split("|")
                            "${kg.ifEmpty { "0" }} × $reps"
                        }.orEmpty()
                    }
                    if (i != current) Row(
                        Modifier.fillMaxWidth().press { focus = i }.background(Card, RoundedCornerShape(20.dp)).padding(16.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        val done = step.sets.count { it.done }
                        Picture(step.id, Modifier.size(44.dp).clip(CircleShape).background(Mist))
                        Column(Modifier.weight(1f)) {
                            Text(exercise?.title ?: step.id, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(tr("$done of ${step.sets.size} sets", "$done dari ${step.sets.size} set"), color = Quiet, fontSize = 13.sp)
                        }
                        if (done == step.sets.size) Glyph(Icon.CHECK, Accent) else Glyph(Icon.DOWN, Quiet)
                    } else Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).press { exercise?.let(onForm) },
                                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                            ) {
                                Picture(step.id, Modifier.size(52.dp).clip(CircleShape).background(Mist))
                                Text(exercise?.title ?: step.id, color = Primary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(Icon.MORE, "Exercise options", Card, size = 48) { menu = i }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Action("Rest: ${if (step.rest == 0) "off" else "${step.rest}s"}", style = Style.NEUTRAL) { resting = i }
                            Action(tr("Note", "Catatan"), style = Style.NEUTRAL) { noting = if (i in noting) noting - i else noting + i }
                        }
                        if (i in noting || step.note.isNotEmpty()) BasicTextField(
                            step.note, { setItem(i, step.copy(note = it)) },
                            Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(12.dp)).padding(12.dp),
                            textStyle = TextStyle(Ink, 14.sp), cursorBrush = SolidColor(Primary),
                            decorationBox = { field -> Box { if (step.note.isEmpty()) Text(tr("Note", "Catatan"), color = Quiet); field() } },
                        )
                        val pinned = remember(step.id) { saved.getString("note:${step.id}", "").orEmpty() }
                        if (pinned.isNotEmpty()) Text(pinned, color = Primary, fontSize = 13.sp)
                        val next = remember(step.id) { saved.suggestion(workout.program, step.id) }
                        if (next != null && step.mode == "") {
                            val kg = next.toString().removeSuffix(".0")
                            Action("Target hit last time. Use $kg kg", Modifier.fillMaxWidth()) {
                                setItem(i, step.copy(sets = step.sets.map { if (it.done || it.type != "") it else it.copy(kg = kg) }))
                            }
                        }
                        Text(tr("Tap a set number: W warm-up, D drop, F failure", "Ketuk nomor set: W pemanasan, D drop, F gagal"), color = Quiet, fontSize = 12.sp)
                        SetTable(step.sets, { setItem(i, step.copy(sets = it)) }, previous, step.mode) { ticked ->
                            confirmFinish = false
                            val end = if (step.rest > 0) System.currentTimeMillis() + step.rest * 1000L else 0L
                            val new = workout.items.mapIndexed { j, s -> if (i == j) step.copy(sets = ticked) else s }
                            onChange(workout.copy(items = new, restEnd = end))
                            // The last tick moves on to the next exercise with sets left.
                            focus = if (ticked.all { it.done }) null else i
                        }
                        QuickInput(step) { setItem(i, it) }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Action(tr("+ Add exercise", "+ Tambah latihan"), Modifier.fillMaxWidth(), onClick = onAddExercise)
                        Action(if (confirmDiscard) tr("Tap again to discard", "Ketuk lagi untuk buang") else tr("Discard workout", "Buang latihan"), Modifier.fillMaxWidth(), Style.DANGER) {
                            if (confirmDiscard) onDiscard() else confirmDiscard = true
                        }
                    }
                }
            }
            val left = (workout.restEnd - now + 999) / 1000
            // The last numbers are kept, so the tray can slide away after the rest ends.
            var seen by remember { mutableStateOf(0L to 0L) }
            if (left > 0) seen = workout.restEnd to left
            Reveal(left > 0) {
            val (end, left) = seen
            Column(
                Modifier.fillMaxWidth().padding(12.dp).background(Card, RoundedCornerShape(20.dp)).padding(16.dp),
                Arrangement.spacedBy(10.dp),
            ) {
                val full = remember(end) { left }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Rest", "Istirahat"), Modifier.weight(1f), color = Quiet, fontSize = 15.sp)
                    Text("%d:%02d".format(left / 60, left % 60), color = Ink, style = TextStyle(fontFeatureSettings = "tnum"), fontSize = 40.sp, fontWeight = FontWeight.Black)
                }
                Box(Modifier.fillMaxWidth().height(8.dp).background(Mist, CircleShape)) {
                    Box(Modifier.fillMaxWidth((left.toFloat() / full).coerceIn(0f, 1f)).fillMaxHeight().background(Primary, CircleShape))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("−15", Modifier.weight(1f), Style.NEUTRAL) { onChange(workout.copy(restEnd = workout.restEnd - 15000)) }
                    Action("+15", Modifier.weight(1f), Style.NEUTRAL) { onChange(workout.copy(restEnd = workout.restEnd + 15000)) }
                    Action(tr("Skip", "Lewati"), Modifier.weight(1.4f), Style.PRIMARY) { onChange(workout.copy(restEnd = 0)) }
                }
            }
            }
        }
        val chosen = menu?.let { workout.items.getOrNull(it) }
        val at = menu ?: 0
        fun close() {
            menu = null
            noting = emptySet()
            focus = null
        }
        if (chosen != null) Sheet(byId[chosen.id]?.name ?: chosen.id, { menu = null }) {
            ModeButton(chosen) { setItem(at, it); menu = null }
            if (chosen.sets.size > 1) Choice(tr("Remove last set", "Hapus set terakhir"), false) { setItem(at, chosen.copy(sets = chosen.sets.dropLast(1))); close() }
            if (at > 0) Choice(tr("Move up", "Naikkan"), false) { setItems(workout.items.toMutableList().also { it.add(at - 1, it.removeAt(at)) }); close() }
            Choice(tr("Replace exercise", "Ganti latihan"), false) { swapping = at; close() }
            Choice(tr("Skip this exercise", "Lewati latihan ini"), false) { setItems(workout.items.filterIndexed { j, _ -> j != at }); close() }
        }
        val old = swapping?.let { workout.items.getOrNull(it) }
        val oldAt = swapping ?: 0
        val source = old?.let { byId[it.id] }
        if (old != null && source != null) Sheet("Replace ${source.title}", { swapping = null }) {
            for (e in alternatives(source, exercises)) Choice(e.title, false) {
                // Ticked sets stay with the old exercise. Only what is left moves to the new one.
                val (done, open) = old.sets.partition { it.done }
                val rows = open.ifEmpty { listOf(old.sets.last()) }.map { it.copy(kg = "", done = false) }
                val new = Step(e.id, rows, old.rest, mode = old.mode, swapped = true)
                val kept = if (done.isEmpty()) listOf(new) else listOf(old.copy(sets = done), new)
                setItems(workout.items.take(oldAt) + kept + workout.items.drop(oldAt + 1))
                swapping = null
            }
        }
        val timed = resting?.let { workout.items.getOrNull(it) }
        val timedAt = resting ?: 0
        if (timed != null) Sheet(tr("Rest between sets", "Istirahat antar set"), { resting = null }) {
            for (s in Rests) Choice(if (s == 0) tr("Off", "Mati") else "$s seconds", timed.rest == s) {
                setItem(timedAt, timed.copy(rest = s))
                resting = null
            }
        }
    }
}
