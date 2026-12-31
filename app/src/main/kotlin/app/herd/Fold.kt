package app.herd

import androidx.compose.foundation.border
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A title with a one-line summary; the details open on tap. */
@Composable
fun FoldRow(title: String, summary: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val turn by animateFloatAsState(if (open) 180f else 0f, tween(300), label = "arrow")
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = if (open) tr("Close", "Tutup") else tr("Open", "Buka")) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Black)
                if (summary.isNotEmpty()) Text(summary, color = Quiet, fontSize = 13.sp)
            }
            Box(Modifier.rotate(turn)) { Glyph(Icon.DOWN, Quiet) }
        }
        Reveal(open) { Column(verticalArrangement = Arrangement.spacedBy(16.dp), content = content) }
    }
}

@Composable
fun Fold(title: String, summary: String, content: @Composable ColumnScope.() -> Unit) =
    Block { FoldRow(title, summary, content) }

/** A dashboard card: roomier than [Panel], so nothing sits against a text box. */
@Composable
fun Block(fill: Color = Card, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(fill, RoundedCornerShape(24.dp)).border(1.dp, Ink.copy(alpha = 0.08f), RoundedCornerShape(24.dp)).padding(20.dp),
    Arrangement.spacedBy(14.dp), content = content,
)

/** Details that unfold when they open and fold back when they close. */
@Composable
fun Reveal(open: Boolean, content: @Composable () -> Unit) {
    val move = CubicBezierEasing(0.22f, 0.8f, 0.2f, 1f)
    AnimatedVisibility(
        open,
        enter = expandVertically(tween(350, easing = move)) + fadeIn(tween(250, 80)),
        exit = shrinkVertically(tween(300, easing = move)) + fadeOut(tween(150)),
    ) { content() }
}
