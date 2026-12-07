package dev.photocleaner.domain.model

/** One photo or video from the device gallery. Only metadata is held; pixels are loaded on demand. */
data class MediaItem(
    val id: Long,
    val dateTakenMillis: Long,
    val sizeBytes: Long,
    val mimeType: String?,
    val bucketName: String?,
    /** Folder inside the volume, e.g. `DCIM/Camera/`. Used to recognise categories such as WhatsApp. */
    val relativePath: String? = null,
    val type: MediaType = MediaType.IMAGE,
    /** Length of a video; 0 for photos. */
    val durationMillis: Long = 0,
) {
    val isVideo: Boolean get() = type == MediaType.VIDEO
}
