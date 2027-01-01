package app.herd.wear

import android.content.Context
import androidx.compose.runtime.*
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject

/** A workout held on the watch. Saved after each change, so it survives the app being closed. */
object Solo {
    var text by mutableStateOf<String?>(null)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("solo", Context.MODE_PRIVATE)

    fun load(context: Context) {
        text = prefs(context).getString("workout", null)
    }

    private fun save(context: Context, workout: JSONObject?) {
        text = workout?.toString()
        prefs(context).edit().putString("workout", text).apply()
    }

    fun begin(context: Context, day: Day) {
        val items = JSONArray(day.moves.map { m ->
            JSONObject().put("id", m.id).put("name", m.name).put("mode", m.mode).put("rest", m.rest)
                .put("sets", JSONArray(m.sets.map { (kg, reps) -> JSONObject().put("kg", kg).put("reps", reps).put("done", false) }))
        })
        Live.clear()
        save(context, JSONObject().put("name", day.name).put("start", System.currentTimeMillis()).put("restEnd", 0L).put("items", items))
    }

    fun change(context: Context, edit: (JSONObject) -> Unit) {
        val workout = JSONObject(text ?: return)
        edit(workout)
        save(context, workout)
    }

    fun pause(context: Context) = change(context) { w ->
        val since = w.optLong("pausedAt")
        if (since == 0L) w.put("pausedAt", System.currentTimeMillis()).put("restEnd", 0L)
        else w.put("paused", w.optLong("paused") + System.currentTimeMillis() - since).put("pausedAt", 0L)
    }

    /** The time trained, pauses left out. */
    fun elapsed(workout: JSONObject): Long {
        val now = workout.optLong("pausedAt").takeIf { it > 0 } ?: System.currentTimeMillis()
        return now - workout.getLong("start") - workout.optLong("paused")
    }

    /** Sends the ticked sets to the phone. The data layer delivers it when the phone is back. */
    fun finish(context: Context) {
        val workout = JSONObject(text ?: return)
        val items = workout.getJSONArray("items")
        val done = JSONArray()
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            val all = item.getJSONArray("sets")
            val sets = (0 until all.length()).map { all.getJSONObject(it) }.filter { it.getBoolean("done") }
            if (sets.isNotEmpty()) done.put(item.put("sets", JSONArray(sets)))
        }
        if (done.length() > 0) {
            workout.put("items", done).put("end", workout.getLong("start") + elapsed(workout))
                .put("bpm", Live.average).put("maxBpm", Live.max).put("kcal", Live.kcal)
            val request = PutDataMapRequest.create("/herd/done/${workout.getLong("start")}")
            request.dataMap.putString("json", workout.toString())
            Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent())
        }
        save(context, null)
    }
}
