package app.herd

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class Step(val id: String, val sets: Int = 3, val reps: Int = 10, val rest: Int = 60)
data class Program(val name: String, val steps: List<Step> = emptyList())

/** Where a running workout is. Held by the app, so changing tabs does not lose it. */
data class Workout(val program: Int, val step: Int = 0, val set: Int = 1, val restEnd: Long = 0, val done: Boolean = false)

fun SharedPreferences.programs(): List<Program> {
    val all = JSONArray(getString("programs", "[]"))
    return List(all.length()) { i ->
        val p = all.getJSONObject(i)
        val steps = p.getJSONArray("steps")
        Program(p.getString("name"), List(steps.length()) { j ->
            val s = steps.getJSONObject(j)
            Step(s.getString("id"), s.getInt("sets"), s.getInt("reps"), s.getInt("rest"))
        })
    }
}

fun SharedPreferences.save(programs: List<Program>) {
    val all = programs.map { p ->
        val steps = p.steps.map { JSONObject().put("id", it.id).put("sets", it.sets).put("reps", it.reps).put("rest", it.rest) }
        JSONObject().put("name", p.name).put("steps", JSONArray(steps))
    }
    edit().putString("programs", JSONArray(all).toString()).apply()
}

/** A rough length: about 40 seconds for a set, plus the rest after it. */
private fun Program.minutes() = (steps.sumOf { it.sets * (40 + it.rest) } + 59) / 60

private fun Program.summary() =
    if (steps.isEmpty()) "No exercises yet" else "${steps.size} exercises, about ${minutes()} min"

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(22.dp)).padding(16.dp),
    Arrangement.spacedBy(10.dp), content = content,
)

@Composable
private fun Title(text: String) = Text(text, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)

@Composable
fun Stepper(label: String, value: Int, by: Int, min: Int, onChange: (Int) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), Ink)
        Chip("−", false) { onChange((value - by).coerceAtLeast(min)) }
        Text("$value", Modifier.widthIn(min = 44.dp).padding(horizontal = 8.dp), Ink, fontWeight = FontWeight.Bold)
        Chip("+", false) { onChange(value + by) }
    }

@Composable
fun NewProgram(onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Panel {
        BasicTextField(
            name, { name = it }, Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(14.dp)).padding(14.dp),
            textStyle = TextStyle(Ink, 16.sp), singleLine = true, cursorBrush = SolidColor(Cobalt),
            decorationBox = { field -> Box { if (name.isEmpty()) Text("Program name, e.g. Push Day", color = Quiet); field() } },
        )
        Chip("Create program", name.isNotBlank(), Modifier.fillMaxWidth(), Cobalt) {
            if (name.isNotBlank()) { onCreate(name.trim()); name = "" }
        }
    }
}

/** The list of programs, one program, or the running workout. */
@Composable
fun ProgramsScreen(
    programs: List<Program>, exercises: List<Exercise>, workout: Workout?, opened: Int?,
    onOpened: (Int?) -> Unit, onChange: (List<Program>) -> Unit, onWorkout: (Workout?) -> Unit,
    onPick: (Int) -> Unit, onForm: (Exercise) -> Unit, modifier: Modifier, padding: PaddingValues,
) {
    val byId = remember(exercises) { exercises.associateBy { it.id } }
    val program = programs.getOrNull(workout?.program ?: opened ?: -1)
    BackHandler(opened != null && workout == null) { onOpened(null) }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(padding),
        Arrangement.spacedBy(10.dp),
    ) {
        if (workout != null && program != null) {
            Running(program, workout, byId, onWorkout, onForm)
        } else if (program != null) {
            val index = opened!!
            var editing by remember(index) { mutableStateOf<Int?>(null) }
            var deleting by remember(index) { mutableStateOf(false) }
            fun update(steps: List<Step>) = onChange(programs.mapIndexed { i, p -> if (i == index) p.copy(steps = steps) else p })
            Chip("‹ All programs", false, idle = Card) { onOpened(null) }
            Title(program.name)
            Text(program.summary(), color = Quiet, fontSize = 13.sp)
            program.steps.forEachIndexed { i, step ->
                val exercise = byId[step.id]
                Column(Modifier.background(Card, RoundedCornerShape(20.dp))) {
                    if (exercise != null) ExerciseRow(exercise, { editing = if (editing == i) null else i }) {
                        Text("${step.sets} × ${step.reps}", color = Ink, fontWeight = FontWeight.Bold)
                        Glyph(if (editing == i) Icon.UP else Icon.DOWN, Quiet, 18)
                    }
                    if (editing == i) Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) {
                        fun set(new: Step) = update(program.steps.toMutableList().also { it[i] = new })
                        Stepper("Sets", step.sets, 1, 1) { set(step.copy(sets = it)) }
                        Stepper("Reps", step.reps, 1, 1) { set(step.copy(reps = it)) }
                        Stepper("Rest (seconds)", step.rest, 15, 0) { set(step.copy(rest = it)) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (i > 0) Chip("Move up", false, Modifier.weight(1f)) {
                                update(program.steps.toMutableList().also { it.add(i - 1, it.removeAt(i)) })
                                editing = i - 1
                            }
                            Chip("Remove", false, Modifier.weight(1f)) {
                                update(program.steps.filterIndexed { j, _ -> j != i })
                                editing = null
                            }
                        }
                    }
                }
            }
            Chip("+ Add exercises", program.steps.isEmpty(), Modifier.fillMaxWidth(), Cobalt, Card) { onPick(index) }
            if (program.steps.isNotEmpty()) Chip("Start workout", true, Modifier.fillMaxWidth(), Cobalt) { onWorkout(Workout(index)) }
            // Deleting takes two taps.
            Chip(if (deleting) "Tap again to delete" else "Delete program", deleting, Modifier.fillMaxWidth(), Coral) {
                if (deleting) {
                    onOpened(null)
                    onChange(programs.filterIndexed { i, _ -> i != index })
                } else deleting = true
            }
        } else {
            var creating by remember { mutableStateOf(false) }
            programs.forEachIndexed { i, p ->
                Panel {
                    Row(Modifier.fillMaxWidth().press { onOpened(i) }, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Title(p.name)
                            Text(p.summary(), color = Quiet, fontSize = 13.sp)
                        }
                        Glyph(Icon.RIGHT, Quiet)
                    }
                    if (p.steps.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (step in p.steps.take(5)) Picture(step.id, Modifier.size(48.dp).clip(CircleShape).background(Mist))
                        }
                        Chip("Start workout", true, Modifier.fillMaxWidth(), Cobalt) { onOpened(i); onWorkout(Workout(i)) }
                    } else Chip("+ Add exercises", false, Modifier.fillMaxWidth()) { onOpened(i); onPick(i) }
                }
            }
            if (programs.isEmpty()) {
                Title("Make your first program")
                Text("1. Name it\n2. Add exercises\n3. Press Start and follow each set", color = Quiet, lineHeight = 24.sp)
            }
            if (creating || programs.isEmpty()) NewProgram {
                creating = false
                onChange(programs + Program(it))
                onOpened(programs.size)
            } else Chip("+ New program", false, Modifier.fillMaxWidth(), idle = Card) { creating = true }
        }
    }
}

