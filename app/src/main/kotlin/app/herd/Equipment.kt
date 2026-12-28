package app.herd

import app.herd.player.Exercise

val Equipment = listOf("Barbell", "Dumbbell", "Kettlebell", "Cable", "Machine", "Band", "Bodyweight", "Other")

// The catalog does not say what an exercise needs. These names do not say it either.
private val Named = mapOf(
    "Barbell" to setOf(
        "Front Squat", "Pause Squat", "Zercher Squat", "Good Mornings",
        "Behind-the-Neck Press", "Overhead Hold with Load", "Yates Row", "Pendlay Row",
        "Meadows Row", "Seal Row", "Power Clean - no overhead press", "Hang Power Clean",
        "Hang Clean", "Push Jerk", "Split Jerk", "Hang Snatch",
        "Snatch Pull", "Snatch-Grip High Pull", "Snatch-Grip Deadlift", "Sumo Deadlift",
        "Deficit Deadlift", "Hip Hinge Speed Romanian Deadlift", "Bradford Press", "Cuban Press",
        "JM Press", "Front Raise and Pullover", "Z Press", "B-Stance Hip Thrust",
        "Anti Gravity Press", "Spider Curl", "Press Sit-Up",
    ),
    "Dumbbell" to setOf(
        "Arnold Press", "Lateral Raise to Front Raise", "Alternating Hammer Curl", "Cross-Body Hammer Curl",
        "Zottman Curl", "Devil Press", "Man Maker", "Front-Foot-Elevated Split Squat",
        "Floor Press", "Tate Press", "Loaded Wrist Flexor Eccentric", "Loaded Wrist Extensor Eccentric",
        "Seated Calf Raise", "Lying Single Arm Lateral Raise", "Single Arm Incline Lateral Raise", "Single-Arm Tricep Extension",
        "Controlled Forearm Pronation Supination", "Dead Bug Weighted", "Side Plank Lateral Raise",
    ),
    "Kettlebell" to setOf(
        "Goblet Squat Prying Hold", "Prying Goblet Squat",
    ),
    "Cable" to setOf(
        "Bayesian Curl",
    ),
    "Band" to setOf(
        "Pallof Press", "Eccentric Nordic Assisted",
    ),
    "Machine" to setOf(
        "Single-Leg Press", "Calf Press", "Pendulum Squat / V-Squat", "Reverse Hack Squat",
        "Belt Squat", "Seated Leg Curl", "Lying Leg Curl", "Hamstring Curl",
        "Reverse Pec Deck", "Chest-Supported T-Bar Row", "Reverse Hyperextension", "Treadmill Run",
        "Incline Treadmill Walk", "Elliptical", "Arc Trainer", "Rowing Intervals",
        "Rowing Sprint", "Assault Bike", "Stair Climber", "VersaClimber",
        "Ski Erg", "Indoor Cycling (Spin Bike)", "Steady State Ride", "Cycling Warmup",
        "Cycling Cooldown", "Cycling Intervals", "Cycling Sprint",
    ),
    "Other" to setOf(
        "Walking Lunge with Twist", "Wrist Roller",
    ),
)

// For all other names, the first pattern found wins.
private val Words = listOf(
    "Kettlebell" to Regex("""kettlebell""", RegexOption.IGNORE_CASE),
    "Dumbbell" to Regex("""dumbbell""", RegexOption.IGNORE_CASE),
    "Band" to Regex("""\bband(ed)?\b""", RegexOption.IGNORE_CASE),
    "Machine" to Regex("""machine|smith|lever|selectorized|hammer strength""", RegexOption.IGNORE_CASE),
    "Cable" to Regex("""cable|pulldown|pushdown""", RegexOption.IGNORE_CASE),
    "Barbell" to Regex("""barbell|ez bar|trap bar|landmine""", RegexOption.IGNORE_CASE),
    "Other" to Regex("""suspension|plate|medicine ball|stability ball|backpack|towel|slider|rope|sled|broomstick|wall ball""", RegexOption.IGNORE_CASE),
)

val Exercise.equipment: String
    get() = Named.entries.firstOrNull { name in it.value }?.key
        ?: Words.firstOrNull { it.second.containsMatchIn(name) }?.first
        ?: "Bodyweight"
