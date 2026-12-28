package app.herd

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import app.herd.player.ExerciseSex

// Each movement lists names from the catalog that can stand in for each other.
private val Moves = mapOf(
    "squat" to listOf("Barbell Squat", "Smith Machine Squat", "Machine Hack Squat", "Dumbbell Goblet Squat", "Bodyweight Squat"),
    "lunge" to listOf("Dumbbell Bulgarian Split Squat", "Dumbbell Walking Lunges", "Dumbbell Reverse Lunge", "Bodyweight Reverse Lunge", "Bulgarian Split Squat"),
    "legpress" to listOf("Machine Leg Press", "Machine Horizontal Leg Press", "Dumbbell Step-Up High", "Bodyweight Step-Up"),
    "hinge" to listOf("Barbell Romanian Deadlift", "Dumbbell Stiff Leg Deadlift", "Single Legged Romanian Deadlifts", "Bodyweight Deadlift"),
    "glute" to listOf("Barbell Hip Thrust", "Machine Hip Thrust", "Dumbbell Single Leg Hip Thrust", "Single-Leg Hip Thrust", "Glute Bridge"),
    "abductor" to listOf("Machine Hip Abduction", "Cable Hip Abduction", "Bodyweight Hip Abduction"),
    "hamstring" to listOf("Seated Leg Curl", "Lying Leg Curl", "Dumbbell Leg Curl", "Nordic Hamstring Curl"),
    "quad" to listOf("Machine Leg Extension", "Sissy Squat"),
    "calf" to listOf("Standing Calf Raise (Machine)", "Machine Seated Calf Raise", "Dumbbell Single Leg Calf Raise", "Single-Leg Standing Calf Raise"),
    "chest" to listOf("Barbell Bench Press", "Dumbbell Bench Press", "Machine Chest Press", "Wide Push-Up"),
    "incline" to listOf("Dumbbell Incline Bench Press", "Barbell Incline Bench Press", "Smith Machine Incline Bench Press", "Close Grip Incline Push-Up"),
    "fly" to listOf("Machine Pec Fly", "Cable Pec Fly", "Dumbbell Chest Fly", "Push-Up Plus"),
    "press" to listOf("Dumbbell Seated Overhead Press", "Barbell Overhead Press", "Selectorized Overhead Press Machine", "Pike Push-Up"),
    "lateral" to listOf("Dumbbell Lateral Raise", "Machine Lateral Raise", "Cable Low Single Arm Lateral Raise"),
    "rear" to listOf("Reverse Pec Deck", "Cable Rope Face Pulls", "Dumbbell Rear Delt Fly"),
    "pulldown" to listOf("Lat Pulldown", "Neutral-Grip Lat Pulldown", "Wide-Grip Pull-Up", "Neutral-Grip Pull-Up"),
    "row" to listOf("Machine Seated Cable Row", "Barbell Bent Over Row", "Chest-Supported T-Bar Row", "Dumbbell Single Arm Row", "Inverted Row", "Towel Doorframe Row"),
    "biceps" to listOf("Barbell Curl", "Dumbbell Hammer Curl", "Cable Bar Curl", "Dumbbell Incline Curl"),
    "triceps" to listOf("Cable Rope Pushdown", "Cable Bar Pushdown", "Dumbbell Tricep Kickback", "Close Grip Incline Push-Up"),
    "core" to listOf("Dead Bug", "Reverse Crunch", "Crunches", "Bicycle Crunches", "Kneeling Cable Crunch", "Hanging Leg Raise"),
    "plank" to listOf("Front Plank on Elbows", "Elbow Side Plank"),
)

private data class Day(val name: String, val moves: List<String>)

private val FullA = Day("Full body A", listOf("squat", "chest", "row", "hinge", "press", "core"))
private val FullB = Day("Full body B", listOf("glute", "incline", "pulldown", "lunge", "lateral", "plank"))
private val FullC = Day("Full body C", listOf("legpress", "chest", "row", "hamstring", "biceps", "triceps"))
private val UpperA = Day("Upper A", listOf("chest", "row", "press", "pulldown", "biceps", "triceps"))
private val LowerA = Day("Lower A", listOf("squat", "hinge", "lunge", "calf", "core"))
private val UpperB = Day("Upper B", listOf("incline", "pulldown", "lateral", "row", "fly", "rear"))
private val LowerB = Day("Lower B", listOf("glute", "legpress", "hamstring", "quad", "plank"))
private val Push = Day("Push", listOf("chest", "press", "incline", "lateral", "triceps"))
private val Pull = Day("Pull", listOf("pulldown", "row", "rear", "biceps", "core"))
private val Legs = Day("Legs", listOf("squat", "glute", "hamstring", "lunge", "calf"))

// Weekday and session. Rest days are spread so that no muscle works hard two days in a row.
private val Weeks = mapOf(
    2 to listOf("Mon" to FullA, "Thu" to FullB),
    3 to listOf("Mon" to FullA, "Wed" to FullB, "Fri" to FullC),
    4 to listOf("Mon" to UpperA, "Tue" to LowerA, "Thu" to UpperB, "Fri" to LowerB),
    5 to listOf("Mon" to UpperA, "Tue" to LowerA, "Thu" to Push, "Fri" to Pull, "Sat" to Legs),
)

