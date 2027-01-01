package app.herd.wear

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import java.nio.ByteBuffer
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.delay

/** The language of the phone: Indonesian or English. */
var Lang by mutableStateOf(java.util.Locale.getDefault().language)
fun t(en: String, id: String) = if (Lang == "in" || Lang == "id") id else en

// Read as plain bytes first: decoding straight from the assets gave no picture on the watch.
private fun bytes(context: android.content.Context, id: String) = context.assets.open("anim/$id.webp").use { it.readBytes() }

/** A still picture. BitmapFactory takes the first frame of a loop. */
private fun still(data: ByteArray) = checkNotNull(BitmapFactory.decodeByteArray(data, 0, data.size)) { "decode ${data.size} B" }

/** The movement of an exercise, from the pictures inside the watch app. */
@Composable
fun Loop(id: String, modifier: Modifier) {
    val context = LocalContext.current
    // The loop if the watch can play it, else its first frame, else the reason.
    val loaded = remember(id) {
        runCatching {
            val data = bytes(context, id)
            runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(data))) }
                .getOrElse { BitmapDrawable(context.resources, still(data)) }
        }
    }
    Box(modifier.clip(CircleShape).background(Color.White), Alignment.Center) {
        val ready = loaded.getOrNull()
        if (ready == null) Text(
            "${t("No picture", "Belum ada gambar")}\n$id\n${loaded.exceptionOrNull()?.javaClass?.simpleName}: ${loaded.exceptionOrNull()?.message}",
            Modifier.padding(14.dp), color = Color.Gray, fontSize = 9.sp, textAlign = TextAlign.Center,
        )
        else AndroidView({ ImageView(it) }, Modifier.fillMaxSize().padding(8.dp)) {
            it.setImageDrawable(ready)
            (ready as? AnimatedImageDrawable)?.start()
        }
    }
}

/** The first frame, still, for a list. */
@Composable
fun Thumb(id: String) {
    val context = LocalContext.current
    val image = remember(id) { runCatching { still(bytes(context, id)).asImageBitmap() }.getOrNull() }
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White)) {
        if (image != null) Image(image, null, Modifier.fillMaxSize().padding(2.dp))
    }
}

@Composable
fun Looking(id: String, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = t("Close", "Tutup"), onClick = onClose).padding(14.dp)) {
        Loop(id, Modifier.fillMaxSize())
    }
}

@Composable
fun Round(label: String, size: Dp = 34.dp, onClick: () -> Unit) = Box(
    Modifier.size(size).clip(CircleShape).background(Color(0xff1c222b)).clickable(onClick = onClick), Alignment.Center,
) { Text(label, color = Color.White, fontSize = 20.sp) }

/** The rest, full screen: a ring that fills until the rest is over. */
@Composable
fun Rest(end: Long, onSkip: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // The length is what was left when this rest was first seen.
    val total = remember(end) { (end - System.currentTimeMillis()).coerceAtLeast(1) }
    var skipped by remember { mutableLongStateOf(0) }
    LaunchedEffect(end) {
        do {
            now = System.currentTimeMillis()
            delay(50)
        } while (now < end)
    }
    if (end <= now || skipped == end) return
    val full = (1f - (end - now) / total.toFloat()).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {}, Alignment.Center) {
        val left = (end - now + 999) / 1000
        val color = if (left <= 3) Color(0xffffa726) else Color(0xff4da8ff)
        Canvas(Modifier.fillMaxSize()) {
            val inset = 9.dp.toPx()
            val box = Size(size.width - inset * 2, size.height - inset * 2)
            val line = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
            drawArc(Color(0xff1c222b), 0f, 360f, false, Offset(inset, inset), box, style = line)
            // The ring empties as the rest runs out, with a soft glow under it.
            drawArc(color.copy(alpha = 0.25f), -90f, 360f * (1f - full), false, Offset(inset, inset), box, style = Stroke(16.dp.toPx(), cap = StrokeCap.Round))
            drawArc(color, -90f, 360f * (1f - full), false, Offset(inset, inset), box, style = line)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("REST", "ISTIRAHAT"), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(clock(left * 1000), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Black)
            if (Live.bpm > 0) Text("♥ ${Live.bpm}", color = Color(0xffff4d5a), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(20.dp))
        }
        // A small pill near the bottom. The area that takes the tap is larger than the pill.
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).size(96.dp, 48.dp)
                .clickable { skipped = end; onSkip() },
            Alignment.Center,
        ) {
            Text(
                t("Skip", "Lewati"),
                Modifier.clip(CircleShape).background(Color(0xff1c222b)).padding(horizontal = 18.dp, vertical = 6.dp),
                color = Color.White, fontSize = 13.sp,
            )
        }
    }
}

/** The way out of a workout screen, at the top. The area that takes the tap is larger than the pill. */
@Composable
fun HomeChip(modifier: Modifier, onClick: () -> Unit) = Box(modifier.size(88.dp, 26.dp).clickable(onClick = onClick), Alignment.Center) {
    Text(
        "‹ ${t("Home", "Beranda")}",
        Modifier.background(Color(0xff1c222b), CircleShape).padding(horizontal = 9.dp, vertical = 2.dp),
        color = Color.White, fontSize = 10.sp, maxLines = 1,
    )
}
