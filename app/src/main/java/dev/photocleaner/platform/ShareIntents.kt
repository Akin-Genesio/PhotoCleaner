// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.platform

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.shareMimeType
import dev.photocleaner.domain.model.shareable

/**
 * The intent that offers [items] (at most the shareable number) to other apps. The files stay where they are: the
 * receiving app is granted read access to each gallery address, so nothing is copied and no permission is needed.
 */
internal fun shareIntent(items: List<MediaItem>): Intent {
    val chosen = shareable(items)
    val uris = ArrayList(chosen.map { it.uri })
    val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = shareMimeType(chosen)
        if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.single()) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        clipData = ClipData.newRawUri(null, uris.first()).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return send
}

/**
 * Opens the system share sheet for [items]; nothing happens for an empty list, a toast says when no app can take them.
 * Returns false when some of [items] were left out because of the limit, so the caller can tell the user.
 */
private fun Context.share(items: List<MediaItem>): Boolean {
    if (items.isEmpty()) return true
    val chooser = Intent.createChooser(shareIntent(items), getString(R.string.share_chooser_title))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(chooser)
    } catch (e: android.content.ActivityNotFoundException) {
        Toast.makeText(this, R.string.share_no_app, Toast.LENGTH_SHORT).show()
    }
    return shareable(items).size == items.size
}

/** The share action for a screen: call it with the items to share; it answers false when some were left out. */
@Composable
fun rememberShare(): (List<MediaItem>) -> Boolean {
    val context = LocalContext.current
    return remember(context) { { items -> context.share(items) } }
}
