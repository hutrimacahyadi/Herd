package app.herd

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** Saved as "yyyy-MM-dd=kg;...", one entry per day, oldest first. */
private fun parse(text: String) = text.split(';').filter { '=' in it }
    .associate { it.substringBefore('=') to it.substringAfter('=').toFloat() }.toSortedMap()

@Composable
fun WeightPanel(saved: SharedPreferences) {
    var all by remember { mutableStateOf(parse(saved.getString("weights", "") ?: "")) }
    var input by remember { mutableStateOf("") }
    Panel {
        Text(tr("Body weight", "Berat badan"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (all.isEmpty()) Text(tr("No entries yet.", "Belum ada catatan."), color = Quiet, fontSize = 13.sp)
        else {
            val last = all.getValue(all.lastKey())
            val change = last - all.getValue(all.firstKey())
            Text("$last kg", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black)
            Text(tr("Change since ${all.firstKey()}: ${"%+.1f".format(change)} kg", "Perubahan sejak ${all.firstKey()}: ${"%+.1f".format(change)} kg"), color = Quiet, fontSize = 13.sp)
            val shown = all.values.toList().takeLast(14)
            val low = shown.min()
            val range = maxOf(shown.max() - low, 1f)
            Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
                for (v in shown) Box(
                    Modifier.weight(1f).fillMaxHeight(0.2f + 0.8f * (v - low) / range)
                        .background(Cobalt, RoundedCornerShape(3.dp))
                )
            }
        }
        BasicTextField(
            input, { input = it.take(5) },
            Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(12.dp)).padding(14.dp),
            textStyle = TextStyle(color = Ink, fontSize = 16.sp), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            decorationBox = { field -> Box { if (input.isEmpty()) Text(tr("Today's weight (kg)", "Berat hari ini (kg)"), color = Quiet); field() } },
        )
        Action(tr("Save", "Simpan"), Modifier.fillMaxWidth(), Style.PRIMARY) {
            val kg = input.replace(',', '.').toFloatOrNull()
            if (kg != null && kg in 20f..400f) {
                all = java.util.TreeMap(all).apply { put(LocalDate.now().toString(), kg) }
                saved.edit().putString("weights", all.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
                input = ""
            }
        }
    }
}
