package app.herd

import android.content.Context
import app.herd.player.Exercise
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject

/** Sends the programs to the watch. The data stays there when the phone is away. */
fun sendToWatch(context: Context, programs: List<Program>, exercises: List<Exercise>, today: Int) {
    if (exercises.isEmpty()) return
    val byId = exercises.associateBy { it.id }
    val request = PutDataMapRequest.create("/herd/programs")
    for (id in programs.flatMap { p -> p.steps.map { it.id } }.distinct()) {
        runCatching { context.assets.open("anim/$id.webp").use { it.readBytes() } }
            .onSuccess { request.dataMap.putAsset("anim:$id", Asset.createFromBytes(it)) }
    }
    val all = JSONArray(programs.map { p ->
        val muscles = p.steps.flatMap { byId[it.id]?.muscles.orEmpty() }.filter { it.share >= 0.5f }.map { it.name }.distinct()
        JSONObject().put("name", p.name).put("count", p.steps.size).put("min", p.minutes()).put("muscles", JSONArray(muscles))
            .put("moves", JSONArray(p.steps.map { step ->
                JSONObject().put("id", step.id).put("name", byId[step.id]?.name ?: step.id).put("mode", step.mode).put("rest", step.rest)
                    .put("sets", JSONArray(step.sets.map { JSONArray(listOf(it.kg, it.reps)) }))
            }))
    })
    request.dataMap.putString("json", all.toString())
    request.dataMap.putInt("today", today)
    Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent())
}
