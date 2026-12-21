// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.testing

import dev.photocleaner.domain.model.PhotoOfTheDay
import dev.photocleaner.domain.model.WidgetSource
import dev.photocleaner.domain.repository.WidgetSettings
import dev.photocleaner.data.db.DecisionDao
import dev.photocleaner.data.db.AlbumDao
import dev.photocleaner.data.db.AlbumEntity
import dev.photocleaner.data.db.AlbumItemEntity
import kotlinx.coroutines.runBlocking
import dev.photocleaner.domain.repository.MediaAccessSettings
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.data.db.DecisionRef
import dev.photocleaner.data.db.PhotoHashDao
import dev.photocleaner.data.db.PhotoHashEntity
import dev.photocleaner.data.db.PhotoScoreDao
import dev.photocleaner.data.db.PhotoScoreEntity
import dev.photocleaner.domain.repository.DEFAULT_GRID_COLUMNS
import dev.photocleaner.domain.repository.GallerySettings
import dev.photocleaner.domain.repository.clampGridColumns
import dev.photocleaner.domain.repository.MediaSource
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Photos with distinct, predictable fields so tests can check exactly what gets saved. */
fun photos(vararg ids: Long) = ids.map {
    MediaItem(id = it, dateTakenMillis = it * 1000, sizeBytes = it * 100, mimeType = "image/jpeg", bucketName = "Camera")
}

/** A photo in a given folder, for tests about categories and months. */
fun photo(id: Long, relativePath: String?, album: String? = null, takenMillis: Long = id * 1000) = MediaItem(
    id = id,
    dateTakenMillis = takenMillis,
    sizeBytes = id * 100,
    mimeType = "image/jpeg",
    bucketName = album,
    relativePath = relativePath,
)

/** A video, optionally in a given folder. */
fun video(
    id: Long,
    relativePath: String? = null,
    album: String? = null,
    takenMillis: Long = id * 1000,
    durationMillis: Long = 5_000,
) = MediaItem(
    id = id,
    dateTakenMillis = takenMillis,
    sizeBytes = id * 100,
    mimeType = "video/mp4",
    bucketName = album,
    relativePath = relativePath,
    type = MediaType.VIDEO,
    durationMillis = durationMillis,
)

class FakeMediaSource(var items: List<MediaItem> = emptyList()) : MediaSource {
    var failWith: Exception? = null

    /** When set, [existingIds] throws it, as the real source does when the gallery cannot be read. */
    var existingIdsFailure: Exception? = null

    override suspend fun loadMedia(): List<MediaItem> {
        failWith?.let { throw it }
        return items
    }

    /** The ids the fake system marks as favourites; only the ones in [items] are reported. */
    var favorites: Set<Long> = emptySet()

    override suspend fun favoriteIds(): Set<Long> = items.mapNotNullTo(HashSet()) { it.id.takeIf { id -> id in favorites } }

    override suspend fun existingIds(ids: Collection<Long>): Set<Long> {
        existingIdsFailure?.let { throw it }
        val wanted = ids.toSet()
        return items.mapNotNullTo(HashSet()) { it.id.takeIf { id -> id in wanted } }
    }

    /** When each item was added to the phone, in epoch seconds; an item without a time was added at 0. */
    val addedAtSeconds = HashMap<Long, Long>()

    override suspend fun countAddedSince(seconds: Long): Int = items.count { (addedAtSeconds[it.id] ?: 0L) > seconds }

    /** What [open] hands out, by id; an id without bytes cannot be opened. */
    val bytes = HashMap<Long, ByteArray>()

    /** What [insert] added, by new id. */
    val inserted = LinkedHashMap<Long, ByteArray>()
    val insertedNames = LinkedHashMap<Long, String>()
    val insertedFolders = LinkedHashMap<Long, String>()

    /** When set, [insert] refuses, as the system does when it cannot add a file. */
    var insertFails = false
    private var nextInserted = 9_000L

    override suspend fun open(type: MediaType, id: Long): java.io.InputStream? =
        (bytes[id] ?: inserted[id])?.inputStream()

    override suspend fun insert(
        type: MediaType,
        name: String,
        mimeType: String?,
        dateTakenMillis: Long,
        relativePath: String,
        write: suspend (java.io.OutputStream) -> Unit,
    ): Long? {
        if (insertFails) return null
        val out = java.io.ByteArrayOutputStream()
        write(out)
        val id = nextInserted++
        inserted[id] = out.toByteArray()
        insertedNames[id] = name
        insertedFolders[id] = relativePath
        return id
    }
}

/** In-memory stand-in for the Room DAO, with hooks to fail or hold back writes. */
class FakeDecisionDao : DecisionDao {
    val rows = LinkedHashMap<Long, DecisionEntity>()

