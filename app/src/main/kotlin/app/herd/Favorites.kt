package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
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

/** Favorites as cards under muscle group headings, on one 8/12/16 spacing scale. */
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
    LazyColumn(modifier, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (favorites.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 48.dp), Arrangement.spacedBy(16.dp)) {
                Text(tr("No favorites yet", "Belum ada favorit"), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(tr("Tap the heart on any exercise to keep it here.", "Ketuk ikon hati pada latihan untuk menyimpannya di sini."), color = Quiet, fontSize = 15.sp)
                Action(tr("Browse exercises", "Jelajahi latihan"), Modifier.fillMaxWidth(), Style.PRIMARY, onClick = onBrowse)
            }
        } else if (sections.size > 1) item {
            GroupRow(group, Groups.keys.filter { it in sections }) { chosen = it }
        }
        for (name in Groups.keys + "Other") {
            val list = sections[name] ?: continue
            if (group != null && group != name) continue
            item(key = "title-$name") {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp)) {
                    Text(name, Modifier.weight(1f), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("${list.size}", color = Quiet, fontSize = 13.sp)
                }
            }
            items(list, key = { it.id }) { e ->
                Column(
                    Modifier.animateItem().fillMaxWidth().background(Card, RoundedCornerShape(20.dp)).padding(16.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth().press { onOpen(e) }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        Picture(e.id, Modifier.size(80.dp).clip(RoundedCornerShape(16.dp)).background(Mist).padding(4.dp))
                        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                            Text(e.title, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${e.muscles.maxByOrNull { it.share }?.name ?: ""} · ${e.equipment}", color = Quiet, fontSize = 13.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Action(tr("Add to program", "Tambah ke program"), Modifier.weight(1f)) { onAdd(e) }
                        IconButton(Icon.HEART_FULL, tr("Remove from favorites", "Hapus dari favorit"), tint = Coral, size = 48) { onRemove(e) }
                    }
                }
            }
        }
    }
}
