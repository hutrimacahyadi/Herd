package app.herd

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise

/** Favorites as a short list, sorted into muscle groups. */
@Composable
fun FavoritesScreen(
    favorites: List<Exercise>, modifier: Modifier, padding: PaddingValues,
    onOpen: (Exercise) -> Unit, onRemove: (Exercise) -> Unit, onAdd: (Exercise) -> Unit, onBrowse: () -> Unit,
) {
    var chosen by remember { mutableStateOf<String?>(null) }
    val sections = remember(favorites) {
        favorites.groupBy { e -> Groups.keys.firstOrNull { e.isInGroup(it) } ?: "Other" }
    }
    val group = chosen?.takeIf { it in sections }
    LazyColumn(modifier, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (favorites.isEmpty()) item {
            Column(Modifier.padding(top = 48.dp, start = 12.dp, end = 12.dp), Arrangement.spacedBy(12.dp)) {
                Text("No favorites yet", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Tap the heart on any exercise to keep it here.", color = Quiet)
                Action("Browse exercises", Modifier.fillMaxWidth(), Style.PRIMARY, onClick = onBrowse)
            }
        } else if (sections.size > 1) item {
            GroupRow(group, Groups.keys.filter { it in sections }) { chosen = it }
        }
        for (name in Groups.keys + "Other") {
            val list = sections[name] ?: continue
            if (group != null && group != name) continue
            item(key = "title-$name") {
                Text("$name (${list.size})", Modifier.padding(start = 4.dp, top = 8.dp), color = Quiet, fontSize = 13.sp)
            }
            items(list, key = { it.id }) { e ->
                Box(Modifier.animateItem()) {
                    ExerciseRow(e, { onOpen(e) }) {
                        IconButton(Icon.PLUS, "Add to program", size = 40) { onAdd(e) }
                        IconButton(Icon.HEART_FULL, "Remove from favorites", tint = Coral, size = 40) { onRemove(e) }
                    }
                }
            }
        }
    }
}
