package app.herd

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

enum class Tab(val label: String, val icon: Icon) {
    EXERCISES("Exercises", Icon.DUMBBELL),
    FAVORITES("Favorites", Icon.HEART),
    PROGRAMS("Programs", Icon.CALENDAR),
    HISTORY("History", Icon.CLOCK),
    SETTINGS("Settings", Icon.GEAR),
}

/** The icons inside the floating pill. A dot on Settings means there is an update. */
@Composable
fun NavItems(current: Tab, update: Boolean, onSelect: (Tab) -> Unit) {
    Row(Modifier.padding(6.dp), Arrangement.spacedBy(4.dp)) {
        for (tab in Tab.entries) {
            val active = tab == current
            Box(
                Modifier.weight(1f).press { onSelect(tab) }.clip(CircleShape)
                    .background(animateColorAsState(if (active) Ink.copy(alpha = 0.13f) else Color.Transparent, label = "nav").value)
                    .semantics { contentDescription = tab.label; selected = active }.height(52.dp),
                Alignment.Center,
            ) {
                val icon = if (active && tab == Tab.FAVORITES) Icon.HEART_FULL else tab.icon
                Glyph(icon, if (active) Ink else Quiet, 24)
                if (tab == Tab.SETTINGS && update) Box(Modifier.offset(12.dp, (-11).dp).size(8.dp).background(Coral, CircleShape))
            }
        }
    }
}
