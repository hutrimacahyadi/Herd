package app.herd

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

// Mist is the edge of the player's soft backdrop, so the 3D stage has no border.
// Follows the dark mode of the phone.
var Dark by mutableStateOf(false)
val Mist get() = Color(if (Dark) 0xff11151b else 0xfff2f5f9)
val Card get() = Color(if (Dark) 0xff1b222c else 0xffffffff)
val Ink get() = Color(if (Dark) 0xffedf2f8 else 0xff18222e)
val Quiet get() = Color(if (Dark) 0xffa2aebd else 0xff546171)
val Primary = Color(0xff0e3c6d)

/** One height for every button, tab and input. */
val Touch = 48.dp
val Coral = Color(0xffd93a30)
val Mint = Color(0xff0e3c6d)

/** Blue that stays readable as text on both themes. */
val Accent get() = Color(if (Dark) 0xff90c8ff else 0xff0e3c6d)
val Danger get() = Color(if (Dark) 0xffff8a80 else 0xffb3261e)

/**
 * PRIMARY is the one main action of a screen, SECONDARY a helpful one, NEUTRAL everything
 * else (back, cancel), and DANGER one that removes something.
 */
enum class Style { PRIMARY, SECONDARY, NEUTRAL, DANGER }

@Composable
fun Action(
    text: String, modifier: Modifier = Modifier, style: Style = Style.SECONDARY,
    enabled: Boolean = true, onClick: () -> Unit,
) {
    val fill = when {
        !enabled -> Ink.copy(alpha = 0.06f)
        style == Style.PRIMARY -> Primary
        style == Style.SECONDARY -> Primary.copy(alpha = if (Dark) 0.24f else 0.12f)
        style == Style.DANGER -> Coral.copy(alpha = if (Dark) 0.18f else 0.10f)
        else -> Color.Transparent
    }
    val content = when {
        !enabled -> Ink.copy(alpha = 0.38f)
        style == Style.PRIMARY -> Color.White
        style == Style.SECONDARY -> Accent
        style == Style.DANGER -> Danger
        else -> Ink
    }
    val edge = if (style == Style.NEUTRAL && enabled) Ink.copy(alpha = 0.22f) else Color.Transparent
    Box(
        modifier.then(if (enabled) Modifier.press(onClick) else Modifier.semantics { disabled() })
            .clip(CircleShape).background(fill).border(1.dp, edge, CircleShape)
            .heightIn(min = Touch).padding(horizontal = 20.dp),
        Alignment.Center,
    ) {
        Text(text, color = content, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** A choice that is on or off, such as a tab of a segmented control. */
@Composable
fun Chip(text: String, active: Boolean, modifier: Modifier = Modifier, color: Color = Ink, idle: Color = Mist, onClick: () -> Unit) {
    Box(
        modifier.press(onClick).clip(CircleShape).background(animateColorAsState(if (active) color else idle, label = "chip").value)
            .semantics { selected = active }.heightIn(min = Touch).padding(horizontal = 18.dp),
        Alignment.Center,
    ) {
        Text(text, color = if (active) (if (color == Ink) Card else Color.White) else Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Tabs of equal width and height, used everywhere the screen switches views. */
@Composable
fun Segmented(labels: List<String>, at: Int, track: Color = Mist, active: Color = Primary, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(track, CircleShape).padding(4.dp), Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f).press { onSelect(i) }.clip(CircleShape)
                    .background(animateColorAsState(if (i == at) active else Color.Transparent, label = "tab").value)
                    .semantics { selected = i == at }.height(Touch).padding(horizontal = 4.dp),
                Alignment.Center,
            ) { Text(label, color = if (i == at) Color.White else Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
        }
    }
}

enum class Icon { BACK, PREVIOUS, NEXT, PLAY, PAUSE, MALE, FEMALE, BODY, WARNING, HEART, HEART_FULL, CLOSE, PLUS,
    DUMBBELL, CALENDAR, GEAR, DOWN, UP, RIGHT, CHECK, CLOCK, MORE, MINUS, FILTER, HOME }

@Composable
fun IconButton(icon: Icon, label: String, fill: Color = Mist, tint: Color = Ink, size: Int = 48, onClick: () -> Unit) {
    Box(
        Modifier.press(onClick).size(size.dp).clip(CircleShape).background(animateColorAsState(fill, label = "button").value)
            .border(1.dp, Card.copy(alpha = 0.8f), CircleShape).semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Glyph(icon, tint)
    }
}

/** The one way back: a round arrow at the top left. */
@Composable
fun BackButton(onClick: () -> Unit) = IconButton(Icon.BACK, tr("Back", "Kembali"), Card, onClick = onClick)

@Composable
fun Glyph(icon: Icon, tint: Color, size: Int = 20) {
        Canvas(Modifier.size(size.dp)) {
            val u = this.size.width / 20
            fun shape(vararg p: Float) {
                val path = Path()
                path.moveTo(p[0] * u, p[1] * u)
                for (i in 2 until p.size step 2) path.lineTo(p[i] * u, p[i + 1] * u)
                path.close()
                drawPath(path, tint)
            }
            fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(tint, Offset(x * u, y * u), Offset(x2 * u, y2 * u), 2.2f * u, StrokeCap.Round)
            fun ring(x: Float, y: Float, r: Float) = drawCircle(tint, r * u, Offset(x * u, y * u), style = Stroke(2.2f * u))
            when (icon) {
                Icon.HEART, Icon.HEART_FULL -> {
                    val heart = Path()
                    heart.moveTo(10 * u, 17 * u)
                    heart.cubicTo(u, 11 * u, u, 3 * u, 6 * u, 3 * u)
                    heart.cubicTo(8 * u, 3 * u, 9.5f * u, 4 * u, 10 * u, 6 * u)
                    heart.cubicTo(10.5f * u, 4 * u, 12 * u, 3 * u, 14 * u, 3 * u)
                    heart.cubicTo(19 * u, 3 * u, 19 * u, 11 * u, 10 * u, 17 * u)
                    heart.close()
                    if (icon == Icon.HEART_FULL) drawPath(heart, tint) else drawPath(heart, tint, style = Stroke(2.2f * u))
                }
                Icon.DUMBBELL -> { line(6f, 10f, 14f, 10f); line(5.5f, 4.5f, 5.5f, 15.5f); line(14.5f, 4.5f, 14.5f, 15.5f); line(2f, 7f, 2f, 13f); line(18f, 7f, 18f, 13f) }
                Icon.CALENDAR -> {
                    drawRoundRect(tint, Offset(3 * u, 4 * u), Size(14 * u, 13.5f * u), CornerRadius(3 * u), style = Stroke(2f * u))
                    line(3f, 8.5f, 17f, 8.5f); line(7f, 2f, 7f, 5f); line(13f, 2f, 13f, 5f)
                    line(7f, 13f, 7f, 13f); line(10f, 13f, 10f, 13f); line(13f, 13f, 13f, 13f)
                }
                Icon.GEAR -> {
                    ring(10f, 10f, 5.5f); ring(10f, 10f, 1.5f)
                    for (i in 0 until 8) {
                        val a = i * Math.PI / 4
                        line(10 + 6 * cos(a).toFloat(), 10 + 6 * sin(a).toFloat(), 10 + 8.5f * cos(a).toFloat(), 10 + 8.5f * sin(a).toFloat())
                    }
                }
                Icon.DOWN -> { line(5f, 8f, 10f, 13f); line(10f, 13f, 15f, 8f) }
                Icon.UP -> { line(5f, 12f, 10f, 7f); line(10f, 7f, 15f, 12f) }
                Icon.RIGHT -> { line(8f, 5f, 13f, 10f); line(13f, 10f, 8f, 15f) }
                Icon.CHECK -> { line(4f, 10.5f, 8f, 14.5f); line(8f, 14.5f, 16f, 6f) }
                Icon.CLOCK -> { ring(10f, 10f, 7.5f); line(10f, 10f, 10f, 6f); line(10f, 10f, 13f, 12f) }
                Icon.MORE -> { line(10f, 4f, 10f, 4f); line(10f, 10f, 10f, 10f); line(10f, 16f, 10f, 16f) }
                Icon.MINUS -> line(4f, 10f, 16f, 10f)
                Icon.HOME -> { line(3f, 9.5f, 10f, 3f); line(10f, 3f, 17f, 9.5f); line(5f, 8.5f, 5f, 17f); line(15f, 8.5f, 15f, 17f); line(5f, 17f, 15f, 17f) }
                Icon.FILTER -> { line(3f, 5f, 17f, 5f); line(5.5f, 10f, 14.5f, 10f); line(8f, 15f, 12f, 15f) }
                Icon.PLUS -> { line(10f, 4f, 10f, 16f); line(4f, 10f, 16f, 10f) }
                Icon.CLOSE -> { line(5f, 5f, 15f, 15f); line(15f, 5f, 5f, 15f) }
                Icon.MALE -> { ring(8f, 12f, 5f); line(12f, 8f, 17f, 3f); line(12f, 3f, 17f, 3f); line(17f, 3f, 17f, 8f) }
                Icon.FEMALE -> { ring(10f, 7f, 5f); line(10f, 12f, 10f, 19f); line(7f, 16f, 13f, 16f) }
                Icon.BODY -> { ring(10f, 3.5f, 2f); line(3f, 8f, 17f, 8f); line(10f, 8f, 10f, 13f); line(10f, 13f, 6f, 19f); line(10f, 13f, 14f, 19f) }
                Icon.WARNING -> { line(10f, 2f, 1f, 18f); line(1f, 18f, 19f, 18f); line(19f, 18f, 10f, 2f); line(10f, 8f, 10f, 12f); line(10f, 15f, 10f, 15f) }
                Icon.BACK -> shape(12f, 2f, 4f, 10f, 12f, 18f, 14.5f, 15.5f, 9f, 10f, 14.5f, 4.5f)
                Icon.PREVIOUS -> { shape(16f, 3f, 6f, 10f, 16f, 17f); shape(3f, 3f, 6f, 3f, 6f, 17f, 3f, 17f) }
                Icon.NEXT -> { shape(4f, 3f, 14f, 10f, 4f, 17f); shape(14f, 3f, 17f, 3f, 17f, 17f, 14f, 17f) }
                Icon.PLAY -> shape(5f, 2f, 18f, 10f, 5f, 18f)
                Icon.PAUSE -> { shape(4f, 3f, 8f, 3f, 8f, 17f, 4f, 17f); shape(12f, 3f, 16f, 3f, 16f, 17f, 12f, 17f) }
            }
        }
}
