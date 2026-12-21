// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.itemDateMillis
import java.time.ZoneId
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.photocleaner.domain.repository.MediaSource

class MediaStoreSource(private val resolver: ContentResolver) : MediaSource {

    override suspend fun loadMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val photos = query(MediaType.IMAGE)
        // Without the video permission Android hands back nothing, but be safe: a refusal must not hide the photos.
        val videos = try {
            query(MediaType.VIDEO)
        } catch (e: SecurityException) {
            emptyList()
        }
        // Mixed after the queries on purpose: see newestFirst for why the sort is not done in SQL.
        (photos + videos).newestFirst()
    }

    override suspend fun favoriteIds(): Set<Long> = withContext(Dispatchers.IO) {
        val found = HashSet<Long>()
        for (type in MediaType.entries) {
            try {
                resolver.query(
                    collection(type),
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.IS_FAVORITE} = 1",
                    null,
                    null,
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    while (cursor.moveToNext()) found.add(cursor.getLong(idCol))
                }
            } catch (e: SecurityException) {
                // Without the video permission there are no videos to list; photos are still answered.
            }
        }
        found
    }

    override suspend fun existingIds(ids: Collection<Long>): Set<Long> = withContext(Dispatchers.IO) {
        val found = HashSet<Long>()
        // SQLite caps the number of `?` in one statement, so ask in blocks.
        for (chunk in ids.chunked(EXISTING_IDS_CHUNK)) {
            val selection = "${MediaStore.MediaColumns._ID} IN (${chunk.joinToString(",") { "?" }})"
            val args = chunk.map { it.toString() }.toTypedArray()
            for (type in MediaType.entries) {
                resolver.query(collection(type), arrayOf(MediaStore.MediaColumns._ID), selection, args, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    while (cursor.moveToNext()) found.add(cursor.getLong(idCol))
                }
            }
        }
        found
    }

    /** Metadata only, so this stays cheap with thousands of items. */
    private fun query(type: MediaType): List<MediaItem> {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            if (type == MediaType.VIDEO) add(MediaStore.MediaColumns.DURATION)
        }.toTypedArray()

        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        return resolver.query(collection(type), projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val takenCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
            val durationCol = if (type == MediaType.VIDEO) cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION) else -1

            buildList(cursor.count) {
                while (cursor.moveToNext()) {
                    val taken = cursor.getLong(takenCol)
                    val name = cursor.getString(nameCol)
                    // DATE_ADDED is in seconds, DATE_TAKEN in milliseconds.
                    val date = itemDateMillis(taken, name, cursor.getLong(addedCol), zone, now)
                    add(
                        MediaItem(
                            id = cursor.getLong(idCol),
                            dateTakenMillis = date,
                            sizeBytes = cursor.getLong(sizeCol),
                            mimeType = cursor.getString(mimeCol),
                            bucketName = cursor.getString(bucketCol),
                            relativePath = cursor.getString(pathCol),
                            displayName = name,
                            type = type,
                            durationMillis = if (durationCol >= 0) cursor.getLong(durationCol) else 0,
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol),
                            hasRealDateTaken = taken > 0,
                        ),
                    )
                }
            }
        } ?: emptyList()
    }

    override suspend fun countAddedSince(seconds: Long): Int = withContext(Dispatchers.IO) {
        var total = 0
        for (type in MediaType.entries) {
            try {
                resolver.query(
                    collection(type),
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATE_ADDED} > ?",
                    arrayOf(seconds.toString()),
                    null,
                )?.use { total += it.count }
            } catch (e: SecurityException) {
                // Without the video permission there are no videos to count; photos are still counted.
            }
        }
        total
    }

    override suspend fun open(type: MediaType, id: Long): InputStream? = withContext(Dispatchers.IO) {
        try {
            resolver.openInputStream(ContentUris.withAppendedId(collection(type), id))
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun insert(
        type: MediaType,
        name: String,
        mimeType: String?,
        dateTakenMillis: Long,
        relativePath: String,
        write: suspend (OutputStream) -> Unit,
    ): Long? = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            if (mimeType != null) put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.DATE_TAKEN, dateTakenMillis)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection(type), values) ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { write(it) } ?: throw IllegalStateException("no output stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            ContentUris.parseId(uri)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    private fun collection(type: MediaType): Uri = when (type) {
        MediaType.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        MediaType.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }
}

private const val EXISTING_IDS_CHUNK = 500
