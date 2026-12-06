package dev.photocleaner.data.media

import android.content.ContentResolver
import android.provider.MediaStore
import dev.photocleaner.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreSource(private val resolver: ContentResolver) : MediaSource {

    override suspend fun loadImages(): List<MediaItem> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media.DATE_ADDED} DESC"

        // Metadata only, so this stays cheap with tens of thousands of photos.
        resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)

            buildList(cursor.count) {
                while (cursor.moveToNext()) {
                    val taken = cursor.getLong(takenCol)
                    // DATE_ADDED is in seconds, DATE_TAKEN in milliseconds.
                    val date = if (taken > 0) taken else cursor.getLong(addedCol) * 1000
                    add(
                        MediaItem(
                            id = cursor.getLong(idCol),
                            dateTakenMillis = date,
                            sizeBytes = cursor.getLong(sizeCol),
                            mimeType = cursor.getString(mimeCol),
                            bucketName = cursor.getString(bucketCol),
                            relativePath = cursor.getString(pathCol),
                        ),
                    )
                }
            }
        } ?: emptyList()
    }
}
