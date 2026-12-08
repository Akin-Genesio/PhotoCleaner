package dev.photocleaner.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.platform.mediaUri
import dev.photocleaner.ui.theme.KeepGreen

/**
 * A square thumbnail shared by every grid (trash, gallery, albums). Videos carry a play mark and,
 * when [durationMillis] is known, their length. [description] is the screen-reader label of the cell.
 *
 * - While [selecting], a tap ticks or unticks the cell and it is announced as a checkbox.
 * - Otherwise a tap runs [onClick] (opening the item) and a long press runs [onLongClick] (starting a selection).
 *
 * @param sizePx the side to decode the picture at; grids with bigger cells ask for more.
 * @param decision what the user already decided about the item; kept items carry a green ✓ so they read as reviewed.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SelectableThumbnail(
    type: MediaType,
    id: Long,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    selecting: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    decision: Decision? = null,
    durationMillis: Long = 0,
    sizePx: Int = 300,
) {
    val context = LocalContext.current
    val request = remember(type, id, sizePx) {
        ImageRequest.Builder(context)
            .data(mediaUri(type, id))
            .size(sizePx)
            .crossfade(false)
            .build()
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (selecting) {
                    // toggleable merges its children's semantics into one node, so the label lives on the image:
                    // a screen reader then says "Foto 3 de 59 na lixeira, checkbox, not checked" as a single item.
                    Modifier.toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
                } else {
                    Modifier.combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick, onLongClick = onLongClick)
                },
            ),
    ) {
        AsyncImage(
            model = request,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (type == MediaType.VIDEO) {
            // A still frame looks like a photo, so videos carry a play mark.
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            )
        }
        if (decision == Decision.KEEP) {
            // Already reviewed and kept: a green check, so the user knows it needs no more attention.
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(KeepGreen)
                    .padding(2.dp),
            )
        }
        if (type == MediaType.VIDEO && durationMillis > 0) {
            Text(
                text = PtBr.duration(durationMillis),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            )
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp),
            )
        }
    }
}
