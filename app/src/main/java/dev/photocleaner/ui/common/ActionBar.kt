package dev.photocleaner.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * One button of an [ActionSlotBar]. Screens hand the bar a list of these, so a new action (favourite,
 * add to album, share) is one more entry in the list rather than a change to the bar.
 */
data class ActionSlot(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    /** Background of the button; the theme's primary colour when null. */
    val color: Color? = null,
)

/** A row of equally wide action buttons, for what can be done with the current selection or item. */
@Composable
fun ActionSlotBar(slots: List<ActionSlot>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (slot in slots) {
            Button(
                onClick = slot.onClick,
                enabled = slot.enabled,
                modifier = Modifier.weight(1f),
                colors = if (slot.color != null) ButtonDefaults.buttonColors(containerColor = slot.color) else ButtonDefaults.buttonColors(),
            ) {
                Icon(slot.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(slot.label, maxLines = 1)
            }
        }
    }
}
