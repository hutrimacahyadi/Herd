package app.herd.wear

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable

fun toPhone(context: Context, command: String) {
    Wearable.getNodeClient(context).connectedNodes.addOnSuccessListener { nodes ->
        for (node in nodes) Wearable.getMessageClient(context).sendMessage(node.id, "/herd/cmd", command.toByteArray())
    }
}

/** The running workout on the phone, or null before the first news of it. */
@Composable
fun phoneState(): DataMap? {
    val context = LocalContext.current
    var state by remember { mutableStateOf<DataMap?>(null) }
    DisposableEffect(Unit) {
        val client = Wearable.getDataClient(context)
        fun load() {
            client.dataItems.addOnSuccessListener { items ->
                items.firstOrNull { it.uri.path == "/herd/state" }?.let { state = DataMapItem.fromDataItem(it).dataMap }
                items.release()
            }
        }
        val listener = DataClient.OnDataChangedListener { load() }
        client.addListener(listener)
        load()
        onDispose { client.removeListener(listener) }
    }
    return state
}

/** Page one is the set to do, page two the heart. Swipe between them. */
@Composable
fun Session(state: DataMap?, onHome: () -> Unit, onStop: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onHome)
    val blue = ButtonDefaults.buttonColors(containerColor = Color(0xff0e3c6d), contentColor = Color.White)
    val pager = rememberPagerState { 2 }
    var looking by remember { mutableStateOf(false) }
    HorizontalPager(pager, Modifier.fillMaxSize().background(Color.Black)) { page ->
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            if (page == 0) {
                val name = state?.getString("name")
                if (state == null || state.getLong("start") == 0L || name == null) {
                    Text(
                        if (state != null && state.getLong("start") != 0L) t("All sets done", "Semua set selesai") else t("Open Herd on phone", "Buka Herd di HP"),
                        color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center,
                    )
                } else {
                    Text(name, Modifier.padding(horizontal = 14.dp), color = Color.White, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Set ${state.getInt("set") + 1}/${state.getInt("sets")}", color = Color.LightGray, fontSize = 13.sp)
                    Text(state.getString("target").orEmpty(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    val id = state.getString("id")
                    if (id != null) Text(t("Show movement", "Lihat gerakan"), Modifier.clickable { looking = true }.padding(6.dp), color = Color(0xff4da8ff), fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Button({ toPhone(context, "done:${state.getInt("item")}:${state.getInt("set")}") }, Modifier.height(44.dp), colors = blue) {
                        Text(t("Set done", "Set selesai"))
                    }
                }
            } else {
                Text("♥ ${if (Live.bpm > 0) Live.bpm else "–"}", color = Color.White, fontSize = 40.sp)
                Text("${Live.kcal} kcal", color = Color.LightGray, fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                Button(onStop, Modifier.height(48.dp), colors = blue) { Text("Stop") }
                Spacer(Modifier.height(6.dp))
                Button(onHome, Modifier.height(40.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xff1c222b), contentColor = Color.White)) {
                    Text(t("Home", "Beranda"))
                }
            }
        }
    }
    if (pager.currentPage == 0) Box(Modifier.fillMaxSize(), Alignment.TopCenter) { HomeChip(Modifier, onHome) }
    if (looking) state?.getString("id")?.let { Looking(it) { looking = false } }
    val restEnd = state?.getLong("restEnd") ?: 0L
    // A skipped rest must not buzz when its time runs out.
    Rest(restEnd) { context.startService(Intent(context, WorkoutService::class.java).putExtra("skip", restEnd)) }
}
