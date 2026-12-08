package dev.photocleaner.data

import android.content.ContentResolver
import android.util.Size
import dev.photocleaner.data.db.PhotoScoreDao
import dev.photocleaner.data.db.PhotoScoreEntity
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.laplacianVariance
import dev.photocleaner.domain.repository.SharpnessRepository
import dev.photocleaner.platform.mediaUri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Scores photos by decoding the gallery's own small thumbnail of each (cheap, and sharpness at that size
 * ranks the shots of one burst the same way), two at a time, and remembers the result in Room.
 */
class SharpnessRepositoryImpl(
    private val dao: PhotoScoreDao,
    /** Decodes one photo and scores it; null when it cannot be read. See [scoreOfThumbnail]. */
    private val thumbnailScore: (MediaItem) -> Double?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : SharpnessRepository {

    override suspend fun scoresOf(items: List<MediaItem>): Map<Long, Double> {
        val saved = items.map { it.id }.chunked(IDS_PER_QUERY)
            .flatMap { dao.scoresOf(it) }
            .associate { it.mediaId to it.sharpness }

        val missing = items.filter { it.id !in saved }
        if (missing.isEmpty()) return saved

        val gate = Semaphore(PARALLEL_DECODES)
        val fresh = coroutineScope {
            missing.map { item -> async(io) { gate.withPermit { thumbnailScore(item)?.let { item.id to it } } } }.awaitAll()
        }.filterNotNull().toMap()

        if (fresh.isNotEmpty()) dao.upsertAll(fresh.map { (id, score) -> PhotoScoreEntity(id, score, clock()) })
        return saved + fresh
    }
}

/** The sharpness of [item], from the gallery's own thumbnail of it; null when it cannot be decoded. */
fun scoreOfThumbnail(resolver: ContentResolver, item: MediaItem): Double? = try {
    val bitmap = resolver.loadThumbnail(mediaUri(MediaType.IMAGE, item.id), Size(THUMBNAIL_PX, THUMBNAIL_PX), null)
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    bitmap.recycle()
    laplacianVariance(IntArray(pixels.size) { luma(pixels[it]) }, width, height)
} catch (e: Exception) {
    null // a photo that cannot be read simply has no score
}

private fun luma(argb: Int): Int =
    (((argb shr 16) and 0xFF) * 299 + ((argb shr 8) and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

private const val THUMBNAIL_PX = 256
private const val PARALLEL_DECODES = 2
private const val IDS_PER_QUERY = 500
