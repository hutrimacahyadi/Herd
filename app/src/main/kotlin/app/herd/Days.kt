package app.herd.wear

import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.scrollBy
import androidx.activity.compose.BackHandler
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.launch
import org.json.JSONArray

private val Blue = Color(0xff0e3c6d)
private val BackMuscles = setOf("Lats", "Upper Back", "Lower Back", "Traps", "Rear Delts", "Triceps", "Glutes", "Hamstrings", "Calves")
private val LegMuscles = setOf("Quads", "Hamstrings", "Glutes", "Calves", "Tibialis", "Adductors", "Abductors", "Hip Flexors")

class Move(val id: String, val name: String, val mode: String, val rest: Int, val sets: List<Pair<String, String>>)
class Day(val name: String, val count: Int, val minutes: Int, val muscles: List<String>, val moves: List<Move>)

private fun <T> JSONArray.map(read: JSONArray.(Int) -> T): List<T> = List(length()) { read(it) }

private fun days(json: String): List<Day> = JSONArray(json).map { i ->
    val o = getJSONObject(i)
    val moves = o.optJSONArray("moves") ?: JSONArray()
    Day(o.getString("name"), o.getInt("count"), o.getInt("min"), o.getJSONArray("muscles").map { getString(it) }, moves.map { m ->
        val move = getJSONObject(m)
        Move(move.optString("id"), move.optString("name"), move.optString("mode"), move.optInt("rest", 60),
            move.getJSONArray("sets").map { n -> getJSONArray(n).let { it.getString(0) to it.getString(1) } })
    })
}

/** A list that also turns with the crown. */
@Composable
private fun Page(state: LazyListState, content: LazyListScope.() -> Unit) {
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { focus.requestFocus() }
    LazyColumn(
        Modifier.fillMaxSize().background(Color.Black)
            .onRotaryScrollEvent { scope.launch { state.scrollBy(it.verticalScrollPixels) }; true }
            .focusRequester(focus).focusable(),
        state, PaddingValues(horizontal = 14.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, content = content,
    )
}

@Composable
internal fun Item(title: String, detail: String, highlight: Boolean = false, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (highlight) Color(0xff0e3c6d) else Color(0xff1c222b))
        .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
) {
    Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2)
    Text(detail, color = if (highlight) Color.White else Color.LightGray, fontSize = 12.sp)
}

@Composable
private fun Back(onClick: () -> Unit) = Box(
    Modifier.size(36.dp).clip(CircleShape).background(Color(0xff1c222b)).clickable(onClickLabel = "Kembali", onClick = onClick),
    Alignment.Center,
) { Text("‹", color = Color.White, fontSize = 22.sp) }

