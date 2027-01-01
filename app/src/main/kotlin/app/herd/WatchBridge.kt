package app.herd

import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import app.herd.player.Exercise
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable

/** Heart rate and calories of the running workout, as the watch reports them. */
object Heart {
    var start = 0L
    var sum = 0L
    var count = 0
    var max = 0
    var kcal = 0
}

/** Keeps the watch and the running workout in step while the app is alive. */
@Composable
fun WatchBridge(
    workout: Workout?, exercises: List<Exercise>, saved: SharedPreferences,
    onStart: (Int) -> Unit, onChange: (Workout) -> Unit,
) {
    val context = LocalContext.current
    val current by rememberUpdatedState(workout)
    val start by rememberUpdatedState(onStart)
    val change by rememberUpdatedState(onChange)

    // Read back after a restart of the app, so the average does not begin again.
    remember {
        Heart.start = saved.getLong("heartStart", 0)
        Heart.sum = saved.getLong("heartSum", 0)
        Heart.count = saved.getInt("heartCount", 0)
        Heart.max = saved.getInt("heartMax", 0)
        Heart.kcal = saved.getInt("heartKcal", 0)
        true
    }

    DisposableEffect(Unit) {
        val client = Wearable.getMessageClient(context)
        val listener = MessageClient.OnMessageReceivedListener { message ->
            val parts = String(message.data).split(",", ":")
            val running = current
            if (message.path == "/herd/live" && running != null && parts.size == 2) {
                if (Heart.start != running.start) {
                    Heart.start = running.start
                    Heart.sum = 0
                    Heart.count = 0
                    Heart.max = 0
                    Heart.kcal = 0
                }
                val bpm = parts[0].toIntOrNull() ?: 0
                if (bpm > 0) {
                    Heart.sum += bpm
                    Heart.count++
                    Heart.max = maxOf(Heart.max, bpm)
                }
                Heart.kcal = maxOf(Heart.kcal, parts[1].toIntOrNull() ?: 0)
                saved.edit().putLong("heartStart", Heart.start).putLong("heartSum", Heart.sum).putInt("heartCount", Heart.count)
                    .putInt("heartMax", Heart.max).putInt("heartKcal", Heart.kcal).apply()
            } else if (message.path == "/herd/cmd" && parts[0] == "start") {
                parts.getOrNull(1)?.toIntOrNull()?.let { start(it) }
            } else if (message.path == "/herd/cmd" && (parts[0] == "add" || parts[0] == "skip") && running != null) {
                val i = parts.getOrNull(1)?.toIntOrNull() ?: return@OnMessageReceivedListener
                val step = running.items.getOrNull(i) ?: return@OnMessageReceivedListener
                // The set count the watch saw: a message that arrives twice changes nothing.
                if (parts.last().toIntOrNull() != step.sets.size || step.sets.isEmpty()) return@OnMessageReceivedListener
                val sets = if (parts[0] == "add") step.sets + step.sets.last().copy(done = false) else {
                    val j = parts.getOrNull(2)?.toIntOrNull() ?: return@OnMessageReceivedListener
                    if (step.sets.size < 2 || step.sets.getOrNull(j)?.done != false) return@OnMessageReceivedListener
                    step.sets.filterIndexed { n, _ -> n != j }
                }
                change(running.copy(items = running.items.mapIndexed { n, s -> if (n == i) step.copy(sets = sets) else s }))
            } else if (message.path == "/herd/cmd" && parts[0] == "done" && running != null) {
                val i = parts.getOrNull(1)?.toIntOrNull() ?: return@OnMessageReceivedListener
                val j = parts.getOrNull(2)?.toIntOrNull() ?: return@OnMessageReceivedListener
                val step = running.items.getOrNull(i) ?: return@OnMessageReceivedListener
                // A message that arrives twice must not tick a second set.
                if (step.sets.getOrNull(j)?.done != false) return@OnMessageReceivedListener
                val new = step.copy(sets = step.sets.mapIndexed { n, s -> if (n == j) s.copy(done = true) else s })
                change(running.copy(
                    items = running.items.mapIndexed { n, s -> if (n == i) new else s },
                    restEnd = System.currentTimeMillis() + step.rest * 1000L,
                ))
            }
        }
        client.addListener(listener)
        onDispose { client.removeListener(listener) }
    }

    LaunchedEffect(workout, exercises) {
        val request = PutDataMapRequest.create("/herd/state")
        val map = request.dataMap
        map.putLong("start", workout?.start ?: 0)
        if (workout != null) {
            val i = workout.items.indexOfFirst { step -> step.sets.any { !it.done } }
            val step = workout.items.getOrNull(i)
            map.putInt("item", i)
            map.putLong("restEnd", workout.restEnd)
            if (step != null) {
                val j = step.sets.indexOfFirst { !it.done }
                val row = step.sets[j]
                map.putInt("set", j)
                map.putInt("sets", step.sets.size)
                map.putString("id", step.id)
                map.putString("name", exercises.find { it.id == step.id }?.name ?: step.id)
                map.putString("target", when (step.mode) {
                    "" -> "${row.kg.ifEmpty { "0" }} kg × ${row.reps}"
                    "time" -> "${row.reps} seconds"
                    else -> "${row.kg.ifEmpty { "0" }} km"
                })
            }
        }
        Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent())
    }
}
