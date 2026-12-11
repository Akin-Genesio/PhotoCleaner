package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionDao
import dev.photocleaner.data.db.VaultDao
import dev.photocleaner.data.db.VaultItemEntity
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.VaultItem
import dev.photocleaner.domain.repository.MediaSource
import dev.photocleaner.domain.repository.VaultRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * The vault on Room rows and files. Every change to the set of copies takes one lock, so settling unfinished copies
 * can never run while a batch is being copied.
 */
class VaultRepositoryImpl(
    private val dao: VaultDao,
    private val files: VaultFileStore,
    private val source: MediaSource,
    private val decisions: DecisionDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newUuid: () -> String = { UUID.randomUUID().toString() },
) : VaultRepository {

    private val lock = Mutex()

    override val items: Flow<List<VaultItem>> = dao.observeCommitted().map { rows -> rows.map { it.toItem() } }

    override suspend fun copyIn(items: List<MediaItem>): List<MediaItem> = lock.withLock {
        val copied = ArrayList<MediaItem>()
        for (item in items) {
            val uuid = newUuid()
            val input = source.open(item.type, item.id) ?: continue
            val sha = files.copyIn(input, uuid) ?: continue
            dao.insert(
                VaultItemEntity(
                    uuid = uuid,
                    originalId = item.id,
                    type = item.type,
                    name = nameOf(item),
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    dateTakenMillis = item.dateTakenMillis,
                    width = item.width,
                    height = item.height,
                    durationMillis = item.durationMillis,
                    originalPath = item.relativePath,
                    addedAt = clock(),
                    sha256 = sha,
                    committed = false,
                ),
            )
            copied += item
        }
        copied
    }

    override suspend fun settle(originalIds: Collection<Long>): Set<Long> = lock.withLock { settleLocked(originalIds.toSet()) }

    override suspend fun recover() {
        lock.withLock { settleLocked(dao.unfinished().mapTo(HashSet()) { it.originalId }) }
    }

    private suspend fun settleLocked(originalIds: Set<Long>): Set<Long> {
        val unfinished = dao.unfinished().filter { it.originalId in originalIds }
        if (unfinished.isEmpty()) return emptySet()
        val stillThere = source.existingIds(unfinished.map { it.originalId })
        val gone = HashSet<Long>()
        for (row in unfinished) {
            if (row.originalId in stillThere) {
                // The original was not deleted: the copy is an unwanted duplicate.
                files.delete(row.uuid)
                dao.delete(row.uuid)
            } else {
                dao.commit(row.uuid)
                gone += row.originalId
            }
        }
        // What the user decided about a photo that has left the gallery means nothing any more.
        gone.chunked(IDS_PER_QUERY).forEach { decisions.deleteAll(it) }
        return gone
    }

    override suspend fun restore(uuids: Collection<String>): Int = lock.withLock {
        var restored = 0
        for (row in dao.byUuid(uuids.toList()).filter { it.committed }) {
            val id = source.insert(
                type = row.type,
                name = row.name,
                mimeType = row.mimeType,
                dateTakenMillis = row.dateTakenMillis,
                relativePath = restoredFolder(row),
            ) { out -> files.copyTo(row.uuid, out) } ?: continue
            // Only a copy that reads back the same lets the vault let go of its own.
            val back = source.open(row.type, id)?.use { input ->
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
            if (back == row.sha256) {
                files.delete(row.uuid)
                dao.delete(row.uuid)
                restored++
            }
        }
        restored
    }

    override suspend fun deleteForever(uuids: Collection<String>) {
        lock.withLock {
            for (row in dao.byUuid(uuids.toList())) {
                files.delete(row.uuid)
                dao.delete(row.uuid)
            }
        }
    }

    override fun pathOf(item: VaultItem): String = files.file(item.uuid).absolutePath

    private fun nameOf(item: MediaItem): String =
        item.displayName ?: "${item.id}.${if (item.type == MediaType.VIDEO) "mp4" else "jpg"}"

    /**
     * Where a restored file goes: its original folder when that is one every app may write to (the camera folder, say),
     * otherwise a folder of its own, since another app's private folder (WhatsApp's) cannot be written to.
     */
    private fun restoredFolder(row: VaultItemEntity): String {
        val original = row.originalPath
        if (original != null && PUBLIC_FOLDERS.any { original.startsWith(it, ignoreCase = true) }) return original
        return if (row.type == MediaType.VIDEO) "Movies/PhotoCleaner Cofre/" else "Pictures/PhotoCleaner Cofre/"
    }
}

private const val IDS_PER_QUERY = 500

private val PUBLIC_FOLDERS = listOf("DCIM/", "Pictures/", "Movies/", "Download/", "Downloads/")