/** Programs, then one program with its muscles and exercises, then the sets of one exercise. */
@Composable
fun Days(onStart: (Int, Day, Boolean) -> Unit) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(emptyList<Day>()) }
    var today by remember { mutableIntStateOf(-1) }
    DisposableEffect(Unit) {
        val client = Wearable.getDataClient(context)
        fun load() {
            client.dataItems.addOnSuccessListener { items ->
                items.firstOrNull { it.uri.path == "/herd/programs" }?.let {
                    val map = DataMapItem.fromDataItem(it).dataMap
                    // Data from an older phone app must never close the watch app.
                    list = runCatching { days(map.getString("json") ?: "[]") }.getOrDefault(emptyList())
                    today = map.getInt("today", -1)
                    for (key in map.keySet()) if (key.startsWith("anim:")) map.getAsset(key)?.let { a -> Loops[key.removePrefix("anim:")] = a }
                }
                items.release()
            }
        }
        val listener = DataClient.OnDataChangedListener { load() }
        client.addListener(listener)
        load()
        onDispose { client.removeListener(listener) }
    }
    val prefs = context.getSharedPreferences("solo", android.content.Context.MODE_PRIVATE)
    var sync by remember { mutableStateOf(prefs.getBoolean("sync", true)) }
    var program by rememberSaveable { mutableStateOf(-1) }
    var exercise by rememberSaveable { mutableStateOf(-1) }
    val day = list.getOrNull(program)
    val move = day?.moves?.getOrNull(exercise)
    BackHandler(day != null) { if (move != null) exercise = -1 else program = -1 }
    val programs = rememberLazyListState()
    val moves = rememberLazyListState()
    if (day == null) Page(programs) {
        item { Text("Program", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        if (list.isEmpty()) item {
            Text("Buka Herd di HP untuk sinkron", color = Color.LightGray, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        // Today's program comes first.
        val order = list.indices.sortedBy { if (it == today) -1 else it }
        for (i in order) item {
            val d = list[i]
            Item(d.name, if (i == today) "Hari ini · ${d.count} latihan" else "${d.count} latihan · ${d.minutes} mnt", i == today) {
                program = i
                exercise = -1
            }
        }
        item { UpdateItem() }
    } else if (move == null) Page(moves) {
        item { Back { program = -1 } }
        item { Box(Modifier.size(150.dp)) { Body(day.muscles) } }
        item { Text(day.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center) }
        item { Text("${day.count} latihan · ${day.minutes} mnt", color = Color.LightGray, fontSize = 12.sp) }
        item { Item("Mulai latihan", if (sync) "Bersama HP" else "Di jam saja", true) { onStart(program, day, sync) } }
        item {
            Item("Sinkron HP: ${if (sync) "aktif" else "mati"}", if (sync) "Ketuk untuk latihan di jam saja" else "Ketuk untuk sinkron dengan HP") {
                sync = !sync
                prefs.edit().putBoolean("sync", sync).apply()
            }
        }
        day.moves.forEachIndexed { i, m -> item { Item(m.name, "${m.sets.size} set") { exercise = i } } }
    } else Page(rememberLazyListState()) {
        item { Back { exercise = -1 } }
        item { Loop(move.id, Modifier.size(140.dp)) }
        item { Text(move.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        fun row(a: String, b: String, c: String, color: Color) = item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                for (cell in listOf(a, b, c)) Text(cell, Modifier.weight(1f), color = color, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
        }
        row("Set", if (move.mode == "distance") "km" else if (move.mode == "time") "" else "kg", if (move.mode == "") "Reps" else "Detik", Color.Gray)
        move.sets.forEachIndexed { i, (kg, reps) ->
            row("${i + 1}", if (move.mode == "time") "" else kg.ifEmpty { "0" }, reps, Color.White)
        }
        item { Text("Istirahat ${move.rest} detik", color = Color.LightGray, fontSize = 12.sp) }
    }
}

/** The upper body, or the legs on a leg day, with the trained muscles in blue. */
@Composable
private fun Body(muscles: List<String>) {
    val assets = LocalContext.current.assets
    val legs = muscles.isNotEmpty() && muscles.count { it in LegMuscles } * 2 > muscles.size
    val side = if (muscles.count { it in BackMuscles } * 2 > muscles.size) "back" else "front"
    val view = (if (legs) "legs" else "upper") + "-" + side
    fun load(name: String) = runCatching { assets.open("watch/$name.webp").use { BitmapFactory.decodeStream(it).asImageBitmap() } }.getOrNull()
    val base = remember(view) { load(view) }
    val layers = remember(view, muscles) { muscles.mapNotNull { load("$view-$it") } }
    Canvas(Modifier.fillMaxSize()) {
        val image = base ?: return@Canvas
        val width = (size.width * 0.76f).toInt()
        val to = IntOffset((size.width.toInt() - width) / 2, (size.height * 0.04f).toInt())
        drawImage(image, dstOffset = to, dstSize = IntSize(width, width))
        // Modulate keeps the shading of the muscle under the blue.
        for (layer in layers) drawImage(layer, dstOffset = to, dstSize = IntSize(width, width), colorFilter = ColorFilter.tint(Blue, BlendMode.Modulate))
    }
}
