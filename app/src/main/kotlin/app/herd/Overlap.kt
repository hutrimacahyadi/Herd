package app.herd

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.Exercise
import kotlin.math.max
import kotlin.math.min

/** 1 means both work the same muscles in the same shares. */
private fun similarity(a: Exercise, b: Exercise): Float {
    val x = a.muscles.associate { it.name to it.share }
    val y = b.muscles.associate { it.name to it.share }
    var shared = 0f
    var total = 0f
    for (name in x.keys + y.keys) {
        shared += min(x[name] ?: 0f, y[name] ?: 0f)
        total += max(x[name] ?: 0f, y[name] ?: 0f)
    }
    return if (total == 0f) 0f else shared / total
}

/** Shown under step [at] when an earlier one already works almost the same muscles. */
@Composable
fun OverlapHint(at: Int, steps: List<Step>, byId: Map<String, Exercise>, onSwap: (String) -> Unit) {
    val mine = byId[steps[at].id] ?: return
    val twin = steps.take(at).mapNotNull { byId[it.id] }.maxByOrNull { similarity(mine, it) } ?: return
    val score = similarity(mine, twin)
    if (score < 0.85f) return

    // Only common movements, with equipment this program already uses, that share a main muscle.
    val others = steps.filterIndexed { i, _ -> i != at }.mapNotNull { byId[it.id] }
    val kit = others.map { it.equipment }.toSet() + mine.equipment
    val common = Moves.values.flatten().toSet()
    val main = mine.muscles.filter { it.share >= 0.5f }.map { it.name }.toSet()
    val best = byId.values
        .filter { c -> c.name in common && c.equipment in kit && c.id != mine.id }
        .filter { c -> c.muscles.any { it.share >= 0.5f && it.name in main } }
        .map { c -> c to others.maxOf { similarity(c, it) } }
        .filter { it.second < 0.75f }
        .minWithOrNull(compareBy({ it.second }, { it.first.name }))?.first

    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(
            if (score >= 0.95f) tr("Same muscles as ${twin.name}", "Ototnya sama dengan ${twin.name}")
            else tr("Close to ${twin.name}. Fine if on purpose.", "Mirip ${twin.name}. Wajar kalau sengaja."),
            color = Coral, fontSize = 13.sp,
        )
        if (best != null) Action(tr("Swap to ${best.name}", "Ganti ke ${best.name}"), Modifier.fillMaxWidth()) { onSwap(best.id) }
    }
}