@Composable
private fun Running(
    program: Program, workout: Workout, byId: Map<String, Exercise>,
    onWorkout: (Workout?) -> Unit, onForm: (Exercise) -> Unit,
) {
    if (workout.done) {
        Panel {
            Title("Workout done")
            Text("${program.name}: ${program.steps.size} exercises, ${program.steps.sumOf { it.sets }} sets.", color = Quiet)
            Chip("Finish", true, Modifier.fillMaxWidth(), Cobalt) { onWorkout(null) }
        }
        return
    }
    val step = program.steps[workout.step]
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(workout.restEnd) {
        do { now = System.currentTimeMillis(); delay(250) } while (now < workout.restEnd)
    }
    val left = ((workout.restEnd - now + 999) / 1000).coerceAtLeast(0)
    Panel {
        Text("Exercise ${workout.step + 1} of ${program.steps.size}", color = Quiet, fontSize = 13.sp)
        Title(byId[step.id]?.name ?: step.id)
        Picture(step.id, Modifier.fillMaxWidth().aspectRatio(1.4f))
        Text("Set ${workout.set} of ${step.sets}, ${step.reps} reps", color = Ink, fontSize = 18.sp)
        if (left > 0) {
            Title("Rest ${left}s")
            Chip("Skip rest", false, Modifier.fillMaxWidth()) { onWorkout(workout.copy(restEnd = 0)) }
        } else Chip("Set done", true, Modifier.fillMaxWidth(), Cobalt) {
            val end = System.currentTimeMillis() + step.rest * 1000L
            onWorkout(when {
                workout.set < step.sets -> workout.copy(set = workout.set + 1, restEnd = end)
                workout.step < program.steps.lastIndex -> workout.copy(step = workout.step + 1, set = 1, restEnd = end)
                else -> workout.copy(done = true)
            })
        }
        byId[step.id]?.let { e -> Chip("Watch form", false, Modifier.fillMaxWidth()) { onForm(e) } }
        Chip("End workout", false, Modifier.fillMaxWidth()) { onWorkout(null) }
    }
}

/** Choose several exercises for a program without leaving it. */
@Composable
fun ExercisePicker(exercises: List<Exercise>, title: String, onClose: () -> Unit, onAdd: (List<String>) -> Unit) {
    var search by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf(listOf<String>()) }
    val shown = remember(exercises, search, group) {
        exercises.filter { e -> e.matches(search) && group?.let { e.isInGroup(it) } != false }
    }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Mist).pointerInput(Unit) {}.safeDrawingPadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Title("Add to $title") }
            IconButton(Icon.CLOSE, "Close", Card, size = 44, onClick = onClose)
        }
        SearchField(search, Modifier.fillMaxWidth(), Card) { search = it }
        GroupRow(group) { group = it }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { e ->
                val on = e.id in picked
                fun toggle() { picked = if (on) picked - e.id else picked + e.id }
                ExerciseRow(e, ::toggle) {
                    IconButton(if (on) Icon.CHECK else Icon.PLUS, if (on) "Unselect" else "Select", if (on) Cobalt else Mist, if (on) androidx.compose.ui.graphics.Color.White else Ink, 40) { toggle() }
                }
            }
        }
        Chip(
            if (picked.isEmpty()) "Choose exercises" else "Add ${picked.size} exercises",
            picked.isNotEmpty(), Modifier.fillMaxWidth(), Cobalt, Card,
        ) { if (picked.isNotEmpty()) onAdd(picked) }
    }
}
