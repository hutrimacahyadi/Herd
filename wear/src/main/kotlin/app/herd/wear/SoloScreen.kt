package app.herd.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlin.math.max

private fun String.step(by: Double) = max((replace(',', '.').toDoubleOrNull() ?: 0.0) + by, 0.0).toString().removeSuffix(".0")

@Composable
fun SoloScreen(text: String, onEnd: () -> Unit) {
    val context = LocalContext.current
    val workout = JSONObject(text)
    val items = workout.getJSONArray("items")
    var at by rememberSaveable { mutableStateOf(0) }
    var looking by remember { mutableStateOf(false) }
    val item = items.getJSONObject(at.coerceIn(0, items.length() - 1))
    val sets = item.getJSONArray("sets")
    val set = (0 until sets.length()).firstOrNull { !sets.getJSONObject(it).getBoolean("done") }
    fun edit(change: (JSONObject) -> Unit) = Solo.change(context) { w ->
        change(w.getJSONArray("items").getJSONObject(at).getJSONArray("sets").getJSONObject(set!!))
    }
    val pager = rememberPagerState { 2 }
    HorizontalPager(pager, Modifier.fillMaxSize().background(Color.Black)) { page ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 24.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
        ) {
            if (page == 1) {
                Text("♥ ${if (Live.bpm > 0) Live.bpm else "–"}", color = Color.White, fontSize = 40.sp)
                Text("${Live.kcal} kcal", color = Color.LightGray, fontSize = 16.sp)
                Item(t("Finish workout", "Selesai latihan"), t("Save results", "Simpan hasil"), true) {
                    Solo.finish(context)
                    onEnd()
                }
            } else {
                Text(item.getString("name"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
                if (set == null) Text(t("All sets done", "Semua set selesai"), color = Color.LightGray, fontSize = 13.sp)
                else {
                    val row = sets.getJSONObject(set)
                    val mode = item.getString("mode")
                    Text("Set ${set + 1}/${sets.length()}", color = Color.LightGray, fontSize = 12.sp)
                    if (mode != "time") Adjust("${row.getString("kg").ifEmpty { "0" }} ${if (mode == "distance") "km" else "kg"}") { sign ->
                        edit { it.put("kg", it.getString("kg").step(sign * if (mode == "distance") 0.5 else 2.5)) }
                    }
                    Adjust("${row.getString("reps")} ${if (mode == "") "reps" else t("sec", "dtk")}") { sign ->
                        edit { it.put("reps", it.getString("reps").step(sign * if (mode == "") 1.0 else 5.0)) }
                    }
                    Item(t("Set done", "Set selesai"), t("Start rest", "Mulai istirahat"), true) {
                        Solo.change(context) { w ->
                            w.getJSONArray("items").getJSONObject(at).getJSONArray("sets").getJSONObject(set).put("done", true)
                            w.put("restEnd", System.currentTimeMillis() + item.getInt("rest") * 1000L)
                        }
                    }
                }
                Item(t("Show movement", "Lihat gerakan"), t("Animation", "Animasi")) { looking = true }
                if (at < items.length() - 1) Item(t("Next", "Berikutnya"), items.getJSONObject(at + 1).getString("name")) { at++ }
                if (at > 0) Item(t("Previous", "Sebelumnya"), items.getJSONObject(at - 1).getString("name")) { at-- }
            }
        }
    }
    if (looking) Looking(item.getString("id")) { looking = false }
    Rest(workout.getLong("restEnd")) { Solo.change(context) { it.put("restEnd", 0L) } }
}

@Composable
private fun Adjust(label: String, change: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Round("−") { change(-1) }
    Text(label, Modifier.width(84.dp), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Round("+") { change(1) }
}