    /** Bumped on every change, which is what makes the `observe*` flows re-emit, like Room's do. */
    private val changes = MutableStateFlow(0)

    /** The next this-many writes (upsert or delete) throw. */
    var failNextWrites = 0

    /** While set, upserts suspend until it completes. */
    var upsertGate: CompletableDeferred<Unit>? = null

    /** The most ids ever passed to one [move] or [deleteWhere] call; proves callers work in blocks. */
    var largestIdListSeen = 0
        private set

    override suspend fun upsert(entity: DecisionEntity) {
        upsertGate?.await()
        failIfRequested()
        rows[entity.mediaId] = entity
        changed()
    }

    override suspend fun delete(mediaId: Long) {
        failIfRequested()
        rows.remove(mediaId)
        changed()
    }

    override suspend fun upsertAll(entities: List<DecisionEntity>) {
        upsertGate?.await()
        failIfRequested()
        entities.forEach { rows[it.mediaId] = it }
        changed()
    }

    override suspend fun deleteAll(ids: List<Long>) {
        failIfRequested()
        largestIdListSeen = maxOf(largestIdListSeen, ids.size)
        ids.forEach { rows.remove(it) }
        changed()
    }

    override fun observeDecisions(): Flow<List<DecisionRef>> =
        changes.map { rows.values.map { DecisionRef(it.mediaId, it.decision) } }

    override suspend fun decisionsOf(ids: List<Long>): List<DecisionRef> {
        largestIdListSeen = maxOf(largestIdListSeen, ids.size)
        return ids.mapNotNull { rows[it]?.let { row -> DecisionRef(row.mediaId, row.decision) } }
    }

    override suspend fun decidedIds(): List<Long> = rows.keys.toList()

    override suspend fun allDecisions(): List<DecisionRef> = rows.values.map { DecisionRef(it.mediaId, it.decision) }

    override suspend fun count(decision: Decision): Int = rows.values.count { it.decision == decision }

    override fun observe(decision: Decision): Flow<List<DecisionEntity>> = changes.map {
        rows.values.filter { it.decision == decision }
            .sortedWith(compareByDescending<DecisionEntity> { it.decidedAt }.thenByDescending { it.mediaId })
    }

    override fun observeCount(decision: Decision): Flow<Int> =
        changes.map { rows.values.count { it.decision == decision } }

    override fun observeBytes(decision: Decision): Flow<Long> =
        changes.map { rows.values.filter { it.decision == decision }.sumOf { it.sizeBytes } }

    override suspend fun move(ids: List<Long>, from: Decision, to: Decision) {
        largestIdListSeen = maxOf(largestIdListSeen, ids.size)
        for (id in ids) rows[id]?.takeIf { it.decision == from }?.let { rows[id] = it.copy(decision = to) }
        changed()
    }

    override suspend fun deleteWhere(ids: List<Long>, decision: Decision) {
        largestIdListSeen = maxOf(largestIdListSeen, ids.size)
        for (id in ids) if (rows[id]?.decision == decision) rows.remove(id)
        changed()
    }

    private fun changed() = changes.update { it + 1 }

    private fun failIfRequested() {
        if (failNextWrites > 0) {
            failNextWrites--
            throw IllegalStateException("simulated write failure")
        }
    }
}

/** In-memory settings that keep the promise of the interface: a value outside the range is brought inside it. */
class FakeGallerySettings(columns: Int = DEFAULT_GRID_COLUMNS) : GallerySettings {
    override var sortOrder: dev.photocleaner.domain.model.SortOrder = dev.photocleaner.domain.model.SortOrder.NewestFirst

    override var columns: Int = clampGridColumns(columns)
        set(value) {
            field = clampGridColumns(value)
        }
}

/** In-memory stand-in for the score table. */
class FakePhotoScoreDao : PhotoScoreDao {
    val rows = LinkedHashMap<Long, PhotoScoreEntity>()
    var largestIdListSeen = 0
        private set

    override suspend fun scoresOf(ids: List<Long>): List<PhotoScoreEntity> {
        largestIdListSeen = maxOf(largestIdListSeen, ids.size)
        return ids.mapNotNull { rows[it] }
    }

    override suspend fun upsertAll(rows: List<PhotoScoreEntity>) {
        rows.forEach { this.rows[it.mediaId] = it }
    }
}

class FakePhotoHashDao : PhotoHashDao {
    val rows = LinkedHashMap<Long, PhotoHashEntity>()
    var largestIdListSeen = 0
        private set

    override suspend fun hashesOf(ids: List<Long>): List<PhotoHashEntity> {
        largestIdListSeen = maxOf(largestIdListSeen, ids.size)
        return ids.mapNotNull { rows[it] }
    }

