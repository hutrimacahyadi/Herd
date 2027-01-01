package app.herd

/**
 * Changing a weight also changes the rows below it. Rows above, ticked rows and
 * drop sets (unless the changed row is one) keep their own weight.
 */
fun fillDown(sets: List<SetRow>, at: Int, new: SetRow): List<SetRow> {
    val changed = new.kg != sets[at].kg
    return sets.mapIndexed { i, s ->
        when {
            i == at -> new
            changed && i > at && !s.done && (s.type != "D" || new.type == "D") -> s.copy(kg = new.kg)
            else -> s
        }
    }
}
