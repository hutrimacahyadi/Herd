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
private fun NumberField(saved: SharedPreferences, key: String, hint: String, text: String, modifier: Modifier, onChange: (String) -> Unit) =
    Column(modifier) {
        Text(hint, color = Quiet, fontSize = 12.sp)
        BasicTextField(
            text, { onChange(it.take(5)); saved.edit().putString(key, it.take(5)).apply() },
            Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(12.dp)).padding(12.dp),
            textStyle = TextStyle(color = Ink, fontSize = 16.sp), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
    }

@Composable
private fun Choice(saved: SharedPreferences, key: String, options: List<Pair<String, String>>, initial: String): String {
    var value by remember { mutableStateOf(saved.getString(key, initial) ?: initial) }
    Segments(options, value) { value = it; saved.edit().putString(key, it).apply() }
    return value
}

/** Mifflin-St Jeor energy estimate; BMI bands are the Asia-Pacific ones. For adults only. */
@Composable
fun NutritionPanel(saved: SharedPreferences, exercises: List<Exercise>) {
    val lastWeight = saved.getString("weights", "")!!.substringAfterLast('=', "")
    var kgText by remember(lastWeight) { mutableStateOf(saved.getString("bodyKg", lastWeight) ?: lastWeight) }
    var cmText by remember { mutableStateOf(saved.getString("bodyCm", "") ?: "") }
    var ageText by remember { mutableStateOf(saved.getString("bodyAge", "") ?: "") }
    var sex by remember { mutableStateOf(saved.getString("bodySex", "m") ?: "m") }
    var active by remember { mutableStateOf(saved.getString("bodyActive", "1.375") ?: "1.375") }
    var picked by remember { mutableStateOf(saved.getString("bodyGoal", null)) }

    fun number(t: String) = t.replace(',', '.').toFloatOrNull()
    val kg = number(kgText)?.takeIf { it in 30f..300f }
    val cm = number(cmText)?.takeIf { it in 120f..230f }
    val age = number(ageText)
    val ready = kg != null && cm != null && age != null && age >= 18
    val bmi = if (kg != null && cm != null) kg / (cm / 100 * cm / 100) else 0f
    val goal = if (bmi < 18.5f) "build" else picked ?: if (bmi >= 23f) "cut" else "build"
    var calories = 0f
    var protein = 0f
    if (ready) {
        val base = 10 * kg!! + 6.25f * cm!! - 5 * age!! + if (sex == "m") 5 else -161
        val daily = base * active.toFloat()
        calories = if (goal == "build") daily + 300 else maxOf(daily - 500, base, if (sex == "m") 1500f else 1200f)
        // Above BMI 25, protein follows the weight at BMI 25, not total weight.
        protein = 1.6f * minOf(kg, 25 * cm / 100 * cm / 100)
    }
    val result = "${(calories / 10).roundToInt() * 10} kcal · ${protein.roundToInt()} g protein"

    Fold(tr("Calories and protein", "Kalori dan protein"), if (ready) result else tr("Fill in your data", "Isi data tubuh")) {
        if (ready) {
            val band = when {
                bmi < 18.5f -> tr("underweight", "berat kurang")
                bmi < 23f -> tr("normal", "normal")
                bmi < 25f -> tr("above normal", "berlebih")
                else -> tr("obese range", "rentang obesitas")
            }
            Text("BMI ${"%.1f".format(bmi)} ($band)", color = Ink, fontSize = 14.sp)
            if (bmi >= 18.5f) Segments(listOf(tr("Build muscle", "Bangun otot") to "build", tr("Lose weight", "Turunkan berat") to "cut"), goal) {
                picked = it; saved.edit().putString("bodyGoal", it).apply()
            }
        } else if (age != null && age < 18) {
            Text(tr("These targets are for adults. Ask a doctor or dietitian.", "Hitungan ini untuk orang dewasa. Tanyakan ke dokter atau ahli gizi."), color = Ink, fontSize = 13.sp)
        }
        FoldRow(tr("Body data", "Data tubuh"), "") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(saved, "bodyKg", tr("Weight (kg)", "Berat (kg)"), kgText, Modifier.weight(1f)) { kgText = it }
                NumberField(saved, "bodyCm", tr("Height (cm)", "Tinggi (cm)"), cmText, Modifier.weight(1f)) { cmText = it }
                NumberField(saved, "bodyAge", tr("Age", "Usia"), ageText, Modifier.weight(1f)) { ageText = it }
            }
            sex = Choice(saved, "bodySex", listOf(tr("Male", "Pria") to "m", tr("Female", "Wanita") to "f"), "m")
            Text(tr("Daily activity", "Aktivitas harian"), color = Quiet, fontSize = 12.sp)
            active = Choice(saved, "bodyActive", listOf(tr("Low", "Ringan") to "1.375", tr("Medium", "Sedang") to "1.55", tr("High", "Berat") to "1.725"), "1.375")
        }
        if (ready) FoldRow(tr("Suggested moves", "Saran gerakan"), tr("3 days a week", "3 hari seminggu")) {
            val build = goal == "build"
            val wanted = if (build) listOf("Barbell Squat", "Barbell Bench Press", "Lat Pulldown", "Barbell Romanian Deadlift", "Barbell Overhead Press", "Barbell Bent Over Row")
            else listOf("Dumbbell Goblet Squat", "Push Up", "Lat Pulldown", "Barbell Hip Thrust", "Dumbbell Bench Press", "Bodyweight Squat")
            Text(
                if (build) tr("3–4 sets of 8–12 reps, rest 90 seconds", "3–4 set, 8–12 repetisi, istirahat 90 detik")
                else tr("3 sets of 10–15 reps, plus 150 minutes of brisk walking a week", "3 set, 10–15 repetisi, ditambah jalan cepat 150 menit seminggu"),
                color = Quiet, fontSize = 13.sp,
            )
            Text(wanted.filter { w -> exercises.any { it.name == w } }.joinToString(", "), color = Ink, fontSize = 14.sp)
        }
        Text(tr("An estimate, not medical advice.", "Perkiraan, bukan saran medis."), color = Quiet, fontSize = 12.sp)
    }
}
