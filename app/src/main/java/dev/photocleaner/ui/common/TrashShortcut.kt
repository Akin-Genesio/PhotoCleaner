package dev.photocleaner.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import dev.photocleaner.R

/** Opens the trash; the badge shows how many items are in it. */
@Composable
fun TrashShortcut(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        BadgedBox(
            badge = {
                if (count > 0) Badge { Text(if (count > 999) "999+" else count.toString()) }
            },
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = pluralStringResource(R.plurals.trash_button_description, count, count),
            )
        }
    }
}
