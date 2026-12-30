package app.herd

import android.content.Context
import app.herd.player.Exercise
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject

/** Sends the programs to the watch. The data stays there when the phone is away. */
fun sendToWatch(context: Context, programs: List<Program>, exercises: List<Exercise>) {
    if (exercises.isEmpty()) return
    val byId = exercises.associateBy { it.id }
    val all = JSONArray(programs.map { p ->
        val muscles = p.steps.flatMap { byId[it.id]?.muscles.orEmpty() }.filter { it.share >= 0.5f }.map { it.name }.distinct()
        JSONObject().put("name", p.name).put("count", p.steps.size).put("min", p.minutes()).put("muscles", JSONArray(muscles))
    })
    val request = PutDataMapRequest.create("/herd/programs")
    request.dataMap.putString("json", all.toString())
    Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent())
}
