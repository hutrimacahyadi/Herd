package app.herd.wear

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

private fun String.step(by: Double) = max((replace(',', '.').toDoubleOrNull() ?: 0.0) + by, 0.0).toString().removeSuffix(".0")

@Composable
fun SoloScreen(text: String, at: Int, onAt: (Int) -> Unit, onHome: () -> Unit, onEnd: () -> Unit) {
    val context = LocalContext.current
    val workout = JSONObject(text)
    val items = workout.getJSONArray("items")
    BackHandler(onBack = onHome)
    val paused = workout.optLong("pausedAt") > 0
    var looking by remember { mutableStateOf(false) }
    val item = items.getJSONObject(at.coerceIn(0, items.length() - 1))
    val sets = item.getJSONArray("sets")
    val set = (0 until sets.length()).firstOrNull { !sets.getJSONObject(it).getBoolean("done") }
    fun edit(change: (JSONObject) -> Unit) = Solo.change(context) { w ->
        change(w.getJSONArray("items").getJSONObject(at).getJSONArray("sets").getJSONObject(set!!))
    }
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    fun go(to: Int) {
        onAt(to)
        scope.launch { pager.scrollToPage(0) }
    }
    val density = LocalDensity.current
    // Every size is a share of the round screen, and a large system font must not push text off it.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1f))) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val d = min(maxWidth, maxHeight)
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                when (page) {
                    // Page one: the set to do.
                    0 -> Column(Modifier.fillMaxSize().padding(top = d * 0.11f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(d * 0.62f, d * 0.14f), Alignment.Center) {
                            Text(item.getString("name"), color = Color.White, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        if (set == null) {
                            Spacer(Modifier.height(d * 0.12f))
                            Text(t("All sets done", "Semua set selesai"), color = Color.LightGray, fontSize = 14.sp)
                            Spacer(Modifier.height(d * 0.12f))
                            if (at < items.length() - 1) Pill(t("Next", "Berikutnya"), null, d * 0.6f, d * 0.18f, true) { go(at + 1) }
                        } else {
                            val row = sets.getJSONObject(set)
                            val mode = item.getString("mode")
                            Box(Modifier.height(d * 0.09f), Alignment.Center) {
                                Text("Set ${set + 1}/${sets.length()}", color = Color.LightGray, fontSize = 11.sp)
                            }
                            if (mode != "time") Adjust("${row.getString("kg").ifEmpty { "0" }} ${if (mode == "distance") "km" else "kg"}", d) { sign ->
                                edit { it.put("kg", it.getString("kg").step(sign * if (mode == "distance") 0.5 else 2.5)) }
                            } else Spacer(Modifier.height(d * 0.15f))
                            Spacer(Modifier.height(d * 0.01f))
                            Adjust("${row.getString("reps")} ${if (mode == "") "reps" else t("sec", "dtk")}", d) { sign ->
                                edit { it.put("reps", it.getString("reps").step(sign * if (mode == "") 1.0 else 5.0)) }
                            }
                            Spacer(Modifier.height(d * 0.03f))
                            Pill(if (paused) t("Resume", "Lanjutkan") else t("Set done", "Set selesai"), null, d * 0.6f, d * 0.17f, true) {
                                if (paused) Solo.pause(context) else Solo.change(context) { w ->
                                    w.getJSONArray("items").getJSONObject(at).getJSONArray("sets").getJSONObject(set).put("done", true)
                                    w.put("restEnd", System.currentTimeMillis() + item.getInt("rest") * 1000L)
                                }
                            }
                        }
                    }
                    // Page two: change the sets, the movement and the other exercises.
                    1 -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(d * 0.03f, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                        fun change(edit: (JSONArray) -> Unit) {
                            Solo.change(context) { edit(it.getJSONArray("items").getJSONObject(at).getJSONArray("sets")) }
                            scope.launch { pager.scrollToPage(0) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(d * 0.02f)) {
                            Pill("+ Set", null, d * 0.32f, d * 0.14f, true) {
                                change { it.put(JSONObject(it.getJSONObject(it.length() - 1).toString()).put("done", false)) }
                            }
                            // The last set cannot go: use Next to leave the exercise.
                            Pill(t("Skip set", "Lewati"), null, d * 0.32f, d * 0.14f) {
                                if (set != null && sets.length() > 1) change { it.remove(set) }
                            }
                        }
                        Pill(t("Show movement", "Lihat gerakan"), null, d * 0.72f, d * 0.14f) { looking = true }
                        if (at < items.length() - 1) Pill(t("Next", "Berikutnya"), items.getJSONObject(at + 1).getString("name"), d * 0.76f, d * 0.17f) { go(at + 1) }
                        if (at > 0) Pill(t("Previous", "Sebelumnya"), items.getJSONObject(at - 1).getString("name"), d * 0.64f, d * 0.17f) { go(at - 1) }
                    }
                    // Page three: time and heart. Tap to pause, hold to finish.
                    else -> HeartPage(d, { Solo.elapsed(workout) }, paused) {
                        HoldButton(if (paused) t("Resume", "Lanjut") else t("Pause", "Jeda"), d * 0.6f, d * 0.17f, { Solo.pause(context) }) {
                            Solo.finish(context)
                            onEnd()
                        }
                        Text(t("Hold to finish", "Tahan untuk selesai"), color = Color.Gray, fontSize = 9.sp)
                    }
                }
            }
            if (pager.currentPage == 0) HomeChip(Modifier.align(Alignment.TopCenter), onHome)
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = d * 0.06f), Arrangement.spacedBy(5.dp)) {
                repeat(3) { Box(Modifier.size(5.dp).clip(CircleShape).background(if (it == pager.currentPage) Color.White else Color.DarkGray)) }
            }
        }
    }
    if (looking) Looking(item.getString("id")) { looking = false }
    Rest(workout.getLong("restEnd")) { Solo.change(context) { it.put("restEnd", 0L) } }
}

@Composable
private fun Adjust(label: String, d: Dp, change: (Int) -> Unit) = Row(Modifier.height(d * 0.15f), verticalAlignment = Alignment.CenterVertically) {
    Round("−", d * 0.15f) { change(-1) }
    Text(label, Modifier.width(d * 0.38f), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
    Round("+", d * 0.15f) { change(1) }
}

/** A button of a fixed size, so it can be kept inside the round screen. */
@Composable
internal fun Pill(title: String, detail: String?, width: Dp, height: Dp, highlight: Boolean = false, onClick: () -> Unit) = Column(
    Modifier.size(width, height).clip(CircleShape).background(Color(if (highlight) 0xff0e3c6d else 0xff1c222b))
        .clickable(onClick = onClick).padding(horizontal = 14.dp),
    Arrangement.Center, Alignment.CenterHorizontally,
) {
    Text(title, color = Color.White, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (detail != null) Text(detail, color = Color.LightGray, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
