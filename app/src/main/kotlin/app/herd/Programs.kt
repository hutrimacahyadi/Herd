package app.herd

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
data class Workout(val program: Int, val step: Int = 0, val set: Int = 1, val restEnd: Long = 0)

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

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(22.dp)).padding(16.dp),
    Arrangement.spacedBy(10.dp), content = content,
)

@Composable
private fun Title(text: String) = Text(text, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Number(label: String, value: Int, by: Int, min: Int, onChange: (Int) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label: $value", Modifier.weight(1f), Ink)
        Chip("−", false) { onChange((value - by).coerceAtLeast(min)) }
        Spacer(Modifier.width(8.dp))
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

@Composable
fun ProgramsScreen(
    programs: List<Program>, exercises: List<Exercise>, workout: Workout?,
    onChange: (List<Program>) -> Unit, onWorkout: (Workout?) -> Unit, modifier: Modifier,
) {
    var opened by remember { mutableStateOf<Int?>(null) }
    val names = remember(exercises) { exercises.associate { it.id to it.name } }
    BackHandler(opened != null && workout == null) { opened = null }
    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(10.dp)) {
        val program = programs.getOrNull(workout?.program ?: opened ?: -1)
        if (workout != null && program != null) {
            val step = program.steps[workout.step]
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(workout.restEnd) {
                do { now = System.currentTimeMillis(); delay(250) } while (now < workout.restEnd)
            }
            val left = ((workout.restEnd - now + 999) / 1000).coerceAtLeast(0)
            Panel {
                Title(names[step.id] ?: step.id)
                Picture(step.id, Modifier.fillMaxWidth().aspectRatio(1.4f))
                Text("Exercise ${workout.step + 1} of ${program.steps.size} · Set ${workout.set} of ${step.sets} · ${step.reps} reps", color = Quiet)
                if (left > 0) {
                    Title("Rest ${left}s")
                    Chip("Skip rest", false, Modifier.fillMaxWidth()) { onWorkout(workout.copy(restEnd = 0)) }
                } else Chip("Set done", true, Modifier.fillMaxWidth(), Cobalt) {
                    val end = System.currentTimeMillis() + step.rest * 1000L
                    onWorkout(when {
                        workout.set < step.sets -> workout.copy(set = workout.set + 1, restEnd = end)
                        workout.step < program.steps.lastIndex -> workout.copy(step = workout.step + 1, set = 1, restEnd = end)
                        else -> null
                    })
                }
                Chip("End workout", false, Modifier.fillMaxWidth()) { onWorkout(null) }
            }
        } else if (program != null) {
            val index = opened!!
            fun update(new: Program) = onChange(programs.mapIndexed { i, p -> if (i == index) new else p })
            Chip("‹ All programs", false) { opened = null }
            Title(program.name)
            if (program.steps.isEmpty()) Text("Open an exercise and tap + to add it here.", color = Quiet)
            else Chip("Start workout", true, Modifier.fillMaxWidth(), Cobalt) { onWorkout(Workout(index)) }
            program.steps.forEachIndexed { i, step ->
                fun set(new: Step?) = update(program.copy(steps = program.steps.toMutableList().apply {
                    if (new == null) removeAt(i) else this[i] = new
                }))
                Panel {
                    Text(names[step.id] ?: step.id, color = Ink, fontWeight = FontWeight.Bold)
                    Number("Sets", step.sets, 1, 1) { set(step.copy(sets = it)) }
                    Number("Reps", step.reps, 1, 1) { set(step.copy(reps = it)) }
                    Number("Rest (seconds)", step.rest, 15, 0) { set(step.copy(rest = it)) }
                    Chip("Remove", false) { set(null) }
                }
            }
            Chip("Delete program", false, color = Coral) {
                opened = null
                onChange(programs.filterIndexed { i, _ -> i != index })
            }
        } else {
            Title("Programs")
            programs.forEachIndexed { i, p ->
                Chip("${p.name} · ${p.steps.size} exercises", false, Modifier.fillMaxWidth(), idle = Card) { opened = i }
            }
            NewProgram { onChange(programs + Program(it)) }
        }
    }
}
