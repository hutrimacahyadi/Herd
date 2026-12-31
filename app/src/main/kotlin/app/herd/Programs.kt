package app.herd

import androidx.compose.foundation.border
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import org.json.JSONArray
import org.json.JSONObject

/** One set. Kept as typed, so that a field never jumps while the person edits it. */
data class SetRow(val kg: String = "", val reps: String = "10", val done: Boolean = false, val type: String = "")

data class Step(val id: String, val sets: List<SetRow> = List(3) { SetRow() }, val rest: Int = 60, val note: String = "", val mode: String = "", val swapped: Boolean = false)
data class Program(val name: String, val steps: List<Step> = emptyList())

fun Step.json(): JSONObject = JSONObject().put("id", id).put("rest", rest).put("note", note).put("mode", mode).put("sw", swapped)
    .put("sets", JSONArray(sets.map { JSONObject().put("kg", it.kg).put("reps", it.reps).put("done", it.done).put("t", it.type) }))

fun JSONObject.step(): Step {
    // Programs saved by the previous version hold a number of sets and one number of reps.
    val old = opt("sets") as? Int
    val sets = if (old != null) List(old) { SetRow(reps = optInt("reps", 10).toString()) } else {
        val all = getJSONArray("sets")
        List(all.length()) { all.getJSONObject(it).run { SetRow(optString("kg"), optString("reps"), optBoolean("done"), optString("t")) } }
    }
    return Step(getString("id"), sets, optInt("rest", 60), optString("note"), optString("mode"), optBoolean("sw"))
}

fun JSONArray.toSteps(): List<Step> = List(length()) { getJSONObject(it).step() }

fun SharedPreferences.programs(): List<Program> {
    val all = JSONArray(getString("programs", "[]"))
    return List(all.length()) { i ->
        val p = all.getJSONObject(i)
        Program(p.getString("name"), p.getJSONArray("steps").toSteps())
    }
}

fun SharedPreferences.save(programs: List<Program>) {
    val all = programs.map { p -> JSONObject().put("name", p.name).put("steps", JSONArray(p.steps.map { it.json() })) }
    edit().putString("programs", JSONArray(all).toString()).apply()
}

/** A rough length: about 40 seconds for a set, plus the rest after it. */
internal fun Program.minutes() = (steps.sumOf { it.sets.size * (40 + it.rest) } + 59) / 60

private fun Program.summary() =
    if (steps.isEmpty()) "No exercises yet" else "${steps.size} exercises, about ${minutes()} minutes"

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(24.dp)).border(1.dp, Ink.copy(alpha = 0.08f), RoundedCornerShape(24.dp)).padding(20.dp),
    Arrangement.spacedBy(12.dp), content = content,
)

@Composable
private fun Title(text: String) = Text(text, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)

@Composable
fun Stepper(label: String, value: Int, by: Int, min: Int, onChange: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 15.sp)
        Row(Modifier.background(Mist, CircleShape).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            StepButton(Icon.MINUS, "Less $label", value > min) { onChange((value - by).coerceAtLeast(min)) }
            Text("$value", Modifier.width(56.dp), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            StepButton(Icon.PLUS, "More $label", true) { onChange(value + by) }
        }
    }

@Composable
private fun StepButton(icon: Icon, label: String, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(Touch).then(if (enabled) Modifier.press(onClick) else Modifier.semantics { disabled() })
        .clip(CircleShape).background(Card).semantics { contentDescription = label },
    Alignment.Center,
) {
    Glyph(icon, if (enabled) Accent else Ink.copy(alpha = 0.3f), 18)
}

@Composable
fun NewProgram(onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Panel {
        BasicTextField(
            name, { name = it }, Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(12.dp)).padding(16.dp),
            textStyle = TextStyle(Ink, 16.sp), singleLine = true, cursorBrush = SolidColor(Primary),
            decorationBox = { field -> Box { if (name.isEmpty()) Text("Program name, e.g. Push Day", color = Quiet); field() } },
        )
        Action(tr("Create program", "Buat program"), Modifier.fillMaxWidth(), Style.PRIMARY, name.isNotBlank()) {
            onCreate(name.trim())
            name = ""
        }
    }
}

