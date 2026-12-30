package app.herd

import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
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
import kotlin.math.roundToInt

@Composable
private fun NumberField(saved: SharedPreferences, key: String, hint: String, text: String, modifier: Modifier, onChange: (String) -> Unit) =
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        Text(hint, color = Quiet, fontSize = 12.sp)
        BasicTextField(
            text, { onChange(it.take(5)); saved.edit().putString(key, it.take(5)).apply() },
            Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(12.dp)).padding(14.dp),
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
fun NutritionPanel(saved: SharedPreferences) {
    val lastWeight = saved.getString("weights", "")!!.substringAfterLast('=', "")
    var kgText by remember(lastWeight) { mutableStateOf(saved.getString("bodyKg", lastWeight) ?: lastWeight) }
    var cmText by remember { mutableStateOf(saved.getString("bodyCm", "") ?: "") }
    var ageText by remember { mutableStateOf(saved.getString("bodyAge", "") ?: "") }
    var sex by remember { mutableStateOf(saved.getString("bodySex", "m") ?: "m") }
    var active by remember { mutableStateOf(saved.getString("bodyActivity", "mid") ?: "mid") }
    var picked by remember { mutableStateOf(saved.getString("bodyGoal", null)) }

    fun number(t: String) = t.replace(',', '.').toFloatOrNull()
    val kg = number(kgText)?.takeIf { it in 30f..300f }
    val cm = number(cmText)?.takeIf { it in 120f..230f }
    val age = number(ageText)
    val ready = kg != null && cm != null && age != null && age >= 18
    val bmi = if (kg != null && cm != null) kg / (cm / 100 * cm / 100) else 0f
    val goal = if (bmi < 18.5f) "build" else picked ?: if (bmi >= 23f) "cut" else "build"
    var maintain = 0f
    var calories = 0f
    var protein = 0f
    var fat = 0f
    var carbs = 0f
    if (ready) {
        val base = 10 * kg!! + 6.25f * cm!! - 5 * age!! + if (sex == "m") 5 else -161
        maintain = base * when (active) { "low" -> 1.2f; "high" -> 1.55f; else -> 1.375f }
        // A surplus only for lean bodies; above BMI 25 muscle is built in a small deficit.
        val change = when {
            goal == "cut" -> -500
            bmi < 23f -> 250
            bmi < 25f -> 0
            else -> -250
        }
        calories = maxOf(maintain + change, minOf(maintain, maxOf(base, if (sex == "m") 1500f else 1200f)))
        // Above BMI 25, protein follows the weight at BMI 25, not total weight.
        protein = (if (goal == "cut") 1.8f else 1.6f) * minOf(kg, 25 * cm / 100 * cm / 100)
        fat = calories * 0.25f / 9
        carbs = maxOf(calories - protein * 4 - fat * 9, 0f) / 4
    }
    fun round(v: Float) = (v / 10).roundToInt() * 10
    val result = "${round(calories)} kcal, ${protein.roundToInt()} g protein"

    Fold(tr("Calories and protein", "Kalori dan protein"), if (ready) result else tr("Fill in your data", "Isi data tubuh")) {
        if (ready) {
            Row(verticalAlignment = Alignment.Bottom) {
                AnimatedContent(
                    round(calories),
                    transitionSpec = { slideInVertically(tween(260)) { it } togetherWith slideOutVertically(tween(260)) { -it } },
                    label = "kcal",
                ) { Text("$it", color = Ink, style = TextStyle(fontFeatureSettings = "tnum"), fontSize = 48.sp, fontWeight = FontWeight.Black) }
                Text(tr("kcal a day", "kcal per hari"), Modifier.padding(start = 8.dp, bottom = 12.dp), color = Quiet, fontSize = 14.sp)
            }
            val macros = listOf(Triple("Protein", protein, Color(0xffff8a7a)), Triple(tr("Carbs", "Karbo"), carbs, Color(0xfff5b83d)), Triple(tr("Fat", "Lemak"), fat, Color(0xff5fd3a8)))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((name, grams, color) in macros) Column(Modifier.weight(1f).background(color, RoundedCornerShape(16.dp)).padding(12.dp)) {
                    Text("${grams.roundToInt()} g", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Black)
                    Text(name, color = Color.Black, fontSize = 12.sp)
                }
            }
            Text(tr("To stay the same weight: about ${round(maintain)} kcal", "Biar berat tetap: sekitar ${round(maintain)} kcal"), color = Quiet, fontSize = 13.sp)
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
        FoldRow(tr("Body data", "Data tubuh"), if (ready) "$kgText kg, $cmText cm, $ageText " + tr("yrs", "thn") else "") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(saved, "bodyKg", tr("Weight (kg)", "Berat (kg)"), kgText, Modifier.weight(1f)) { kgText = it }
                NumberField(saved, "bodyCm", tr("Height (cm)", "Tinggi (cm)"), cmText, Modifier.weight(1f)) { cmText = it }
                NumberField(saved, "bodyAge", tr("Age", "Usia"), ageText, Modifier.weight(1f)) { ageText = it }
            }
            sex = Choice(saved, "bodySex", listOf(tr("Male", "Pria") to "m", tr("Female", "Wanita") to "f"), "m")
            Text(tr("Exercise per week", "Olahraga per minggu"), color = Quiet, fontSize = 13.sp)
            active = Choice(saved, "bodyActivity", listOf(tr("Rarely", "Jarang") to "low", "1–3×" to "mid", "4–5×" to "high"), "mid")
        }
        Text(tr("Estimate only. Watch your weight for 2 weeks, then adjust.", "Cuma perkiraan. Pantau berat 2 minggu, lalu sesuaikan."), color = Quiet, fontSize = 12.sp)
    }
}