    override suspend fun upsertAll(rows: List<PhotoHashEntity>) {
        rows.forEach { this.rows[it.mediaId] = it }
    }
}

/** Plays the system's answer to a favourite request: it now marks (or no longer marks) [ids], and the dialog is allowed. */
fun FavoriteRepository.confirm(source: FakeMediaSource, vararg ids: Long, favorite: Boolean = true) = runBlocking {
    source.favorites = if (favorite) source.favorites + ids.toSet() else source.favorites - ids.toSet()
    writes.resolve(allowed = true)
}

class FakeAlbumDao : AlbumDao {
    val albums = LinkedHashMap<String, AlbumEntity>()
    val members = LinkedHashSet<AlbumItemEntity>()

    override suspend fun albums() = albums.values.toList()
    override suspend fun items() = members.toList()
    override suspend fun upsertAlbum(row: AlbumEntity) {
        albums[row.albumKey] = row
    }
    override suspend fun deleteAlbum(key: String) {
        albums.remove(key)
    }
    override suspend fun upsertItems(rows: List<AlbumItemEntity>) {
        members += rows
    }
    override suspend fun deleteItems(key: String, ids: List<Long>) {
        members.removeAll { it.albumKey == key && it.mediaId in ids }
    }
    override suspend fun deleteItemsOf(key: String) {
        members.removeAll { it.albumKey == key }
    }
    override suspend fun moveItems(oldKey: String, newKey: String) {
        val moved = members.filter { it.albumKey == oldKey }.map { it.copy(albumKey = newKey) }
        members.removeAll { it.albumKey == oldKey }
        members += moved
    }
}

class FakeMediaAccessSettings(override var promptAnswered: Boolean = false, override var permissionAsked: Boolean = false) : MediaAccessSettings

/** A photo taken at a real capture date, with the pixels and size that decide which shot of a burst is best. */
fun burstPhoto(id: Long, takenMillis: Long, width: Int = 1200, height: Int = 900, sizeBytes: Long = id * 100) = MediaItem(
    id = id,
    dateTakenMillis = takenMillis,
    sizeBytes = sizeBytes,
    mimeType = "image/jpeg",
    bucketName = "Camera",
    relativePath = "DCIM/Camera/",
    width = width,
    height = height,
    hasRealDateTaken = true,
)

/** Settings that are never saved: what a test or a screen built without a store sees. */
class InMemoryWidgetSettings(
    private var source: WidgetSource = WidgetSource(),
    private var current: PhotoOfTheDay? = null,
) : WidgetSettings {
    override suspend fun source() = source
    override suspend fun setSource(source: WidgetSource) { this.source = source }
    override suspend fun current() = current
    override suspend fun setCurrent(photo: PhotoOfTheDay) { current = photo }
}

class FakeVaultDao : dev.photocleaner.data.db.VaultDao {
    val rows = LinkedHashMap<String, dev.photocleaner.data.db.VaultItemEntity>()
    private val changes = MutableStateFlow(0)

    override fun observeCommitted() = changes.map {
        rows.values.filter { row -> row.committed }.sortedByDescending { row -> row.addedAt }
    }

    override suspend fun unfinished() = rows.values.filter { !it.committed }

    override suspend fun byUuid(uuids: List<String>) = rows.values.filter { it.uuid in uuids }

    override suspend fun insert(row: dev.photocleaner.data.db.VaultItemEntity) {
        rows[row.uuid] = row
        changes.value++
    }

    override suspend fun commit(uuid: String) {
        rows[uuid]?.let { rows[uuid] = it.copy(committed = true) }
        changes.value++
    }

    override suspend fun delete(uuid: String) {
        rows.remove(uuid)
        changes.value++
    }
}

class FakeReminderSettings(
    override var enabled: Boolean = true,
    override var baselineSeconds: Long = 0L,
    override var promptAnswered: Boolean = false,
) : dev.photocleaner.domain.repository.ReminderSettings

class FakeNonPhotoDao : dev.photocleaner.data.db.NonPhotoDao {
    val rows = LinkedHashMap<Long, dev.photocleaner.data.db.NonPhotoEntity>()
    var largestIdListSeen = 0
        private set

    override suspend fun rowsOf(ids: List<Long>): List<dev.photocleaner.data.db.NonPhotoEntity> {
        largestIdListSeen = maxOf(largestIdListSeen, ids.size)
        return ids.mapNotNull { rows[it] }
    }

    override suspend fun upsertAll(rows: List<dev.photocleaner.data.db.NonPhotoEntity>) {
        rows.forEach { this.rows[it.mediaId] = it }
    }
}
