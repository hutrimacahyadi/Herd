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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
    var group by remember { mutableStateOf<String?>(null) }
    var part by remember { mutableStateOf<String?>(null) }
    var sex by remember { mutableStateOf(ExerciseSex.MALE) }
    var speed by remember { mutableFloatStateOf(1f) }
    val list = rememberLazyGridState()
    val shown = remember(exercises, search, group, part) {
        exercises.filter { e ->
            e.matches(search) && (part?.let { e.isIn(it) } ?: group?.let { e.isInGroup(it) } ?: true)
        }
    }
    LaunchedEffect(search, group, part) { list.scrollToItem(0) }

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
        } else {
            val behind = rememberGraphicsLayer()
            val density = LocalDensity.current
            var top by remember { mutableIntStateOf(0) }
            var bottom by remember { mutableIntStateOf(0) }
            // The grid fills the screen and scrolls under the two glass bars.
            LazyVerticalGrid(
                GridCells.Adaptive(156.dp), Modifier.fillMaxSize().glassSource(behind, Mist), state = list,
                contentPadding = with(density) { PaddingValues(12.dp, top.toDp() + 10.dp, 12.dp, bottom.toDp() + 10.dp) },
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                gridItems(shown, key = { it.id }) { item ->
                    Column(Modifier.animateItem().press { open = item }.clip(RoundedCornerShape(22.dp)).background(Color.White).padding(10.dp)) {
                        Picture(item.id, Modifier.fillMaxWidth().aspectRatio(1f))
                        Text(item.name, color = Ink, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (shown.isEmpty()) Text(
                if (exercises.isEmpty()) "Loading exercises" else "No match. Try another name or muscle.",
                Modifier.align(Alignment.Center).padding(24.dp), color = Quiet,
            )
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { top = it.height }
                    .glass(behind, RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(16.dp, 12.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp).background(Brush.linearGradient(listOf(Color(0xff6f8cff), Cobalt)), RoundedCornerShape(16.dp)), Alignment.Center) {
                    Text("H", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                }
                Column(Modifier.weight(1f)) {
                    Text("Herd", color = Ink, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black)
                    Text("${shown.size} ${(part ?: group)?.lowercase() ?: ""} exercises".replace("  ", " "), color = Quiet, fontSize = 13.sp)
                }
                UpdateBar()
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bottom = it.height }
                    .glass(behind, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(12.dp),
                Arrangement.spacedBy(10.dp),
            ) {
                group?.let { chosen ->
                    val parts = remember(exercises, chosen) { partsOf(chosen).filter { p -> exercises.any { it.isIn(p) } } }
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                        PartChip("All", part == null) { part = null }
                        for (name in parts) PartChip(name, part == name) { part = name }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (name in Groups.keys) {
                        MuscleTile(name, group == name, Modifier.weight(1f), "group-$name") {
                            group = if (group == name) null else name
                            part = null
                        }
                    }
                }
                BasicTextField(
                    search, { search = it }, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(Ink, 16.sp), singleLine = true, cursorBrush = SolidColor(Cobalt),
                    decorationBox = { field ->
                        Box(Modifier.background(Glass, CircleShape).heightIn(min = 52.dp).padding(horizontal = 22.dp), Alignment.CenterStart) {
                            if (search.isEmpty()) Text("Search exercises", color = Quiet, fontSize = 16.sp)
                            field()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PartChip(name: String, chosen: Boolean, onClick: () -> Unit) {
    Text(
        name,
        Modifier.press(onClick = onClick).clip(CircleShape).background(if (chosen) Cobalt else Color.White).padding(16.dp, 10.dp),
        color = if (chosen) Color.White else Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
    )
}
