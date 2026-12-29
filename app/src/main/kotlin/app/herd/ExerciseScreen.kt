package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import app.herd.player.ExerciseLibrary
import app.herd.player.ExercisePlayer
import app.herd.player.ExerciseSex
import app.herd.player.ExerciseTheme

private val Speeds = listOf(0.25f, 0.5f, 1f, 2f)

@Composable
fun ExerciseScreen(
    exercise: Exercise, library: ExerciseLibrary, sex: ExerciseSex, speed: Float,
    onSpeed: (Float) -> Unit, onBack: () -> Unit, onStep: (Int) -> Unit,
    favorite: Boolean, onFavorite: () -> Unit,
    similar: List<Exercise>, onOpen: (Exercise) -> Unit, onAdd: () -> Unit,
) {
    var playing by remember { mutableStateOf(true) }
    var frame by remember(exercise) { mutableIntStateOf(0) }
    var goTo by remember(exercise) { mutableStateOf<Int?>(null) }
    var muscle by remember(exercise) { mutableIntStateOf(0) }
    var mistake by remember(exercise) { mutableStateOf<Exercise.Mistake?>(null) }
    var wrong by remember(exercise) { mutableStateOf(false) }
    var error by remember(exercise, sex) { mutableStateOf(false) }

    var log by remember(exercise) { mutableStateOf(false) }
    var panel by remember(exercise) { mutableStateOf<Icon?>(null) }

    val stage: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            ExercisePlayer(
                exercise, library, Modifier.fillMaxSize(),
                sex = sex, playing = playing, speed = speed, frame = goTo, mistake = mistake, wrong = wrong, muscle = muscle,
                theme = if (Dark) ExerciseTheme.DARK else ExerciseTheme.SOFT_BLUE,
                onMuscle = { muscle = it }, onFrame = { frame = it }, onError = { error = true },
            )
            Column(Modifier.align(Alignment.TopEnd).padding(12.dp), Arrangement.spacedBy(10.dp)) {
                IconButton(Icon.BODY, tr("Working muscles", "Otot yang bekerja"), if (panel == Icon.BODY) Cobalt else Glass, if (panel == Icon.BODY) Color.White else Ink) {
                    panel = if (panel == Icon.BODY) null else Icon.BODY
                    muscle = 0
                    mistake = null
                    wrong = false
                }
                IconButton(Icon.CLOCK, "History and note", Glass, Ink) { log = true }
                if (exercise.mistakes.isNotEmpty()) {
                    IconButton(Icon.WARNING, tr("Common mistakes", "Kesalahan umum"), if (panel == Icon.WARNING) Coral else Glass, if (panel == Icon.WARNING) Color.White else Coral) {
                        val open = panel != Icon.WARNING
                        panel = if (open) Icon.WARNING else null
                        mistake = if (open) exercise.mistakes.first() else null
                        wrong = open
                    }
                }
            }
            if (error) Text("This exercise could not be opened. Try the next one.", Modifier.align(Alignment.Center).padding(32.dp), Coral)
        }
    }

    val dock: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.background(Card, RoundedCornerShape(28.dp)).padding(vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
            if (panel == null && similar.isNotEmpty()) {
                Text(tr("Similar exercises", "Latihan serupa"), Modifier.padding(horizontal = 16.dp), color = Quiet, fontSize = 13.sp)
                Scroller { for (item in similar) Chip(item.name, false) { onOpen(item) } }
            }
            if (panel == Icon.BODY) Scroller {
                exercise.muscles.forEachIndexed { i, item ->
                    MuscleTile(item.name, muscle == i + 1) { muscle = if (muscle == i + 1) 0 else i + 1 }
                }
            }
            if (panel == Icon.WARNING) {
                Row(Modifier.padding(horizontal = 16.dp).background(Mist, CircleShape).padding(4.dp)) {
                    Chip(tr("Correct form", "Gerakan benar"), !wrong, Modifier.weight(1f), color = Mint) { wrong = false }
                    Chip(tr("Wrong form", "Gerakan salah"), wrong, Modifier.weight(1f), color = Coral) { wrong = true }
                }
                Scroller {
                    for (item in exercise.mistakes) {
                        Chip(item.label, item == mistake, color = if (wrong) Coral else Mint) {
                            mistake = item
                            wrong = true
                        }
                    }
                }
            }
            Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Slider(
                    frame.toFloat(), { playing = false; goTo = it.toInt() }, Modifier.weight(1f),
                    valueRange = 0f..(exercise.frames - 1).coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Cobalt, activeTrackColor = Cobalt, inactiveTrackColor = Mist),
                )
                Text("${frame + 1} / ${exercise.frames}", color = Quiet, fontSize = 13.sp)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Chip("${speed.toString().removeSuffix(".0")}×", false, Modifier.width(72.dp)) {
                    onSpeed(Speeds[(Speeds.indexOf(speed) + 1) % Speeds.size])
                }
                IconButton(Icon.PREVIOUS, "Previous exercise") { onStep(-1) }
                IconButton(if (playing) Icon.PAUSE else Icon.PLAY, if (playing) "Pause" else "Play", Cobalt, Color.White, 68) {
                    playing = !playing
                    goTo = null
                }
                IconButton(Icon.NEXT, "Next exercise") { onStep(1) }
                Spacer(Modifier.width(72.dp))
            }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.padding(12.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconButton(Icon.BACK, "Back to list", Card, onClick = onBack)
            Text(
                exercise.name, color = Ink, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            IconButton(
                if (favorite) Icon.HEART_FULL else Icon.HEART, if (favorite) tr("Remove from favorites", "Hapus dari favorit") else tr("Add to favorites", "Tambah ke favorit"),
                Card, if (favorite) Coral else Ink, onClick = onFavorite,
            )
            IconButton(Icon.PLUS, tr("Add to program", "Tambah ke program"), Card, onClick = onAdd)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Phones stack the stage above the controls. Landscape puts them side by side.
            if (maxWidth > maxHeight) Row {
                stage(Modifier.weight(1f).fillMaxHeight())
                dock(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
            } else Column {
                stage(Modifier.weight(1f).fillMaxWidth())
                dock(Modifier.fillMaxWidth())
            }
        }
    }
    if (log) Sheet(exercise.name, { log = false }) { ExerciseLog(exercise.id) }
}

@Composable
private fun Scroller(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { content() }
}
