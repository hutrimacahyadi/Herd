package app.herd

import android.content.Context
import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import app.herd.player.ExerciseLibrary
import app.herd.player.ExerciseSex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val bars = SystemBarStyle.auto(TRANSPARENT, TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val library = ExerciseLibrary(assets)
        Updater.check()
        val saved = getSharedPreferences("herd", Context.MODE_PRIVATE)
        Lang = saved.getString("lang", "id") ?: "id"
        Theme = saved.getString("theme", "system") ?: "system"
        Reminder.schedule(this)
        setContent {
            Dark = when (Theme) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            // The status bar icons follow the theme of the app, not only that of the phone.
            LaunchedEffect(Dark) {
                val style = SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { Dark }
                enableEdgeToEdge(style, style)
            }
            Herd(library)
        }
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
    var gear by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(Tab.HOME) }
    var adding by remember { mutableStateOf<Exercise?>(null) }
    var logging by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }
    var extending by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf<Record?>(null) }
    var summary by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf<Int?>(null) }
    var sheet by remember { mutableStateOf(false) }
    var removed by remember { mutableStateOf<Exercise?>(null) }
    // Kept on the phone, so they are still there after the app is closed.
    val context = LocalContext.current
    val saved = remember { context.getSharedPreferences("herd", Context.MODE_PRIVATE) }
    val sex = ExerciseSex.MALE
    var speed by remember { mutableFloatStateOf(saved.getFloat("speed", 1f)) }
    var favorites by remember { mutableStateOf(saved.getStringSet("favorites", null).orEmpty().toSet()) }
    var programs by remember { mutableStateOf(saved.programs()) }
    fun keep(new: List<Program>) {
        programs = new
        saved.save(new)
    }
    var workout by remember { mutableStateOf(saved.workout()) }
    val logList = rememberLazyListState()
    LaunchedEffect(Unit) { LiveUpdate.show(context, workout) }
    fun train(new: Workout?) {
        workout = new
        saved.save(new)
        RestTimer.schedule(context, new?.restEnd ?: 0)
        LiveUpdate.show(context, new)
    }
    fun start(index: Int) {
        // A workout that is already running is shown, not replaced.
        // An index of -1 starts without a program.
        if (workout == null) {
            if (index < 0) train(Workout(-1, "Quick workout", System.currentTimeMillis(), emptyList()))
            else programs.getOrNull(index)?.let { train(it.begin(index)) }
        }
        logging = true
    }
    WatchImport(saved)
    WatchBridge(workout, exercises, saved, onStart = ::start, onChange = ::train)
    LaunchedEffect(programs, exercises, workout == null, Lang) {
        val trained = saved.history().filter { it.items.isNotEmpty() }
        sendToWatch(context, programs, exercises, today(programs, trained, java.time.LocalDate.now()).index ?: -1)
    }
    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        saved.edit().putStringSet("favorites", favorites).apply()
    }
    fun newStep(id: String) = Step(
        id, List(saved.getInt("sets", 3)) { SetRow(reps = saved.getInt("reps", 10).toString()) }, saved.getInt("rest", 60),
    )
    LaunchedEffect(removed) {
        if (removed != null) {
            delay(4000)
            removed = null
        }
    }
    val list = rememberLazyGridState()
    var liked by remember { mutableStateOf(false) }
    val shown = remember(exercises, search, group, part, gear, liked, favorites) {
        exercises.filter { e ->
            (!liked || e.id in favorites) && e.matches(search) && (gear == null || e.equipment == gear) &&
                (part?.let { e.isIn(it) } ?: group?.let { e.isInGroup(it) } ?: true)
        }
    }
    // Only scroll up when a filter really changes, not when coming back to this tab.
    var filtered by remember { mutableStateOf(listOf<String?>("", null, null, null)) }
    LaunchedEffect(search, group, part, gear) {
        val now = listOf(search, group, part, gear)
        if (now != filtered) {
            filtered = now
            list.scrollToItem(0)
        }
    }

    Box(Modifier.fillMaxSize().background(Mist)) {
        val exercise = open
        if (exercise != null) {
            BackHandler { open = null }
            fun step(by: Int) {
                val from = if (exercise in shown) shown else exercises
                open = from[(from.indexOf(exercise) + by).mod(from.size)]
            }
            ExerciseScreen(
                exercise, library, sex, speed,
                onSpeed = {
                    speed = it
                    saved.edit().putFloat("speed", it).apply()
                },
                favorite = exercise.id in favorites, onFavorite = { toggleFavorite(exercise.id) },
                similar = remember(exercise, exercises) {
                    val main = exercise.muscles.filter { it.share >= 0.75f }.map { it.name }.toSet()
                    exercises.filter { e -> e.id != exercise.id && main.any { m -> e.muscles.any { it.name == m && it.share >= 0.75f } } }
                        .sortedByDescending { e -> e.muscles.sumOf { a -> exercise.muscles.filter { it.name == a.name }.sumOf { (it.share * a.share).toDouble() } } }
                        .take(8)
                },
                onOpen = { open = it }, onAdd = { adding = exercise },
                onBack = { open = null }, onStep = ::step,
            )
        } else {
            val behind = rememberGraphicsLayer()
            val density = LocalDensity.current
            var top by remember { mutableIntStateOf(0) }
            var bottom by remember { mutableIntStateOf(0) }
            val padding = with(density) { PaddingValues(12.dp, top.toDp() + 10.dp, 12.dp, bottom.toDp() + 10.dp) }
            val content = Modifier.fillMaxSize().glassSource(behind, Mist)
            BackHandler(tab != Tab.HOME) { tab = Tab.HOME }
            when (tab) {
                Tab.HOME -> {
                    // Read again when a workout ends, which is when the history grows.
                    val history = remember(workout == null) { saved.history() }
                    HomeScreen(saved, history, programs, exercises, ::start, { tab = Tab.PROGRAMS }, { tab = Tab.HISTORY }, content, padding)
                }
                Tab.EXERCISES -> LazyVerticalGrid(
                    GridCells.Adaptive(156.dp), content, state = list, contentPadding = padding,
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // The filters scroll away with the list, which leaves room for the cards.
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GroupRow(group) {
                                group = it
                                part = null
                            }
                            Chip(if (liked) tr("Showing favorites. Tap for all", "Menampilkan favorit. Ketuk untuk semua") else tr("Show favorites", "Tampilkan favorit"), liked, Modifier.fillMaxWidth(), Primary, Card) { liked = !liked }
                            // A line about the filters only when some are on.
                            val on = listOfNotNull(part, gear)
                            if (on.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${on.joinToString(", ")} · ${shown.size} results", Modifier.weight(1f), color = Quiet, fontSize = 13.sp)
                                Action(tr("Reset", "Reset"), style = Style.NEUTRAL) {
                                    part = null
                                    gear = null
                                }
                            }
                            if (shown.isEmpty()) {
                                Text(if (exercises.isEmpty()) tr("Loading exercises", "Memuat latihan") else tr("No match. Try another search or filter.", "Tidak ditemukan. Coba kata atau filter lain."), color = Quiet)
                                if (exercises.isNotEmpty()) Action(tr("Clear filters", "Hapus filter")) {
                                    search = ""
                                    group = null
                                    part = null
                                    gear = null
                                    liked = false
                                }
                            }
                        }
                    }
                    gridItems(shown, key = { it.id }) { item ->
                        Column(Modifier.animateItem().press { open = item }.clip(RoundedCornerShape(20.dp)).background(Card).padding(12.dp)) {
                            Box {
                                Picture(item.id, Modifier.fillMaxWidth().aspectRatio(1f))
                                val liked = item.id in favorites
                                Box(Modifier.align(Alignment.TopEnd)) {
                                    IconButton(
                                        if (liked) Icon.HEART_FULL else Icon.HEART,
                                        if (liked) tr("Remove from favorites", "Hapus dari favorit") else tr("Add to favorites", "Tambah ke favorit"),
                                        tint = if (liked) Coral else Quiet, size = 48,
                                    ) { toggleFavorite(item.id) }
                                }
                            }
                            Text(item.title, color = Ink, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(item.muscles.maxByOrNull { it.share }?.name ?: "", color = Quiet, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
                Tab.PROGRAMS -> ProgramsScreen(
                    programs, exercises, opened, { opened = it }, ::keep, ::start,
                    onPick = { picking = it }, onForm = { open = it }, onPlan = { planning = true }, content, padding,
                )
                Tab.HISTORY -> HistoryScreen(saved, exercises, content, padding)
                Tab.SETTINGS -> SettingsScreen(saved, content, padding)
            }
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { top = it.height }
                    .glass(behind, RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tab == Tab.EXERCISES) {
                    SearchField(search, Modifier.weight(1f)) { search = it }
                    Spacer(Modifier.width(8.dp))
                    Box {
                        val active = part != null || gear != null
                        IconButton(Icon.FILTER, tr("Filters", "Filter"), if (active) Primary else Card, if (active) Color.White else Ink) { sheet = true }
                    }
                } else Column(Modifier.heightIn(min = Touch), Arrangement.Center) {
                    Text(tab.label, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    if (tab == Tab.HISTORY) WeekSummary(saved)
                }
            }
            // The floating navigation pill, with the messages that sit above it.
            Column(
                Modifier.align(Alignment.BottomCenter).onSizeChanged { bottom = it.height }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(start = 20.dp, end = 20.dp, bottom = 10.dp).widthIn(max = 420.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                removed?.let { gone ->
                    Chip(tr("Removed. Tap to undo", "Dihapus. Ketuk untuk batalkan"), false, Modifier.fillMaxWidth(), idle = Card) {
                        if (gone.id !in favorites) toggleFavorite(gone.id)
                        removed = null
                    }
                }
                if (workout != null) Action(tr("Workout running. Tap to resume", "Latihan berjalan. Ketuk untuk lanjut"), Modifier.fillMaxWidth(), Style.PRIMARY) {
                    logging = true
                }
                Box(Modifier.fillMaxWidth().glass(behind, CircleShape)) {
                    NavItems(tab, Updater.available) { tab = it }
                }
            }
            if (sheet) {
                BackHandler { sheet = false }
                // Stays open, so both filters can be set in one visit.
                Sheet(tr("Filters", "Filter"), { sheet = false }) {
                    group?.let { chosen ->
                        Text(tr("Muscle", "Otot"), color = Quiet, fontSize = 13.sp)
                        Choice("All ${chosen.lowercase()}", part == null) { part = null }
                        for (name in partsOf(chosen)) {
                            val count = exercises.count { it.isIn(name) && (gear == null || it.equipment == gear) }
                            if (count > 0) Choice(name, part == name, "$count") { part = name }
                        }
                    }
                    Text(tr("Equipment", "Alat"), Modifier.padding(top = 8.dp), color = Quiet, fontSize = 13.sp)
                    Choice(tr("Any equipment", "Semua alat"), gear == null) { gear = null }
                    for (name in Equipment) {
                        val count = exercises.count { e ->
                            e.equipment == name && (part?.let { e.isIn(it) } ?: group?.let { e.isInGroup(it) } ?: true)
                        }
                        if (count > 0) Choice(name, gear == name, "$count") { gear = name }
                    }
                    Action(tr("Show ${shown.size} exercises", "Tampilkan ${shown.size} latihan"), Modifier.fillMaxWidth().padding(top = 8.dp), Style.PRIMARY) { sheet = false }
                }
            }
        }
        val running = workout
        if (running != null && logging && open == null) WorkoutScreen(
            running, exercises, saved, logList,
            onChange = ::train, onForm = { open = it }, onAddExercise = { extending = true },
            onMinimize = { logging = false },
            onDiscard = { train(null); logging = false },
            onFinish = {
                val records = saved.records(running.record())
                keep(saved.finish(running, programs))
                summary = running.report() + if (records.isEmpty()) "" else "\nNew record: " +
                    records.joinToString { id -> exercises.find { it.id == id }?.name ?: id }
                finished = running.record()
                Health.write(context, running.record())
                LogWidget.refresh(context)
                train(null)
                logging = false
            },
        )
        if (extending && open == null) ExercisePicker(exercises, "workout", { extending = false }) { ids ->
            workout?.let { now -> train(now.copy(items = now.items + ids.map(::newStep))) }
            extending = false
        }
        if (planning) PlannerScreen(exercises, { planning = false }) { plan ->
            keep(programs + plan)
            planning = false
        }
        summary?.let { text -> finished?.let { DoneScreen(it, text.lines().drop(1), exercises, saved) { summary = null } } }
        adding?.let { exercise ->
            BackHandler { adding = null }
            Column(
                Modifier.fillMaxSize().background(Mist).pointerInput(Unit) {}.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton { adding = null }
                    Text("Add ${exercise.title} to", Modifier.weight(1f), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                programs.forEachIndexed { i, program ->
                    Chip(program.name, false, Modifier.fillMaxWidth(), idle = Card) {
                        keep(programs.mapIndexed { j, p -> if (i == j) p.copy(steps = p.steps + newStep(exercise.id)) else p })
                        Toast.makeText(context, tr("Added to ${program.name}", "Ditambahkan ke ${program.name}"), Toast.LENGTH_SHORT).show()
                        adding = null
                    }
                }
                NewProgram {
                    keep(programs + Program(it, listOf(newStep(exercise.id))))
                    Toast.makeText(context, tr("Added to $it", "Ditambahkan ke $it"), Toast.LENGTH_SHORT).show()
                    adding = null
                }
            }
        }
        picking?.let { index ->
            programs.getOrNull(index)?.let { program ->
                ExercisePicker(exercises, program.name, { picking = null }) { ids ->
                    keep(programs.mapIndexed { i, p -> if (i == index) p.copy(steps = p.steps + ids.map(::newStep)) else p })
                    picking = null
                }
            }
        }
    }
}
