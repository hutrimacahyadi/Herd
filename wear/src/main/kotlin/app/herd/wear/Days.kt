package app.herd.wear

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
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

private val Blue = Color(0xff1e90ff)
private val BackMuscles = setOf("Lats", "Upper Back", "Lower Back", "Traps", "Rear Delts", "Triceps", "Glutes", "Hamstrings", "Calves")
private val LegMuscles = setOf("Quads", "Hamstrings", "Glutes", "Calves", "Tibialis", "Adductors", "Abductors", "Hip Flexors")

private data class Day(val name: String, val count: Int, val minutes: Int, val muscles: List<String>)

private fun days(item: DataItem): List<Day> {
    val all = JSONArray(DataMapItem.fromDataItem(item).dataMap.getString("json") ?: "[]")
    return List(all.length()) { i ->
        val o = all.getJSONObject(i)
        val m = o.getJSONArray("muscles")
        Day(o.getString("name"), o.getInt("count"), o.getInt("min"), List(m.length()) { m.getString(it) })
    }
}

/** One page for each training day. Tap a page to start. */
@Composable
fun Days(onStart: (Int) -> Unit) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(emptyList<Day>()) }
    DisposableEffect(Unit) {
        val client = Wearable.getDataClient(context)
        fun load() {
            client.dataItems.addOnSuccessListener { items ->
                items.firstOrNull { it.uri.path == "/herd/programs" }?.let { list = days(it) }
                items.release()
            }
        }
        val listener = DataClient.OnDataChangedListener { load() }
        client.addListener(listener)
        load()
        onDispose { client.removeListener(listener) }
    }
    val pager = rememberPagerState { maxOf(list.size, 1) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onRotaryScrollEvent {
                val next = pager.currentPage + if (it.verticalScrollPixels > 0) 1 else -1
                if (!pager.isScrollInProgress) scope.launch { pager.animateScrollToPage(next.coerceIn(0, pager.pageCount - 1)) }
                true
            }.focusRequester(focus).focusable(),
    ) {
        VerticalPager(pager, Modifier.fillMaxSize()) { page ->
            val day = list.getOrNull(page)
            Box(Modifier.fillMaxSize().clickable { onStart(if (day == null) -1 else page) }, Alignment.Center) {
                Body(day?.muscles.orEmpty())
                Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(day?.name ?: "Start", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    Text(
                        day?.let { "${it.count} exercises, ${it.minutes} min" } ?: "Buka Herd di HP untuk sinkron",
                        color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val inset = 7.dp.toPx()
            drawArc(Blue, -50f, 30f, false, Offset(inset, inset), size.copy(size.width - inset * 2, size.height - inset * 2),
                style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            val count = minOf(list.size, 7)
            val first = (pager.currentPage - 3).coerceIn(0, maxOf(list.size - count, 0))
            for (i in 0 until count) drawCircle(
                if (first + i == pager.currentPage) Blue else Color.Gray, 3.dp.toPx(),
                Offset(14.dp.toPx(), center.y + (i - (count - 1) / 2f) * 11.dp.toPx()),
            )
        }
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
