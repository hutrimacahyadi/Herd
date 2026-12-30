package app.herd

import androidx.compose.animation.animateContentSize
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
    Column(Modifier.animateContentSize(), Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = if (open) tr("Close", "Tutup") else tr("Open", "Buka")) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (summary.isNotEmpty()) Text(summary, color = Quiet, fontSize = 13.sp)
            }
            Glyph(if (open) Icon.UP else Icon.DOWN, Quiet)
        }
        if (open) content()
    }
}

@Composable
fun Fold(title: String, summary: String, content: @Composable ColumnScope.() -> Unit) =
    Panel { FoldRow(title, summary, content) }
