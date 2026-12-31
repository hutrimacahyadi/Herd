package app.herd

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.*
import android.health.connect.datatypes.*
import android.os.Build
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.time.Instant
import java.util.Date

/** What a watch has to share through Health Connect. */
val WatchPermissions = arrayOf(
    "android.permission.health.READ_HEART_RATE",
    "android.permission.health.READ_ACTIVE_CALORIES_BURNED",
    "android.permission.health.READ_TOTAL_CALORIES_BURNED",
)

data class Vitals(val bpm: Long? = null, val kcal: Long? = null)

private fun granted(context: Context, permission: String) =
    context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

@RequiresApi(34)
private fun <T : Any> total(context: Context, record: Record, type: AggregationType<T>, onValue: (T) -> Unit) {
    val range = TimeInstantRangeFilter.Builder()
        .setStartTime(Instant.ofEpochMilli(record.start)).setEndTime(Instant.ofEpochMilli(record.end)).build()
    context.getSystemService(HealthConnectManager::class.java).aggregate(
        AggregateRecordsRequest.Builder<T>(range).addAggregationType(type).build(), context.mainExecutor,
        object : OutcomeReceiver<AggregateRecordsResponse<T>, HealthConnectException> {
            override fun onResult(result: AggregateRecordsResponse<T>) { result.get(type)?.let(onValue) }
            override fun onError(error: HealthConnectException) {}
        },
    )
}

/** Average heart rate and calories burned between the start and end of a workout. */
@Composable
private fun vitals(record: Record): Vitals {
    val context = LocalContext.current
    var found by remember(record.start, record.end) { mutableStateOf(Vitals()) }
    LaunchedEffect(record.start, record.end) {
        if (Build.VERSION.SDK_INT < 34 || record.end <= record.start) return@LaunchedEffect
        val (heart, active, all) = WatchPermissions
        if (granted(context, heart)) total(context, record, HeartRateRecord.BPM_AVG) { found = found.copy(bpm = it) }
        if (granted(context, active)) total(context, record, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL) {
            found = found.copy(kcal = (it.inCalories / 1000).toLong())
        } else if (granted(context, all)) total(context, record, TotalCaloriesBurnedRecord.ENERGY_TOTAL) {
            found = found.copy(kcal = (it.inCalories / 1000).toLong())
        }
    }
    return found
}

internal fun Record.volume() = items.filter { it.mode == "" }.sumOf { step ->
    step.sets.filter { it.type != "W" }.sumOf {
        (it.kg.replace(',', '.').toDoubleOrNull() ?: 0.0) * (it.reps.toDoubleOrNull() ?: 0.0)
    }
}

/** Exercises that beat every earlier session. A first session is not counted. */
private fun Record.records(history: List<Record>) = items.count { step ->
    val before = history.filter { it.start < start }.flatMap { it.items }.filter { it.id == step.id && it.mode == step.mode }
    before.isNotEmpty() && step.best() > before.maxOf { it.best() }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Text(label, color = Quiet, fontSize = 12.sp, maxLines = 1)
    Text(value, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

@Composable
fun WorkoutSummary(record: Record, history: List<Record>, names: Map<String, String>, expanded: Boolean, onToggle: () -> Unit) {
    val vitals = vitals(record)
    Column(Modifier.fillMaxWidth().press(onToggle), Arrangement.spacedBy(12.dp)) {
        Column {
            Text(record.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(DateFormat.getDateInstance(DateFormat.FULL).format(Date(record.start)), color = Quiet, fontSize = 13.sp)
        }
        val minutes = (record.end - record.start) / 60000
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Stat(tr("Time", "Waktu"), if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m", Modifier.weight(1f))
            Stat("Volume", "${record.volume().toLong()} kg", Modifier.weight(1.3f))
            Stat(tr("Records", "Rekor"), "🏆 ${record.records(history)}", Modifier.weight(0.9f))
            Stat(tr("Heart rate", "Bpm"), "♥ ${record.bpm.takeIf { it > 0 } ?: vitals.bpm ?: "–"}", Modifier.weight(1f))
            Stat(tr("Calories", "Kalori"), "${record.kcal.takeIf { it > 0 } ?: vitals.kcal ?: "–"}", Modifier.weight(0.9f))
        }
        if (!expanded) {
            for (step in record.items.take(3)) Row(verticalAlignment = Alignment.CenterVertically) {
                Picture(step.id, Modifier.size(48.dp).clip(CircleShape).background(Color.White))
                Text("${step.sets.size} set ${names[step.id] ?: step.id}", Modifier.weight(1f).padding(start = 12.dp), color = Ink, fontSize = 14.sp)
            }
            val more = record.items.size - 3
            if (more > 0) Box(Modifier.fillMaxWidth().height(Touch), Alignment.Center) {
                Text(tr("See $more more exercises", "Lihat $more latihan lainnya"), color = Quiet, fontSize = 14.sp)
            }
        }
    }
}

/** One finished exercise: its picture, its name, and each set as a chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoneExercise(step: Step, name: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    Picture(step.id, Modifier.size(56.dp).clip(CircleShape).background(Color.White))
    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
        Text(name, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (set in step.sets) {
                val value = when (step.mode) {
                    "time" -> (if (set.kg.isEmpty() || set.kg == "0") "" else "${set.kg} kg · ") + "${set.reps} ${tr("sec", "dtk")}"
                    "distance" -> "${set.kg} km · ${set.reps} ${tr("sec", "dtk")}"
                    else -> "${set.kg.ifEmpty { "0" }} kg × ${set.reps}"
                }
                Text(
                    if (set.type.isEmpty()) value else "${set.type}  $value",
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Ink.copy(alpha = 0.06f)).padding(horizontal = 10.dp, vertical = 5.dp),
                    color = Ink, fontSize = 13.sp,
                )
            }
        }
    }
}
