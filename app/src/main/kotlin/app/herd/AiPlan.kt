package app.herd

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.launch
import org.json.JSONArray

private const val MODEL = "gemini-3.8-flash"

private suspend fun askPlan(exercises: List<Exercise>, goal: String, band: String, days: Int, home: Boolean): List<Program> {
    val usable = if (!home) exercises else exercises.filter { e ->
        listOf("Dumbbell", "Bodyweight", "Push Up").any { e.name.startsWith(it) }
    }
    val prompt = """
        Make a gym plan for an adult. Goal: ${if (goal == "cut") "lose fat" else "build muscle"}. BMI band: $band. Days per week: $days.
        Give $days workouts with 5 or 6 exercises each, safe for a beginner. Use only exact names from this list:
        ${usable.joinToString("; ") { it.name }}
        Reply with JSON only: [{"name":"Day 1","exercises":["..."]}]
    """.trimIndent()
    val reply = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(MODEL).generateContent(prompt).text.orEmpty()
    val all = JSONArray(reply.substring(reply.indexOf('['), reply.lastIndexOf(']') + 1))
    val ids = usable.associate { it.name to it.id }
    val reps = if (goal == "cut") "12" else "10"
    return List(all.length()) { i ->
        val day = all.getJSONObject(i)
        val names = day.getJSONArray("exercises")
        val steps = List(names.length()) { names.getString(it) }.mapNotNull { ids[it] }
            .map { Step(it, List(3) { SetRow(reps = reps) }, rest = 90) }
        Program("AI · ${day.getString("name")}", steps)
    }.filter { it.steps.isNotEmpty() }
}

@Composable
fun AiPlan(exercises: List<Exercise>, goal: String, band: String, onAdd: (List<Program>) -> Unit) {
    val context = LocalContext.current
    if (FirebaseApp.getApps(context).isEmpty()) return
    val scope = rememberCoroutineScope()
    var days by remember { mutableIntStateOf(3) }
    var home by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var plan by remember(goal, days, home) { mutableStateOf(emptyList<Program>()) }
    Text(tr("AI program", "Program AI"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Segments(listOf(2, 3, 4).map { tr("$it days", "$it hari") to it }, days) { days = it }
    Segments(listOf(tr("Full gym", "Gym lengkap") to false, tr("Dumbbells", "Dumbbell saja") to true), home) { home = it }
    Text(tr("Your goal, BMI band, days and equipment are sent to Google Gemini.", "Tujuan, kategori BMI, jumlah hari, dan alat dikirim ke Google Gemini."), color = Quiet, fontSize = 12.sp)
    Action(if (busy) tr("Working…", "Menyusun…") else tr("Make a program with AI", "Buat program dengan AI"), Modifier.fillMaxWidth(), Style.PRIMARY) {
        if (!busy) scope.launch {
            busy = true
            message = ""
            runCatching { askPlan(exercises, goal, band, days, home) }
                .onSuccess { plan = it; if (it.isEmpty()) message = tr("No usable plan. Try again.", "Hasilnya kosong. Coba lagi.") }
                .onFailure { message = tr("Failed: ", "Gagal: ") + it.message.orEmpty().take(150) }
            busy = false
        }
    }
    if (message.isNotEmpty()) Text(message, color = Ink, fontSize = 13.sp)
    for (program in plan) {
        Text(program.name, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        for (step in program.steps) Text("• " + exercises.first { it.id == step.id }.name, color = Ink, fontSize = 13.sp)
    }
    if (plan.isNotEmpty()) Action(tr("Save to Programs", "Simpan ke Program"), Modifier.fillMaxWidth()) {
        onAdd(plan)
        plan = emptyList()
        message = tr("Saved.", "Tersimpan.")
    }
}
