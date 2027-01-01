package app.herd

import app.herd.player.Exercise

// The same groups are in motions/thumbs.py, which draws their pictures.
val Groups = linkedMapOf(
    "Chest" to setOf("Chest"),
    "Back" to setOf("Lats", "Upper Back", "Lower Back", "Traps", "Neck"),
    "Shoulders" to setOf("Front Delts", "Side Delts", "Rear Delts"),
    "Arms" to setOf("Biceps", "Triceps", "Forearms"),
    "Core" to setOf("Core", "Obliques"),
    "Legs" to setOf("Quads", "Hamstrings", "Glutes", "Calves", "Tibialis", "Adductors", "Abductors", "Hip Flexors"),
)

private val ChestParts = listOf("Upper Chest", "Middle Chest", "Lower Chest")

/** The subcategories of a group. The catalog has one chest muscle, so its parts come from the name. */
fun partsOf(group: String): List<String> = if (group == "Chest") ChestParts else Groups.getValue(group).toList()

// A list shows the exercises that work a muscle hard, not every one that only touches it.
private fun Exercise.works(muscle: String) = muscles.any { it.name == muscle && it.share >= 0.75f }

private fun Exercise.chestPart(): String {
    fun has(word: String) = name.contains(word, ignoreCase = true)
    // On a bench, incline is for the upper chest. In a push-up it raises the hands, which is for the lower chest.
    val pushUp = has("Push Up") || has("Push-Up")
    val upper = if (pushUp) has("Decline") || has("Feet Elevated")
        else has("Incline") || has("Low-to-High") || has("Reverse-Grip Barbell Bench")
    val lower = if (pushUp) has("Incline") || has("Elevated")
        else has("Decline") || has("High-to-Low") || has("Dips")
    return when {
        upper -> "Upper Chest"
        lower -> "Lower Chest"
        else -> "Middle Chest"
    }
}

fun Exercise.isIn(part: String) =
    if (part in ChestParts) works("Chest") && chestPart() == part else works(part)

fun Exercise.isInGroup(group: String) = Groups.getValue(group).any { works(it) }

// Names used by other apps, such as Hevy, and what Herd calls the same thing.
private val Aliases = listOf(
    "shoulder press" to "overhead press", "military press" to "overhead press",
    "pec deck" to "pec fly", "butterfly" to "pec fly",
    "push down" to "pushdown", "pull down" to "pulldown", "skull crusher" to "skullcrusher",
    "pullup" to "pull up", "pushup" to "push up", "chinup" to "chin up",
    "triceps" to "tricep", "flye" to "fly", "rdl" to "romanian deadlift",
    "db" to "dumbbell", "bb" to "barbell",
)

/** Lower case without brackets or hyphens, so "Bench Press (Barbell)" is just four words. */
private fun plain(text: String) = text.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

private fun renamed(text: String) = Aliases.fold(text) { out, (from, to) -> out.replace(Regex("\\b$from\\b"), to) }

/** Every word is in the name, or the words that are not name a muscle, group or subcategory. */
fun Exercise.matches(search: String): Boolean {
    val words = renamed(plain(search)).split(" ").filter { it.isNotEmpty() }
    val known = plain("$name $equipment").let { "$it ${renamed(it)}" }
    val (inName, others) = words.partition { it in known }
    if (others.isEmpty()) return true
    val labels = Groups.keys.filter { isInGroup(it) } +
        Groups.values.flatten().filter { works(it) } +
        ChestParts.filter { isIn(it) }
    val rest = others.joinToString(" ")
    return labels.any {
        val label = it.lowercase()
        // Half a word is enough only when it is the whole search, as while typing "bic".
        label == rest || label == rest + "s" || (inName.isEmpty() && rest.length >= 3 && label.startsWith(rest))
    }
}
