package app.herd

import android.app.Activity
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Every saved value with its type, so it comes back exactly as it was. */
private fun SharedPreferences.export(): String {
    val data = JSONObject()
    for ((key, value) in all) {
        val (type, stored) = when (value) {
            is Boolean -> "b" to value
            is Int -> "i" to value
            is Long -> "l" to value
            is Float -> "f" to value.toDouble()
            is Set<*> -> "set" to JSONArray(value.toList())
            else -> "s" to value.toString()
        }
        data.put(key, JSONObject().put("t", type).put("v", stored))
    }
    return JSONObject().put("app", "herd").put("data", data).toString()
}

/** Replaces everything. A file that cannot be read in full changes nothing. */
private fun SharedPreferences.restore(text: String) {
    val root = JSONObject(text)
    require(root.getString("app") == "herd")
    val data = root.getJSONObject("data")
    val editor = edit().clear()
    for (key in data.keys()) {
        val item = data.getJSONObject(key)
        when (item.getString("t")) {
            "b" -> editor.putBoolean(key, item.getBoolean("v"))
            "i" -> editor.putInt(key, item.getInt("v"))
            "l" -> editor.putLong(key, item.getLong("v"))
            "f" -> editor.putFloat(key, item.getDouble("v").toFloat())
            "set" -> item.getJSONArray("v").let { list ->
                editor.putStringSet(key, (0 until list.length()).map { list.getString(it) }.toSet())
            }
            else -> editor.putString(key, item.getString("v"))
        }
    }
    check(editor.commit())
}

@Composable
fun BackupPanel(saved: SharedPreferences) {
    val context = LocalContext.current
    var message by remember { mutableStateOf("") }
    var sure by remember { mutableStateOf(false) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) message = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(saved.export().toByteArray()) }
            tr("Backup saved.", "Cadangan tersimpan.")
        }.getOrElse { tr("Could not save the file.", "Gagal menyimpan file.") }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            saved.restore(text)
            Reminder.schedule(context)
            (context as? Activity)?.recreate()
        }.onFailure { message = tr("This is not a Herd backup.", "Ini bukan cadangan Herd.") }
    }

    Panel {
        Action(tr("Export data", "Ekspor data"), Modifier.fillMaxWidth(), Style.PRIMARY) {
            save.launch("herd-backup-${LocalDate.now()}.json")
        }
        Action(if (sure) tr("Tap again: current data is replaced", "Ketuk lagi: data sekarang diganti") else tr("Restore data", "Pulihkan data"), Modifier.fillMaxWidth()) {
            if (sure) load.launch(arrayOf("*/*"))
            sure = !sure
        }
        if (message.isNotEmpty()) Text(message, color = Quiet, fontSize = 13.sp)
    }
}
