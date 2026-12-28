package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise

@Composable
fun SearchField(value: String, modifier: Modifier = Modifier, fill: Color = Glass, onChange: (String) -> Unit) {
    BasicTextField(
        value, onChange, modifier,
        textStyle = TextStyle(Ink, 16.sp), singleLine = true, cursorBrush = SolidColor(Cobalt),
        decorationBox = { field ->
            Box(Modifier.background(fill, CircleShape).heightIn(min = 52.dp).padding(horizontal = 22.dp), Alignment.CenterStart) {
                if (value.isEmpty()) Text("Search exercises", color = Quiet, fontSize = 16.sp)
                Box(Modifier.fillMaxWidth().padding(end = 36.dp)) { field() }
                if (value.isNotEmpty()) Box(Modifier.align(Alignment.CenterEnd).offset(x = 14.dp)) {
                    IconButton(Icon.CLOSE, "Clear search", size = 40) { onChange("") }
                }
            }
        },
    )
}

/** One slim row of muscle groups. Tapping the chosen one again shows everything. */
@Composable
fun GroupRow(chosen: String?, groups: Collection<String> = Groups.keys, onChoose: (String?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        for (name in groups) {
            val active = chosen == name
            Row(
                Modifier.press { onChoose(if (active) null else name) }.clip(CircleShape)
                    .background(if (active) Cobalt else Card).semantics { selected = active }
                    .height(44.dp).padding(start = 6.dp, end = 14.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Picture("group-$name", Modifier.size(34.dp))
                Text(name, color = if (active) Color.White else Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** Shows the current choice and opens a list of the others. */
@Composable
fun DropChip(text: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.press(onClick).clip(CircleShape).background(Card)
            .border(1.5.dp, if (active) Cobalt else Card, CircleShape).height(40.dp).padding(start = 14.dp, end = 10.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        Text(text, color = if (active) Cobalt else Ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Glyph(Icon.DOWN, if (active) Cobalt else Quiet, 16)
    }
}

/** A sheet over the bottom of the screen, closed by tapping outside it. */
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
        Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.7f).wrapContentHeight(Alignment.Bottom)
                .background(Card, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                // Taps on the sheet itself must not close it.
                .clickable(remember { MutableInteractionSource() }, null) {}
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(16.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp), content = content)
        }
    }
}

@Composable
fun Choice(text: String, chosen: Boolean, detail: String = "", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().press(onClick).clip(RoundedCornerShape(16.dp)).background(if (chosen) Mist else Card)
            .semantics { selected = chosen }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), color = Ink, fontSize = 15.sp)
        Text(detail, color = Quiet, fontSize = 13.sp)
        Box(Modifier.size(18.dp)) { if (chosen) Glyph(Icon.CHECK, Cobalt, 18) }
    }
}

/** A row of one exercise: picture, name, muscle and equipment, then whatever the caller adds. */
@Composable
fun ExerciseRow(exercise: Exercise, onClick: () -> Unit, end: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().press(onClick).clip(RoundedCornerShape(20.dp)).background(Card).padding(8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Picture(exercise.id, Modifier.size(64.dp))
        Column(Modifier.weight(1f)) {
            Text(exercise.name, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val muscle = exercise.muscles.maxByOrNull { it.share }?.name
            Text(listOfNotNull(muscle, exercise.equipment).joinToString(" · "), color = Quiet, fontSize = 12.sp, maxLines = 1)
        }
        end()
    }
}
