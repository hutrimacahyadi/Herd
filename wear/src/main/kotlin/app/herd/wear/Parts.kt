package app.herd.wear

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import java.nio.ByteBuffer
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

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
fun Round(label: String, onClick: () -> Unit) = Box(
    Modifier.size(34.dp).clip(CircleShape).background(Color(0xff1c222b)).clickable(onClick = onClick), Alignment.Center,
) { Text(label, color = Color.White, fontSize = 20.sp) }

/** The rest, full screen: water that rises inside a ring until the rest is over. */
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
    val wave by rememberInfiniteTransition(label = "wave")
        .animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "phase")
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {}, Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val level = size.height * (1 - full)
            for ((shift, color) in listOf(PI.toFloat() to Color(0x800e3c6d), 0f to Color(0xff0e3c6d))) {
                val water = Path()
                water.moveTo(0f, size.height)
                for (i in 0..40) {
                    val x = size.width * i / 40
                    water.lineTo(x, level + sin(i / 40f * 2 * PI.toFloat() + wave + shift) * 6.dp.toPx())
                }
                water.lineTo(size.width, size.height)
                water.close()
                drawPath(water, color)
            }
            val inset = 6.dp.toPx()
            val box = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(Color(0xff4da8ff), -90f, 360f * full, false, Offset(inset, inset), box, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("Rest", "Istirahat"), color = Color.White, fontSize = 13.sp)
            Text("${(end - now + 999) / 1000}", color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Black)
            Item(t("Skip", "Lewati"), t("Next set", "Lanjut set")) {
                skipped = end
                onSkip()
            }
        }
    }
}
