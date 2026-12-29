package app.herd

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import kotlin.math.roundToInt

@Composable
private fun NumberField(saved: SharedPreferences, key: String, hint: String, initial: String = ""): Float? {
    var text by remember { mutableStateOf(saved.getString(key, initial) ?: initial) }
    Text(hint, color = Quiet, fontSize = 12.sp)
    BasicTextField(
        text, { text = it.take(5); saved.edit().putString(key, text).apply() },
        Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(12.dp)).padding(12.dp),
        textStyle = TextStyle(color = Ink, fontSize = 16.sp), singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    return text.replace(',', '.').toFloatOrNull()
}

@Composable
private fun Choice(saved: SharedPreferences, key: String, options: List<Pair<String, String>>, initial: String): String {
    var value by remember { mutableStateOf(saved.getString(key, initial) ?: initial) }
    Segments(options, value) { value = it; saved.edit().putString(key, it).apply() }
    return value
}

/** Mifflin-St Jeor energy estimate; BMI bands are the Asia-Pacific ones. For adults only. */
@Composable
fun NutritionPanel(saved: SharedPreferences, exercises: List<Exercise>, onAdd: (List<Program>) -> Unit) {
    val lastWeight = saved.getString("weights", "")!!.substringAfterLast('=', "")
    Panel {
        Text(tr("Calories and protein", "Kalori dan protein"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        val kg = NumberField(saved, "bodyKg", tr("Weight (kg)", "Berat (kg)"), lastWeight)
        val cm = NumberField(saved, "bodyCm", tr("Height (cm)", "Tinggi (cm)"))
        val age = NumberField(saved, "bodyAge", tr("Age", "Usia"))
        val sex = Choice(saved, "bodySex", listOf(tr("Male", "Pria") to "m", tr("Female", "Wanita") to "f"), "m")
        Text(tr("Daily activity", "Aktivitas harian"), color = Quiet, fontSize = 12.sp)
        val activity = Choice(saved, "bodyActive", listOf(tr("Low", "Ringan") to "1.375", tr("Medium", "Sedang") to "1.55", tr("High", "Berat") to "1.725"), "1.375")
        if (kg == null || cm == null || age == null || kg !in 30f..300f || cm !in 120f..230f) {
            Text(tr("Fill in weight, height and age.", "Isi berat, tinggi, dan usia."), color = Quiet, fontSize = 13.sp)
        } else if (age < 18) {
            Text(tr("These targets are for adults. Ask a doctor or dietitian.", "Hitungan ini untuk orang dewasa. Tanyakan ke dokter atau ahli gizi."), color = Ink, fontSize = 13.sp)
        } else {
            val bmi = kg / (cm / 100 * cm / 100)
            val (band, advice) = when {
                bmi < 18.5f -> tr("underweight", "berat kurang") to tr("Suggestion: build muscle and gain weight.", "Saran: bangun otot dan naikkan berat badan.")
                bmi < 23f -> tr("normal", "normal") to tr("Suggestion: build muscle.", "Saran: bangun otot.")
                bmi < 25f -> tr("above normal", "berlebih") to tr("Suggestion: lose fat slowly while lifting.", "Saran: turunkan lemak perlahan sambil latihan beban.")
                else -> tr("obese range", "rentang obesitas") to tr("Suggestion: lose weight, and keep lifting.", "Saran: turunkan berat badan, tetap latihan beban.")
            }
            Text("BMI ${"%.1f".format(bmi)} ($band)", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(advice, color = Ink, fontSize = 13.sp)
            var goal = Choice(saved, "bodyGoal", listOf(tr("Build muscle", "Bangun otot") to "build", tr("Lose weight", "Turunkan berat") to "cut"), if (bmi >= 23f) "cut" else "build")
            if (bmi < 18.5f) goal = "build"
            val base = 10 * kg + 6.25f * cm - 5 * age + if (sex == "m") 5 else -161
            val daily = base * activity.toFloat()
            val calories = if (goal == "build") daily + 300 else maxOf(daily - 500, base, if (sex == "m") 1500f else 1200f)
            // Above BMI 25, protein follows the weight at BMI 25, not total weight.
            val protein = 1.6f * minOf(kg, 25 * cm / 100 * cm / 100)
            Text("${(calories / 10).roundToInt() * 10} kcal · ${protein.roundToInt()} g protein " + tr("a day", "per hari"), color = Cobalt, fontSize = 18.sp, fontWeight = FontWeight.Black)
            val build = goal == "build"
            Text(tr("Suggested moves, 3 days a week", "Saran gerakan, 3 hari seminggu"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                if (build) tr("3–4 sets of 8–12 reps, rest 90 seconds", "3–4 set, 8–12 repetisi, istirahat 90 detik")
                else tr("3 sets of 10–15 reps, plus 150 minutes of brisk walking a week", "3 set, 10–15 repetisi, ditambah jalan cepat 150 menit seminggu"),
                color = Quiet, fontSize = 13.sp,
            )
            val wanted = if (build) listOf("Barbell Squat", "Barbell Bench Press", "Lat Pulldown", "Barbell Romanian Deadlift", "Barbell Overhead Press", "Barbell Bent Over Row")
            else listOf("Dumbbell Goblet Squat", "Push Up", "Lat Pulldown", "Barbell Hip Thrust", "Dumbbell Bench Press", "Bodyweight Squat")
            for (name in wanted.filter { w -> exercises.any { it.name == w } }) Text("• $name", color = Ink, fontSize = 14.sp)
            Text(tr("Start light and get the form right first.", "Mulai dari beban ringan dan rapikan teknik dulu."), color = Quiet, fontSize = 12.sp)
            AiPlan(exercises, goal, band, onAdd)
            Text(tr("An estimate, not medical advice. BMI does not tell muscle from fat.", "Perkiraan, bukan saran medis. BMI tidak membedakan otot dan lemak."), color = Quiet, fontSize = 12.sp)
        }
    }
}
