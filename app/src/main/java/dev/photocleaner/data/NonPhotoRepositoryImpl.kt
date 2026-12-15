package dev.photocleaner.data

import dev.photocleaner.data.db.NonPhotoDao
import dev.photocleaner.data.db.NonPhotoEntity
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.NonPhotoResult
import dev.photocleaner.domain.repository.NonPhotoRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.coroutines.cancellation.CancellationException

/**
 * Reads the pictures a few at a time and remembers each verdict in Room.
 *
 * @param analyze reads one picture: its verdict, null when it cannot be decoded, or throws when it could not be judged
 *   right now (the text recognition is not available), in which case nothing is remembered for it.
 */
class NonPhotoRepositoryImpl(
    private val dao: NonPhotoDao,
    private val analyze: suspend (MediaItem) -> NonPhotoResult?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : NonPhotoRepository {

    override suspend fun cachedOf(items: List<MediaItem>): Map<Long, NonPhotoResult> =
        items.map { it.id }.chunked(IDS_PER_QUERY)
            .flatMap { dao.rowsOf(it) }
            .associate { it.mediaId to it.result() }

    override suspend fun analyze(items: List<MediaItem>): Map<Long, NonPhotoResult> {
        val saved = cachedOf(items)
        val missing = items.filter { it.id !in saved }
        if (missing.isEmpty()) return saved
        val gate = Semaphore(PARALLEL_READS)
        val outcomes = coroutineScope {
            missing.map { item -> async(io) { gate.withPermit { item to attempt(item) } } }.awaitAll()
        }
        val now = clock()
        // A picture that cannot be decoded is remembered as a photo, so it is not tried over and over.
        val fresh = outcomes.filter { it.second.isSuccess }
            .associate { (item, outcome) -> item.id to (outcome.getOrNull() ?: NonPhotoResult(0.0, null)) }
        dao.upsertAll(fresh.map { (id, result) -> NonPhotoEntity.of(id, result, now) })
        return saved + fresh
    }

    private suspend fun attempt(item: MediaItem): Result<NonPhotoResult?> = try {
        Result.success(analyze(item))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private const val PARALLEL_READS = 3
private const val IDS_PER_QUERY = 500
