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

private val Exercise.target get() = muscles.maxByOrNull { it.share }?.name

/** Parts the data does not record, read from the name. An estimate from body position. */
private val Exercise.area: String
    get() {
        val n = name.lowercase()
        fun has(vararg words: String) = words.any { it in n }
        return when (target) {
            "Chest" -> when {
                has("low-to-high") -> "upper"
                has("high-to-low", "decline", "dip") -> "lower"
                has("incline") -> "upper"
                else -> "middle"
            }
            "Triceps" -> when {
                has("overhead", "french") -> "overhead"
                has("pushdown", "push-down", "push down", "pressdown", "kickback") -> "arm by side"
                has("skull", "lying") -> "lying"
                has("extension") -> "extension"
                else -> "press"
            }
            "Biceps" -> when {
                has("hammer", "reverse", "neutral") -> "neutral grip"
                has("incline", "bayesian", "drag") -> "arm behind"
                has("preacher", "concentration", "spider") -> "arm in front"
                else -> "standard"
            }
            "Core" -> when {
                has("twist", "rotation", "woodchop", "wood chop", "russian") -> "rotation"
                has("leg raise", "knee raise", "reverse crunch", "toes", "tuck") -> "legs up"
                has("crunch", "sit-up", "situp", "sit up") -> "crunch"
                has("plank", "hold", "rollout", "roll-out", "dead bug", "pallof") -> "brace"
                else -> "other"
            }
            else -> ""
        }
    }

private val Exercise.isFly: Boolean get() = name.lowercase().let { "fly" in it || "pec deck" in it }

/** Same target muscle, same part of it, same kind of movement. */
private fun doubles(a: Exercise, b: Exercise) =
    a.target == b.target && a.area == b.area && a.isFly == b.isFly && similarity(a, b) >= 0.85f

/** Shown under step [at] when an earlier one already does the same job. */
@Composable
fun OverlapHint(at: Int, steps: List<Step>, byId: Map<String, Exercise>, onSwap: (String) -> Unit) {
    val mine = byId[steps[at].id] ?: return
    val twin = steps.take(at).mapNotNull { byId[it.id] }.firstOrNull { doubles(mine, it) } ?: return

    // Never leaves the target muscle: offers another part of it, or another kind of movement.
    val others = steps.filterIndexed { i, _ -> i != at }.mapNotNull { byId[it.id] }
    val kit = others.map { it.equipment }.toSet() + mine.equipment
    val common = Moves.values.flatten().toSet()
    val options = byId.values
        .filter { c -> c.target == mine.target && c.equipment in kit && c.id != mine.id }
        .filter { c -> others.none { it.id == c.id || doubles(c, it) } }
        .filter { c -> c.area != mine.area || c.isFly != mine.isFly }
        .sortedWith(compareBy({ it.name !in common }, { it.equipment != mine.equipment }, { it.name.length }, { it.name }))
        .distinctBy { it.area to it.isFly }
        .take(3)

    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(tr("Does the same job as ${twin.title}", "Fungsinya sama dengan ${twin.title}"), color = Coral, fontSize = 13.sp)
        for (option in options) Action(tr("Swap to ${option.title}", "Ganti ke ${option.title}"), Modifier.fillMaxWidth()) { onSwap(option.id) }
    }
}
