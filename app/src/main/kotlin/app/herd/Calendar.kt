package app.herd

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

internal fun Record.day(): LocalDate = Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).toLocalDate()
internal fun LocalDate.week(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Weeks in a row with at least one workout. A week that is still running does not break it. */
internal fun streak(days: Set<LocalDate>): Int {
    val weeks = days.map { it.week() }.toSet()
    var week = LocalDate.now().week()
    if (week !in weeks) week = week.minusWeeks(1)
    var count = 0
    while (week in weeks) {
        count++
        week = week.minusWeeks(1)
    }
    return count
}

@Composable
fun CalendarView(history: List<Record>) {
    val byDay = history.groupBy { it.day() }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var chosen by remember { mutableStateOf<LocalDate?>(null) }
    val today = LocalDate.now()
    Panel {
        Row(Modifier.fillMaxWidth()) {
            for ((label, value) in listOf(
                "Week streak" to streak(byDay.keys),
                tr("This week", "Minggu ini") to history.count { it.day().week() == today.week() },
                tr("This month", "Bulan ini") to history.count { YearMonth.from(it.day()) == YearMonth.from(today) },
            )) Column(Modifier.weight(1f)) {
                Text(label, color = Quiet, fontSize = 12.sp)
                Text("$value", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Action("‹", style = Style.NEUTRAL) { month = month.minusMonths(1); chosen = null }
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f),
                color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Action("›", style = Style.NEUTRAL) { month = month.plusMonths(1); chosen = null }
        }
        Row {
            for (name in listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"))
                Text(name, Modifier.weight(1f), color = Quiet, fontSize = 11.sp, textAlign = TextAlign.Center)
        }
        // Empty cells before the first day, so that weeks start on Monday.
        val lead = month.atDay(1).dayOfWeek.value - 1
        val cells = List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        for (week in cells.chunked(7)) Row {
            for (i in 0 until 7) {
                val date = week.getOrNull(i)
                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), Alignment.Center) {
                    if (date != null) {
                        val trained = date in byDay
                        Box(
                            Modifier.fillMaxSize()
                                .background(if (trained) Primary else if (date == today) Mist else Color.Transparent, CircleShape)
                                .then(if (trained) Modifier.press { chosen = date } else Modifier),
                            Alignment.Center,
                        ) {
                            Text("${date.dayOfMonth}", color = if (trained) Color.White else Ink, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
    for (r in chosen?.let { byDay[it] }.orEmpty()) Panel {
        Text(r.name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("${(r.end - r.start) / 60000} minutes, ${r.items.sumOf { it.sets.size }} sets", color = Quiet, fontSize = 13.sp)
    }
}
