package app.herd

import app.herd.player.Exercise

// Where Hevy calls the same movement by another name, not only another word order.
private val Renamed = mapOf(
    "Barbell Curl" to "Bicep Curl (Barbell)",
    "Dumbbell Curl" to "Bicep Curl (Dumbbell)",
    "Machine Pec Fly" to "Butterfly (Pec Deck)",
    "Reverse Pec Deck" to "Rear Delt Reverse Fly (Machine)",
    "Dumbbell Seated Overhead Press" to "Seated Shoulder Press (Dumbbell)",
    "Machine Cable V Bar Push Downs" to "V Bar Pushdown (Cable)",
    "Machine Seated Cable Row" to "Seated Cable Row (Machine)",
)

private val Tools = listOf("Smith Machine", "Barbell", "Dumbbell", "Kettlebell", "Cable", "Machine", "Band", "EZ Bar")

/** "Barbell Bench Press" shows as "Bench Press (Barbell)". Only the words move, never the movement. */
val Exercise.title: String
    get() {
        Renamed[name]?.let { return it }
        val tool = Tools.firstOrNull { Regex("\\b$it\\b").containsMatchIn(name) }
        if (tool == null) return if (equipment == "Cable") "$name (Cable)" else name
        val rest = name.replaceFirst(Regex("\\b$tool\\b"), "").replace(Regex("\\s+"), " ").trim()
        return if (rest.isEmpty()) name else "$rest ($tool)"
    }
