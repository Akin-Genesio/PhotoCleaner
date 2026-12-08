package dev.photocleaner.feature.trash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.TrashItem
import dev.photocleaner.ui.common.PtBr
import dev.photocleaner.ui.common.SelectableThumbnail
import dev.photocleaner.ui.common.ThumbnailAction

@Composable
internal fun TrashGrid(
    items: List<TrashItem>,
    selected: Set<Long>,
    enabled: Boolean,
    onToggle: (Long) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(items, key = { _, item -> item.mediaId }) { index, item ->
            val description = stringResource(
                if (item.type == MediaType.VIDEO) R.string.trash_video_description else R.string.trash_photo_description,
                PtBr.number(index + 1),
                PtBr.number(items.size),
            )
            SelectableThumbnail(
                type = item.type,
                id = item.mediaId,
                description = description,
                action = ThumbnailAction.Tick(selected = item.mediaId in selected) { onToggle(item.mediaId) },
                enabled = enabled,
            )
        }
    }
}

