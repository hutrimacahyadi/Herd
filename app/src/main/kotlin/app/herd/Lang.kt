package app.herd

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

var Lang by mutableStateOf("id")

fun tr(en: String, id: String) = if (Lang == "en") en else id

fun loadLang(context: Context) {
    Lang = context.getSharedPreferences("herd", Context.MODE_PRIVATE).getString("lang", "id") ?: "id"
}