/** The list of programs, or one program. */
@Composable
fun ProgramsScreen(
    programs: List<Program>, exercises: List<Exercise>, opened: Int?,
    onOpened: (Int?) -> Unit, onChange: (List<Program>) -> Unit, onStart: (Int) -> Unit,
    onPick: (Int) -> Unit, onForm: (Exercise) -> Unit, onPlan: () -> Unit, modifier: Modifier, padding: PaddingValues,
) {
    val byId = remember(exercises) { exercises.associateBy { it.id } }
    val program = programs.getOrNull(opened ?: -1)
    BackHandler(opened != null) { onOpened(null) }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(padding),
        Arrangement.spacedBy(8.dp),
    ) {
        if (program != null) {
            val index = opened!!
            var editing by remember(index) { mutableStateOf<Int?>(null) }
            var deleting by remember(index) { mutableStateOf(false) }
            fun update(steps: List<Step>) = onChange(programs.mapIndexed { i, p -> if (i == index) p.copy(steps = steps) else p })
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton { onOpened(null) }
                Title(program.name)
            }
            Text(program.summary(), color = Quiet, fontSize = 13.sp)
            program.steps.forEachIndexed { i, step ->
                val exercise = byId[step.id]
                Column(Modifier.background(Card, RoundedCornerShape(20.dp))) {
                    if (exercise != null) ExerciseRow(exercise, { editing = if (editing == i) null else i }) {
                        Text("${step.sets.size} sets", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Glyph(if (editing == i) Icon.UP else Icon.DOWN, Quiet, 18)
                    }
                    OverlapHint(i, program.steps, byId) { id ->
                        val old = program.steps[i]
                        update(program.steps.toMutableList().also { list -> list[i] = old.copy(id = id, sets = old.sets.map { it.copy(kg = "") }) })
                    }
                    Reveal(editing == i) { Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp)) {
                        fun set(new: Step) = update(program.steps.toMutableList().also { it[i] = new })
                        ModeButton(step) { set(it) }
                        SetTable(step.sets, { set(step.copy(sets = it)) }, mode = step.mode)
                        Stepper(tr("Rest (seconds)", "Istirahat (detik)"), step.rest, 15, 0) { set(step.copy(rest = it)) }
                        if (exercise != null) Action(tr("Watch form", "Lihat gerakan"), Modifier.fillMaxWidth()) { onForm(exercise) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Action(tr("Move up", "Naikkan"), Modifier.weight(1f), Style.NEUTRAL, i > 0) {
                                update(program.steps.toMutableList().also { it.add(i - 1, it.removeAt(i)) })
                                editing = i - 1
                            }
                            Action(tr("Remove", "Hapus"), Modifier.weight(1f), Style.DANGER) {
                                update(program.steps.filterIndexed { j, _ -> j != i })
                                editing = null
                            }
                        }
                    } }
                }
            }
            Action(tr("+ Add exercises", "+ Tambah latihan"), Modifier.fillMaxWidth(), if (program.steps.isEmpty()) Style.PRIMARY else Style.SECONDARY) { onPick(index) }
            if (program.steps.isNotEmpty()) Action(tr("Start workout", "Mulai latihan"), Modifier.fillMaxWidth(), Style.PRIMARY) { onStart(index) }
            // Deleting takes two taps.
            Action(if (deleting) tr("Tap again to delete", "Ketuk lagi untuk hapus") else tr("Delete program", "Hapus program"), Modifier.fillMaxWidth(), Style.DANGER) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (step in p.steps.take(5)) Picture(step.id, Modifier.size(48.dp).clip(CircleShape).background(Mist))
                        }
                        Action(tr("Start workout", "Mulai latihan"), Modifier.fillMaxWidth()) { onStart(i) }
                    } else Action(tr("+ Add exercises", "+ Tambah latihan"), Modifier.fillMaxWidth()) { onOpened(i); onPick(i) }
                }
            }
            if (creating) NewProgram {
                creating = false
                onChange(programs + Program(it))
                onOpened(programs.size)
            } else Action(tr("+ New empty program", "+ Program kosong baru"), Modifier.fillMaxWidth(), Style.NEUTRAL) { creating = true }
            Action(tr("Suggest a program for me", "Sarankan program untuk saya"), Modifier.fillMaxWidth(), Style.PRIMARY, onClick = onPlan)
        }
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
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onClose)
            Box(Modifier.weight(1f)) { Title("Add to $title") }
        }
        SearchField(search, Modifier.fillMaxWidth(), Card) { search = it }
        GroupRow(group) { group = it }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { e ->
                val on = e.id in picked
                fun toggle() { picked = if (on) picked - e.id else picked + e.id }
                ExerciseRow(e, ::toggle) {
                    IconButton(if (on) Icon.CHECK else Icon.PLUS, if (on) "Unselect" else "Select", if (on) Primary else Mist, if (on) androidx.compose.ui.graphics.Color.White else Ink, 48) { toggle() }
                }
            }
        }
        Action(
            if (picked.isEmpty()) "Choose exercises" else "Add ${picked.size} exercises",
            Modifier.fillMaxWidth(), Style.PRIMARY, picked.isNotEmpty(),
        ) { onAdd(picked) }
    }
}
