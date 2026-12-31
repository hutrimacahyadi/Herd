package app.herd

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject

/** Adds one workout that was done on the watch alone. A workout already known is skipped. */
private fun SharedPreferences.take(context: Context, o: JSONObject) {
    val record = Record(o.getString("name"), o.getLong("start"), o.getLong("end"), o.getJSONArray("items").toSteps(),
        o.optInt("bpm"), o.optInt("maxBpm"), o.optInt("kcal"))
    val known = history()
    if (known.any { it.start == record.start }) return
    val editor = edit()
    for (item in record.items) editor.putString("last:${item.id}", item.sets.joinToString(";") { "${it.kg}|${it.reps}" })
    editor.putString("history", JSONArray((known + record).sortedBy { it.start }.map { it.json() }).toString()).apply()
    Health.write(context, record)
    LogWidget.refresh(context)
}

/** The watch keeps a finished workout until the phone has taken it, also while out of reach. */
@Composable
fun WatchImport(saved: SharedPreferences) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val client = Wearable.getDataClient(context)
        fun load() {
            client.dataItems.addOnSuccessListener { items ->
                for (item in items.filter { it.uri.path?.startsWith("/herd/done/") == true }) {
                    val json = DataMapItem.fromDataItem(item).dataMap.getString("json") ?: continue
                    // Only removed once it is safely in the history.
                    runCatching { saved.take(context, JSONObject(json)) }.onSuccess { client.deleteDataItems(item.uri) }
                }
                items.release()
            }
        }
        val listener = DataClient.OnDataChangedListener { load() }
        client.addListener(listener)
        load()
        onDispose { client.removeListener(listener) }
    }
}
