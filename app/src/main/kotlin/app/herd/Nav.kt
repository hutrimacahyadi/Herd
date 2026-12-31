package app.herd

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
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

enum class Tab(val icon: Icon) {
    HOME(Icon.HOME),
    EXERCISES(Icon.DUMBBELL),
    PROGRAMS(Icon.CALENDAR),
    HISTORY(Icon.CLOCK),
    SETTINGS(Icon.GEAR);

    val label get() = when (this) {
        HOME -> tr("Home", "Beranda")
        EXERCISES -> tr("Exercises", "Latihan")
        PROGRAMS -> tr("Programs", "Program")
        HISTORY -> tr("History", "Riwayat")
        SETTINGS -> tr("Settings", "Pengaturan")
    }
}

/** The icons inside the floating pill. A dot on Settings means there is an update. */
@Composable
fun NavItems(current: Tab, update: Boolean, onSelect: (Tab) -> Unit) {
    Row(Modifier.padding(6.dp), Arrangement.spacedBy(4.dp)) {
        for (tab in Tab.entries) {
            val active = tab == current
            Box(
                Modifier.weight(1f).press { onSelect(tab) }.clip(CircleShape)
                    .background(animateColorAsState(if (active) Primary.copy(alpha = if (Dark) 0.35f else 0.14f) else Color.Transparent, label = "nav").value)
                    .semantics { contentDescription = tab.label; selected = active }.height(Touch),
                Alignment.Center,
            ) {
                // The chosen icon springs up a little.
                val grow by animateFloatAsState(if (active) 1.18f else 1f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "size")
                Box(Modifier.graphicsLayer { scaleX = grow; scaleY = grow }) { Glyph(tab.icon, if (active) Accent else Quiet, 24) }
                if (tab == Tab.SETTINGS && update) Box(Modifier.offset(12.dp, (-11).dp).size(8.dp).background(Coral, CircleShape))
            }
        }
    }
}