private val Focus = mapOf(
    "Balanced" to emptyList(),
    "Chest and arms" to listOf("fly", "incline", "biceps", "triceps"),
    "Back and shoulders" to listOf("row", "lateral", "rear", "pulldown"),
    "Legs and glutes" to listOf("glute", "abductor", "lunge", "hinge"),
    "Core" to listOf("core", "plank"),
)

private val Kits = mapOf(
    "Full gym" to Equipment.toSet(),
    "Dumbbells" to setOf("Dumbbell", "Bodyweight"),
    "No equipment" to setOf("Bodyweight"),
)

private class Goal(val sets: Int, val reps: Int, val rest: Int, val about: String)

private val Goals = mapOf(
    "Muscle" to Goal(3, 10, 90, "Pick a weight that leaves 1 to 3 reps in you."),
    "Strength" to Goal(3, 5, 150, "Heavy, about 80% of your one-rep max. Warm up first."),
    "Fitness" to Goal(2, 12, 60, "Moderate weight and steady form."),
)

private fun plan(
    exercises: List<Exercise>, days: Int, focus: String, kit: String, goal: Goal, shift: Int,
): List<Program> {
    val byName = exercises.associateBy { it.name }
    val allowed = Kits.getValue(kit)
    var extra = shift
    return Weeks.getValue(days).mapIndexed { d, (weekday, day) ->
        val wanted = Focus.getValue(focus)
        // The focus adds up to two movements that suit the day, and they are done first.
        val fits = wanted.filter { move ->
            when {
                focus == "Core" || day.name.startsWith("Full") -> true
                focus == "Legs and glutes" -> day.name.startsWith("Lower") || day.name == "Legs"
                day.name == "Push" -> move in Push.moves || move == "fly"
                day.name == "Pull" -> move in Pull.moves
                else -> day.name.startsWith("Upper")
            }
        }
        val added = if (fits.isEmpty()) emptyList() else List(minOf(2, fits.size)) { fits[(d + it) % fits.size] }.filter { it !in day.moves }
        val used = mutableSetOf<String>()
        val steps = (added + day.moves).mapNotNull { move ->
            val choices = Moves.getValue(move).mapNotNull { byName[it] }.filter { it.equipment in allowed && it.id !in used }
            if (choices.isEmpty()) return@mapNotNull null
            // Another day, or another shuffle, takes another exercise for the same movement.
            val pick = choices[(extra + d / 2) % choices.size]
            used += pick.id
            val hold = move == "plank"
            Step(
                pick.id, List(goal.sets) { SetRow(reps = if (hold) "30" else goal.reps.toString()) }, goal.rest,
                if (hold) "Hold. Reps are seconds." else "",
            )
        }
        Program("$weekday · ${day.name}", steps)
    }
}

@Composable
private fun Options(label: String, options: Collection<String>, chosen: String, onChoose: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Quiet, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            for (name in options) Chip(name, name == chosen, color = Cobalt, idle = Card) { onChoose(name) }
        }
    }
}

/** Asks a few questions, shows the suggested week and saves it as programs. */
@Composable
fun PlannerScreen(
    exercises: List<Exercise>, sex: ExerciseSex, onSex: (ExerciseSex) -> Unit,
    onClose: () -> Unit, onSave: (List<Program>) -> Unit,
) {
    var focus by remember { mutableStateOf(if (sex == ExerciseSex.FEMALE) "Legs and glutes" else "Balanced") }
    var days by remember { mutableIntStateOf(3) }
    var goal by remember { mutableStateOf("Muscle") }
    var kit by remember { mutableStateOf("Full gym") }
    var shift by remember { mutableIntStateOf(0) }
    val week = remember(exercises, days, focus, kit, goal, shift) {
        plan(exercises, days, focus, kit, Goals.getValue(goal), shift)
    }
    val names = remember(exercises) { exercises.associate { it.id to it.name } }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Mist).pointerInput(Unit) {}.safeDrawingPadding().padding(12.dp), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Suggest a program", Modifier.weight(1f), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            IconButton(Icon.CLOSE, "Close", Card, size = 44, onClick = onClose)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
            Options("For", listOf("Male", "Female"), if (sex == ExerciseSex.MALE) "Male" else "Female") {
                onSex(if (it == "Male") ExerciseSex.MALE else ExerciseSex.FEMALE)
                focus = if (it == "Female") "Legs and glutes" else "Balanced"
            }
            Options("Focus", Focus.keys, focus) { focus = it }
            Options("Goal", Goals.keys, goal) { goal = it }
            Options("Days a week", Weeks.keys.map { "$it" }, "$days") { days = it.toInt() }
            Options("Equipment", Kits.keys, kit) { kit = it }
            Text(Goals.getValue(goal).about, color = Quiet, fontSize = 13.sp)
            for (program in week) Panel {
                Text(program.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                for (step in program.steps) Row {
                    Text(names[step.id] ?: step.id, Modifier.weight(1f), color = Ink, fontSize = 14.sp)
                    Text("${step.sets.size} × ${step.sets.first().reps}", color = Quiet, fontSize = 14.sp)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Shuffle", false, Modifier.weight(1f), idle = Card) { shift++ }
            Chip("Save ${week.size} programs", true, Modifier.weight(1.6f), Cobalt) {
                if (exercises.isNotEmpty()) onSave(week)
            }
        }
    }
}
