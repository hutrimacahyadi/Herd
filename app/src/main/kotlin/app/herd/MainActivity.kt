package app.herd

import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import app.herd.player.ExerciseLibrary
import app.herd.player.ExerciseSex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val bars = SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val library = ExerciseLibrary(assets)
        Updater.check()
        setContent { Herd(library) }
    }
}

@Composable
private fun Herd(library: ExerciseLibrary) {
    val exercises by produceState(emptyList<Exercise>()) {
        value = withContext(Dispatchers.IO) { library.exercises() }
    }
    var open by remember { mutableStateOf<Exercise?>(null) }
    var search by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf<String?>(null) }
    var sex by remember { mutableStateOf(ExerciseSex.MALE) }
    var speed by remember { mutableFloatStateOf(1f) }
    val list = rememberLazyGridState()
    val muscles = remember(exercises) { exercises.flatMap { e -> e.muscles.map { it.name } }.distinct().sorted() }
    val shown = remember(exercises, search, muscle) {
        val words = search.trim().split(" ")
        exercises.filter { e ->
            words.all { e.name.contains(it, ignoreCase = true) } && (muscle == null || e.muscles.any { it.name == muscle })
        }
    }
    LaunchedEffect(search, muscle) { list.scrollToItem(0) }

    Box(Modifier.fillMaxSize().background(Mist)) {
        val exercise = open
        if (exercise != null) {
            BackHandler { open = null }
            fun step(by: Int) {
                val from = shown.ifEmpty { exercises }
                open = from[(from.indexOf(exercise) + by).mod(from.size)]
            }
            ExerciseScreen(
                exercise, library, sex, speed, onSex = { sex = it }, onSpeed = { speed = it },
                onBack = { open = null }, onStep = ::step,
            )
        } else Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(24.dp, 12.dp, 16.dp, 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Herd", color = Ink, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
                UpdateBar()
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyVerticalGrid(
                    GridCells.Adaptive(156.dp), state = list, contentPadding = PaddingValues(12.dp, 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    gridItems(shown, key = { it.id }) { item ->
                        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).clickable { open = item }.padding(10.dp)) {
                            Picture(item.id, Modifier.fillMaxWidth().aspectRatio(1f))
                            Text(item.name, color = Ink, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (shown.isEmpty()) Text(
                    if (exercises.isEmpty()) "Loading exercises" else "No match. Try another name or muscle.",
                    Modifier.align(Alignment.Center).padding(24.dp), color = Quiet,
                )
            }
            // Tap a body to filter by that muscle, tap it again to show everything.
            LazyRow(contentPadding = PaddingValues(12.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(muscles) { name -> MuscleTile(name, muscle == name) { muscle = if (muscle == name) null else name } }
            }
            BasicTextField(
                search, { search = it },
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                textStyle = TextStyle(Ink, 16.sp), singleLine = true, cursorBrush = SolidColor(Cobalt),
                decorationBox = { field ->
                    Box(Modifier.background(Color.White, CircleShape).heightIn(min = 56.dp).padding(horizontal = 24.dp), Alignment.CenterStart) {
                        if (search.isEmpty()) Text("Search exercises", color = Quiet, fontSize = 16.sp)
                        field()
                    }
                },
            )
        }
    }
}
