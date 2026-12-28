package app.herd

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/** A see-through white for things that float. */
val Glass = Color.White.copy(alpha = 0.66f)

/** Records what is drawn, so that glass in front can blur it. */
fun Modifier.glassSource(layer: GraphicsLayer, back: Color) = drawWithContent {
    layer.record {
        drawRect(back)
        this@drawWithContent.drawContent()
    }
    drawLayer(layer)
}

/** Frosted glass over [behind], which has to start at the top left of the same parent. */
@Composable
fun Modifier.glass(behind: GraphicsLayer, shape: Shape): Modifier {
    val blur = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return onPlaced { at = it.positionInParent() }.clip(shape).drawWithContent {
        blur.renderEffect = BlurEffect(24.dp.toPx(), 24.dp.toPx(), TileMode.Clamp)
        blur.record { translate(-at.x, -at.y) { drawLayer(behind) } }
        drawLayer(blur)
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.72f), Color.White.copy(alpha = 0.52f))))
        drawContent()
    }.border(1.dp, Color.White.copy(alpha = 0.85f), shape)
}

/** Shrinks a little under the finger, springs back and gives a tick. */
@Composable
fun Modifier.press(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) 0.92f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "press")
    val haptic = LocalHapticFeedback.current
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clickable(source, null) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}
