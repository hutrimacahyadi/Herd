package app.herd

import androidx.compose.runtime.*

/**
 * Typing a weight also fills the empty rows below it. A row that already had a weight is left alone.
 * The rows that follow are remembered, so "2" and then "20" both arrive in them.
 */
class FillDown {
    private var row = -1
    private var followers = emptySet<Int>()

    fun apply(sets: List<SetRow>, at: Int, new: SetRow): List<SetRow> {
        if (new.kg == sets[at].kg) return sets.mapIndexed { i, s -> if (i == at) new else s }
        if (at != row) {
            row = at
            followers = sets.indices.filter { it > at && sets[it].kg.isEmpty() && !sets[it].done }.toSet()
        }
        return sets.mapIndexed { i, s ->
            if (i == at) new else if (i in followers && !s.done) s.copy(kg = new.kg) else s
        }
    }
}

@Composable
fun rememberFillDown(key: Any?) = remember(key) { FillDown() }
