// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.testing.FakeAlbumDao
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.PerceptualHash
import dev.photocleaner.domain.model.SimilarStat
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.burstPhoto
import dev.photocleaner.testing.photo
import dev.photocleaner.testing.photos
import dev.photocleaner.testing.video
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import dev.photocleaner.domain.model.Stat

class MediaRepositoryTest {

    private val dao = FakeDecisionDao()

    private fun decision(id: Long, decision: Decision) = DecisionEntity(id, decision, 0, 0, null, 0)

    @Test
    fun `decisions about photos no longer in the gallery do not affect the queue or the total`() = runBlocking {
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(99, Decision.TRASH)) // deleted by another app
        val repository = MediaRepositoryImpl(FakeMediaSource(photos(1, 2, 3)), dao)

        val queue = repository.loadQueue()

        assertEquals(listOf(1L, 3L), queue.pending.map { it.id })
        assertEquals(3, queue.total)
    }

    @Test
    fun `counters add up every recorded decision`() = runBlocking {
        dao.upsert(decision(1, Decision.KEEP))
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(99, Decision.TRASH))
        val repository = MediaRepositoryImpl(FakeMediaSource(photos(1, 2, 3)), dao)

        val queue = repository.loadQueue()

        assertEquals(2, queue.kept)
        assertEquals(1, queue.trashed)
    }

    @Test
    fun `the queue holds only the chosen filter and the total follows it`() = runBlocking {
        val gallery = listOf(
            photo(1, "DCIM/Camera/"),
            photo(2, "WhatsApp/Media/WhatsApp Images/"),
            photo(3, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"),
            photo(4, "DCIM/Camera/"),
        )
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(99, Decision.TRASH))
        val repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao, zone = { ZoneOffset.UTC })

        val queue = repository.loadQueue(MediaFilter.InCategory(Category.WhatsApp))

        assertEquals(listOf(3L), queue.pending.map { it.id })
        assertEquals(2, queue.total)
        // The counters stay global: they do not depend on the filter.
        assertEquals(1, queue.kept)
        assertEquals(1, queue.trashed)
    }

    @Test
    fun `a month filter uses the phone's time zone`() = runBlocking {
        val onApril1stAt01Utc = Instant.parse("2024-04-01T01:00:00Z").toEpochMilli()
        val gallery = listOf(photo(1, "DCIM/Camera/", takenMillis = onApril1stAt01Utc))
        val march = MediaFilter.Month(YearMonth.of(2024, 3))

        val inSaoPaulo = MediaRepositoryImpl(FakeMediaSource(gallery), dao, zone = { ZoneId.of("America/Sao_Paulo") })
        val inUtc = MediaRepositoryImpl(FakeMediaSource(gallery), dao, zone = { ZoneOffset.UTC })

        assertEquals(1, inSaoPaulo.loadQueue(march).total)
        assertEquals(0, inUtc.loadQueue(march).total)
    }

    @Test
    fun `stats count decided photos as reviewed`() = runBlocking {
        dao.upsert(decision(1, Decision.TRASH))
        val repository = MediaRepositoryImpl(FakeMediaSource(photos(1, 2, 3)), dao, zone = { ZoneOffset.UTC })

        val stats = repository.loadStats()

        assertEquals(Stat(total = 3, pending = 2), stats.all)
    }

    @Test
    fun `deciding stores the photo's details and restoring the nothing it had removes them`() = runBlocking {
        val repository = MediaRepositoryImpl(FakeMediaSource(), dao, clock = { 777L })
        val photo = photos(5).single()

        val previous = repository.decideAll(listOf(photo), Decision.TRASH)
        assertEquals(DecisionEntity(5, Decision.TRASH, 500, 5000, "Camera", 777), dao.rows[5])

        repository.restoreDecisions(previous)
        assertNull(dao.rows[5])
    }

    @Test
    fun `deciding records whether the item is a photo or a video`() = runBlocking {
        val repository = MediaRepositoryImpl(FakeMediaSource(), dao, clock = { 1L })

        repository.decideAll(listOf(photos(1).single(), video(2)), Decision.TRASH)

        assertEquals(MediaType.IMAGE, dao.rows.getValue(1).mediaType)
        assertEquals(MediaType.VIDEO, dao.rows.getValue(2).mediaType)
    }

    @Test
    fun `the queue mixes photos and videos newest first`() = runBlocking {
        val gallery = listOf(photo(1, "DCIM/Camera/", takenMillis = 1_000), video(2, relativePath = "Movies/", takenMillis = 3_000), photo(3, "DCIM/Camera/", takenMillis = 2_000))
        val repository = MediaRepositoryImpl(FakeMediaSource(gallery.sortedByDescending { it.dateTakenMillis }), dao)

        val queue = repository.loadQueue(MediaFilter.All)

        assertEquals(listOf(2L, 3L, 1L), queue.pending.map { it.id })
        assertEquals(listOf(MediaType.VIDEO, MediaType.IMAGE, MediaType.IMAGE), queue.pending.map { it.type })
    }

    @Test
    fun `the videos filter queues only videos`() = runBlocking {
        val gallery = listOf(photo(1, "DCIM/Camera/"), video(2, relativePath = "Movies/"), video(3, relativePath = "DCIM/Camera/"))
        val repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao)

        val queue = repository.loadQueue(MediaFilter.InCategory(dev.photocleaner.domain.model.Category.Videos))

        assertEquals(setOf(2L, 3L), queue.pending.map { it.id }.toSet())
        assertEquals(2, queue.total)
    }

    @Test
    fun `loadAll returns every item of the filter, decided or not, newest first`() = runBlocking {
        val gallery = listOf(
            photo(4, "DCIM/Camera/"),
            photo(3, "WhatsApp/Media/WhatsApp Images/"),
            photo(2, "DCIM/Camera/"),
            photo(1, "DCIM/Camera/"),
        )
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(3, Decision.TRASH))
        val repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao)

        assertEquals(listOf(4L, 3L, 2L, 1L), repository.loadAll(MediaFilter.All).map { it.id })
        assertEquals(listOf(4L, 2L, 1L), repository.loadAll(MediaFilter.InCategory(Category.Camera)).map { it.id })
    }

    @Test
    fun `observeDecisions maps every decided item to its decision and follows the database`() = runBlocking {
        val repository = MediaRepositoryImpl(FakeMediaSource(), dao)
        assertEquals(emptyMap<Long, Decision>(), repository.observeDecisions().first())

        dao.upsert(decision(1, Decision.KEEP))
        dao.upsert(decision(2, Decision.TRASH))

        assertEquals(mapOf(1L to Decision.KEEP, 2L to Decision.TRASH), repository.observeDecisions().first())
    }

    @Test
    fun `deciding many at once records each with its details and reports what each had before`() = runBlocking {
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(3, Decision.TRASH))
        val repository = MediaRepositoryImpl(FakeMediaSource(), dao, clock = { 99L })
        val items = photos(1, 2, 3)

        val previous = repository.decideAll(items, Decision.TRASH)

        assertEquals(listOf(null, Decision.KEEP, Decision.TRASH), previous.map { it.decision })
        assertEquals(items, previous.map { it.item })
        assertEquals(setOf(1L, 2L, 3L), dao.rows.keys)
        assertEquals(DecisionEntity(2, Decision.TRASH, 200, 2000, "Camera", 99), dao.rows[2])
    }

    @Test
    fun `restoring puts each item back to what it had, including no decision at all`() = runBlocking {
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(3, Decision.TRASH))
        val repository = MediaRepositoryImpl(FakeMediaSource(), dao)
        val previous = repository.decideAll(photos(1, 2, 3), Decision.TRASH)

        repository.restoreDecisions(previous)

        assertNull(dao.rows[1]) // had none, so it has none again
        assertEquals(Decision.KEEP, dao.rows.getValue(2).decision)
        assertEquals(Decision.TRASH, dao.rows.getValue(3).decision)
    }

    @Test
    fun `big selections are sent to the database in blocks of at most 500 ids`() = runBlocking {
        val repository = MediaRepositoryImpl(FakeMediaSource(), dao)
        val items = photos(*(1L..1200L).toList().toLongArray())

        val previous = repository.decideAll(items, Decision.KEEP)
        assertEquals(1200, dao.rows.size)
        assertTrue("largest block was ${dao.largestIdListSeen}", dao.largestIdListSeen <= 500)

        repository.restoreDecisions(previous)
        assertTrue(dao.rows.isEmpty())
        assertTrue(dao.largestIdListSeen <= 500)
    }

    @Test
    fun `the stats count the bursts, leaving out the trash and keeping the kept`() = runBlocking {
        val t0 = 1_000_000_000L
        val gallery = listOf(
            burstPhoto(1, t0), burstPhoto(2, t0 + 3_000), burstPhoto(3, t0 + 6_000), // a burst of three
            burstPhoto(4, t0 + 600_000), burstPhoto(5, t0 + 603_000), // a pair
        )
        dao.upsert(decision(3, Decision.TRASH))
        dao.upsert(decision(1, Decision.KEEP))
        val repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined)

        val similar = repository.loadStats().similarCamera

        assertEquals(SimilarStat(groups = 2, photos = 4), similar) // 1+2 (3 is in the trash) and 4+5
    }

    @Test
    fun `the stats count the kept items still in the gallery`() = runBlocking {
        dao.upsert(decision(1, Decision.KEEP))
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(3, Decision.TRASH))
        dao.upsert(decision(99, Decision.KEEP)) // no longer in the gallery
        val repository = MediaRepositoryImpl(FakeMediaSource(photos(1, 2, 3, 4)), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined)

        assertEquals(2, repository.loadStats().kept)
    }

    private fun whatsapp(id: Long) = photo(id, "WhatsApp/Media/WhatsApp Images/", takenMillis = id * 1000)

    private fun hashed(vararg ids: Long) = ids.associateWith { id -> PerceptualHash(0x5555555555555555L, 0x5555555555555555L, 0x5555555555555555L, 0x5555555555555555L xor id) }

    @Test
    fun `the general similar photos need every candidate analysed before they are counted`() = runBlocking {
        val gallery = listOf(whatsapp(1), whatsapp(2), whatsapp(3), burstPhoto(9, 1_000_000)) // 9 is the camera's
        dao.upsert(decision(3, Decision.TRASH))
        // 1 and 2 are analysed; 3 is in the trash so it is not a candidate.
        val repository = MediaRepositoryImpl(
            FakeMediaSource(gallery), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined,
            cachedHashes = { items -> hashed(1, 2).filterKeys { id -> items.any { it.id == id } } },
        )

        val general = repository.loadStats().similarGeneral

        assertEquals(2, general.candidates)
        assertEquals(2, general.analyzed)
        assertTrue(general.complete)
        assertEquals(SimilarStat(groups = 1, photos = 2), general.groups)
    }

    @Test
    fun `with photos still to analyse the general similar photos report the progress and no groups`() = runBlocking {
        val gallery = listOf(whatsapp(1), whatsapp(2), whatsapp(3))
        val repository = MediaRepositoryImpl(
            FakeMediaSource(gallery), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined,
            cachedHashes = { hashed(1, 2) },
        )

        val general = repository.loadStats().similarGeneral

        assertEquals(3, general.candidates)
        assertEquals(2, general.analyzed)
        assertFalse(general.complete)
        assertEquals(SimilarStat(0, 0), general.groups)
    }

    @Test
    fun `the camera's bursts do not count the other folders, even when they carry a capture date`() = runBlocking {
        val t0 = 1_000_000_000L
        val elsewhere = photo(5, "Pictures/Instagram/", takenMillis = t0).copy(hasRealDateTaken = true)
        val gallery = listOf(burstPhoto(1, t0), burstPhoto(2, t0 + 3_000), elsewhere, elsewhere.copy(id = 6, dateTakenMillis = t0 + 2_000))
        val repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined)

        assertEquals(SimilarStat(groups = 1, photos = 2), repository.loadStats().similarCamera)
    }

    @Test
    fun `the favourites filter lists the favourites wherever they are, and the stats count them`() = runBlocking {
        val gallery = listOf(photo(1, "DCIM/Camera/"), photo(2, "Pictures/PhotoCleaner/Viagem/"), photo(3, "DCIM/Camera/"), photo(4, "Download/"))
        val source = FakeMediaSource(gallery).apply { favorites = setOf(1L, 2L, 99L) } // 99 is no longer in the gallery
        dao.upsert(decision(1, Decision.KEEP))
        val repository = MediaRepositoryImpl(
            source, dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, favorites = FavoriteRepositoryImpl(source),
        )

        assertEquals(listOf(1L, 2L), repository.loadAll(MediaFilter.Favorites).map { it.id })
        assertEquals(listOf(2L), repository.loadQueue(MediaFilter.Favorites).pending.map { it.id })
        assertEquals(Stat(total = 2, pending = 1), repository.loadStats().favorites)
    }

    @Test
    fun `a favourite in the trash is not counted among the pending ones, but is still a favourite of the gallery`() = runBlocking {
        val source = FakeMediaSource(listOf(photo(1, "DCIM/Camera/"), photo(2, "DCIM/Camera/"))).apply { favorites = setOf(1L, 2L) }
        dao.upsert(decision(2, Decision.TRASH))
        val repository = MediaRepositoryImpl(
            source, dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, favorites = FavoriteRepositoryImpl(source),
        )

        assertEquals(1, repository.loadQueue(MediaFilter.Favorites).pending.size)
    }

    @Test
    fun `without a favourite repository there are no favourites`() = runBlocking {
        val repository = MediaRepositoryImpl(FakeMediaSource(photos(1, 2)), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined)

        assertEquals(Stat(0, 0), repository.loadStats().favorites)
        assertEquals(emptyList<Long>(), repository.loadAll(MediaFilter.Favorites).map { it.id })
    }

    @Test
    fun `an album lists its members wherever they are, and an item in one stays in its categories`() = runBlocking {
        val gallery = listOf(
            photo(1, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"),
            photo(2, "DCIM/Camera/"),
            photo(3, "DCIM/Camera/"),
        )
        val albums = AlbumRepositoryImpl(FakeAlbumDao())
        albums.add("Viagem", gallery.take(2))
        val repository = MediaRepositoryImpl(
            FakeMediaSource(gallery), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, albums = albums,
        )

        assertEquals(listOf(1L, 2L), repository.loadAll(MediaFilter.InAlbum("viagem")).map { it.id })
        assertEquals(listOf(1L), repository.loadAll(MediaFilter.InCategory(Category.WhatsApp)).map { it.id }) // still WhatsApp
        assertEquals(listOf(1L, 2L, 3L), repository.loadAll(MediaFilter.All).map { it.id })
        val stats = repository.loadStats()
        assertEquals(1, stats.categories.getValue(Category.WhatsApp).total)
        assertEquals(listOf("Viagem"), stats.albums.map { it.name })
        assertEquals(2, stats.albums.single().total)
    }

    @Test
    fun `the queue of an album is its members still to review`() = runBlocking {
        val gallery = photos(3, 2, 1)
        val albums = AlbumRepositoryImpl(FakeAlbumDao())
        albums.add("Viagem", gallery.take(2))
        dao.upsert(decision(3, Decision.KEEP))
        val repository = MediaRepositoryImpl(
            FakeMediaSource(gallery), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, albums = albums,
        )

        val queue = repository.loadQueue(MediaFilter.InAlbum("Viagem"))

        assertEquals(listOf(2L), queue.pending.map { it.id })
        assertEquals(2, queue.total)
    }

    @Test
    fun `an album that does not exist is empty`() = runBlocking {
        val repository = MediaRepositoryImpl(FakeMediaSource(photos(1, 2)), dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined)

        assertEquals(emptyList<Long>(), repository.loadAll(MediaFilter.InAlbum("Nada")).map { it.id })
    }

    @Test
    fun `the queue and the grid follow the chosen order, and the source keeps handing out newest first`() = runBlocking {
        var order = dev.photocleaner.domain.model.SortOrder.NewestFirst
        val repository = MediaRepositoryImpl(FakeMediaSource(photos(3, 2, 1)), dao, sortOrder = { order })

        assertEquals(listOf(3L, 2L, 1L), repository.loadQueue().pending.map { it.id })
        assertEquals(listOf(3L, 2L, 1L), repository.loadAll(MediaFilter.All).map { it.id })

        order = dev.photocleaner.domain.model.SortOrder.OldestFirst

        assertEquals(listOf(1L, 2L, 3L), repository.loadQueue().pending.map { it.id })
        assertEquals(listOf(1L, 2L, 3L), repository.loadAll(MediaFilter.All).map { it.id })
    }
}
