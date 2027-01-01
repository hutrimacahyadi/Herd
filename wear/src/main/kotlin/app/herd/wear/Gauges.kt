package app.herd.wear

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** A tap does one thing; holding until the button has filled does the other. */
@Composable
fun HoldButton(title: String, width: Dp, height: Dp, onTap: () -> Unit, onHold: () -> Unit) {
    val fill = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    Box(
        Modifier.size(width, height).clip(CircleShape).background(Color(0xff0e3c6d))
            .drawBehind { drawRect(Color(0xffd9363e), size = Size(size.width * fill.value, size.height)) }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    var held = false
                    val began = System.currentTimeMillis()
                    val job = scope.launch {
                        fill.animateTo(1f, tween(1500, easing = LinearEasing))
                        held = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        hold()
                    }
                    val released = tryAwaitRelease()
                    job.cancel()
                    scope.launch { fill.snapTo(0f) }
                    if (released && !held && System.currentTimeMillis() - began < 400) tap()
                })
            },
        Alignment.Center,
    ) { Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** Time, heart rate and calories inside a ring that follows the heart rate. */
@Composable
fun HeartPage(d: Dp, elapsed: () -> Long, paused: Boolean, button: @Composable () -> Unit) {
    var time by remember { mutableLongStateOf(elapsed()) }
    val read by rememberUpdatedState(elapsed)
    LaunchedEffect(Unit) {
        while (true) {
            time = read()
            delay(200)
        }
    }
    val bpm = Live.bpm
    val level = ((bpm - 60) / 130f).coerceIn(0f, 1f)
    val color = when {
        bpm < 100 -> Color(0xff4da8ff)
        bpm < 130 -> Color(0xff3ddc84)
        bpm < 160 -> Color(0xffffa726)
        else -> Color(0xffff4d5a)
    }
    val sweep by animateFloatAsState(270f * level, label = "heart")
    val beat by rememberInfiniteTransition(label = "beat").animateFloat(
        1f, 1.25f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "beat",
    )
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(7.dp)) {
            val line = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
            drawArc(Color(0xff1c222b), 135f, 270f, false, Offset.Zero, size, style = line)
            if (bpm > 0) drawArc(color, 135f, sweep, false, Offset.Zero, size, style = line)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (paused) t("Paused", "Dijeda") else clock(time), color = if (paused) Color(0xffffa726) else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("♥", Modifier.graphicsLayer { val s = if (bpm > 0 && !paused) beat else 1f; scaleX = s; scaleY = s }, color = color, fontSize = 20.sp)
                Spacer(Modifier.width(6.dp))
                Text(if (bpm > 0) "$bpm" else "–", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black)
            }
            Text("${Live.kcal} kcal · ${t("avg", "rata2")} ${if (Live.average > 0) Live.average else "–"}", color = Color.LightGray, fontSize = 11.sp)
            Spacer(Modifier.height(d * 0.04f))
            button()
        }
    }
}
