package dev.photocleaner.model

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

/** One photo from the device gallery. Only metadata is held; pixels are loaded by Coil on demand. */
data class MediaItem(
    val id: Long,
    val dateTakenMillis: Long,
    val sizeBytes: Long,
    val mimeType: String?,
    val bucketName: String?,
    /** Folder inside the volume, e.g. `DCIM/Camera/`. Used to recognise categories such as WhatsApp. */
    val relativePath: String? = null,
) {
    // Built on access so the model stays free of Android framework calls (plain JVM unit tests).
    val uri: Uri
        get() = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
}
