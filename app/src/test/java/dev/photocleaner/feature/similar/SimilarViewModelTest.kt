// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.similar

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PerceptualHash
import dev.photocleaner.domain.model.SimilarKind
import dev.photocleaner.domain.repository.PhotoAnalysisRepository
import dev.photocleaner.testing.photo
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.burstPhoto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

/**
 * What the test decides about the photos: their sharpness and hashes. [gate] holds the sharpness analysis back
 * until the test lets it go; [hashGate] does the same for the hash analysis, one block at a time.
 */
private class FakeAnalysis(
    private val scores: Map<Long, Double> = emptyMap(),
    private val hashes: Map<Long, PerceptualHash> = emptyMap(),
    cached: Set<Long> = emptySet(),
    val gate: CompletableDeferred<Unit>? = null,
    private val fail: Boolean = false,
    val hashGate: CompletableDeferred<Unit>? = null,
) : PhotoAnalysisRepository {
    private val remembered = hashes.filterKeys { it in cached }.toMutableMap()

    /** The sizes of the blocks asked to be analysed, in order. */
    val hashedBlocks = mutableListOf<List<Long>>()

    override suspend fun scoresOf(items: List<MediaItem>): Map<Long, Double> {
        gate?.await()
        if (fail) error("cannot read the pictures")
        val wanted = items.map { it.id }.toSet()
        return scores.filterKeys { it in wanted }
    }

    override suspend fun hashesOf(items: List<MediaItem>): Map<Long, PerceptualHash> {
        hashGate?.await()
        hashedBlocks += items.map { it.id }
        items.forEach { remembered[it.id] = hashes[it.id] ?: PerceptualHash.ZERO }
        return items.associate { it.id to remembered.getValue(it.id) }
    }

    override suspend fun cachedHashesOf(items: List<MediaItem>): Map<Long, PerceptualHash> =
        items.mapNotNull { item -> remembered[item.id]?.let { item.id to it } }.toMap()
}

@OptIn(ExperimentalCoroutinesApi::class)
class SimilarViewModelTest {

    private val dao = FakeDecisionDao()

    // Newest burst: 11 and 10, 4 s apart. Older burst: 1, 2, 3, 4 s apart. Photo 20 is alone.
    private val gallery = listOf(
        burstPhoto(11, takenMillis = 1_000_000 + 4_000),
        burstPhoto(10, takenMillis = 1_000_000),
        burstPhoto(20, takenMillis = 500_000),
        burstPhoto(3, takenMillis = 8_000),
        burstPhoto(2, takenMillis = 4_000),
        burstPhoto(1, takenMillis = 0),
    )

    // In the older burst photo 1 is sharp; in the newer one photo 10 is.
    private val scores = mapOf(1L to 100.0, 2L to 10.0, 3L to 10.0, 10L to 80.0, 11L to 5.0)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(analysis: PhotoAnalysisRepository = FakeAnalysis(scores)) = SimilarViewModel(
        repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao, clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
        photos = analysis,
        kind = SimilarKind.Camera,
        zone = { ZoneOffset.UTC },
        computation = Dispatchers.Unconfined,
    )

    private fun decided(id: Long, decision: Decision) = runBlocking {
        dao.upsert(DecisionEntity(id, decision, sizeBytes = 0, dateTakenMillis = 0, bucketName = null, decidedAt = 1))
    }

    private fun SimilarViewModel.groupIds() = state.value.groups.map { g -> g.items.map { it.id } }

    @Test
    fun `lists the bursts newest first and leaves out a photo that is alone`() {
        val vm = viewModel()

        assertEquals(listOf(listOf(10L, 11L), listOf(1L, 2L, 3L)), vm.groupIds())
        assertEquals(2, vm.state.value.totalGroups)
    }

    private fun SimilarViewModel.groupKey(index: Int) = state.value.groups[index].key

    @Test
    fun `nothing is ticked by default, even once the scores have arrived and the best is marked`() {
        val vm = viewModel()

        assertTrue(vm.state.value.selected.isEmpty())
        assertEquals(mapOf(vm.groupKey(0) to 10L, vm.groupKey(1) to 1L), vm.state.value.best)
        assertFalse(vm.state.value.analyzing)
    }

    @Test
    fun `selecting a burst ticks every photo but the best, and again unticks them`() {
        val vm = viewModel()

        vm.toggleGroup(vm.groupKey(1))
        assertEquals(setOf(2L, 3L), vm.state.value.selected)

        vm.toggleGroup(vm.groupKey(1))
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `the ticked photos add up to the space deleting them frees`() {
        val vm = viewModel()
        assertEquals(0L, vm.state.value.selectedBytes)

        vm.toggle(2) // 200 bytes
        vm.toggle(3) // 300 bytes
        vm.toggle(11) // 1100 bytes

        assertEquals(1_600L, vm.state.value.selectedBytes)

        vm.toggle(3)
        assertEquals(1_300L, vm.state.value.selectedBytes)
    }

    @Test
    fun `keeping the best of a burst keeps it and sends the others to the trash, and undo puts them all back`() {
        val vm = viewModel()
        val key = vm.groupKey(1) // 1, 2, 3 with 1 the sharpest

        vm.keepBest(key)

        assertEquals(Decision.KEEP, vm.state.value.decisions[1])
        assertEquals(SimilarMessage.Trashed(2), vm.state.value.message)
        assertEquals(listOf(listOf(10L, 11L)), vm.groupIds()) // the burst is settled, only the other one is left
        vm.undoLast()
        assertNull(vm.state.value.decisions[1])
        assertEquals(listOf(listOf(10L, 11L), listOf(1L, 2L, 3L)), vm.groupIds())
    }

    @Test
    fun `keeping the best does nothing until the burst has been analysed`() {
        val vm = viewModel(FakeAnalysis(scores, gate = CompletableDeferred()))

        vm.keepBest(vm.groupKey(1))

        assertNull(vm.state.value.message)
        assertTrue(vm.state.value.decisions.isEmpty())
    }

    @Test
    fun `selecting a burst finishes the job when some of its photos are ticked already`() {
        val vm = viewModel()
        vm.toggle(2)

        vm.toggleGroup(vm.groupKey(1))

        assertEquals(setOf(2L, 3L), vm.state.value.selected)
    }

    @Test
    fun `selecting a burst does nothing until it has been analysed`() {
        val gate = CompletableDeferred<Unit>()
        val vm = viewModel(FakeAnalysis(scores, gate = gate))

        vm.toggleGroup(vm.groupKey(1))
        assertTrue(vm.state.value.selected.isEmpty())
        assertTrue(vm.state.value.analyzing)
        assertEquals(0, vm.state.value.analyzed)

        gate.complete(Unit)
        assertEquals(2, vm.state.value.analyzed)
        vm.toggleGroup(vm.groupKey(1))

        assertEquals(setOf(2L, 3L), vm.state.value.selected)
    }

    @Test
    fun `selecting a burst never ticks a photo the user already kept, which stays in the burst`() {
        decided(3, Decision.KEEP)
        val vm = viewModel()

        vm.toggleGroup(vm.groupKey(1))

        assertEquals(listOf(1L, 2L, 3L), vm.groupIds()[1])
        assertEquals(setOf(2L), vm.state.value.selected)
        assertEquals(Decision.KEEP, vm.state.value.decisions[3L])
    }

    @Test
    fun `excluding the selected photos trashes them, and a burst left with one photo disappears`() {
        val vm = viewModel()
        vm.toggleGroup(vm.groupKey(0))
        vm.toggleGroup(vm.groupKey(1))

        vm.excludeSelected()

        assertEquals(setOf(2L, 3L, 11L), dao.rows.keys)
        assertTrue(dao.rows.values.all { it.decision == Decision.TRASH })
        assertTrue(vm.state.value.groups.isEmpty())
        assertEquals(SimilarMessage.Trashed(3), vm.state.value.message)
    }

    @Test
    fun `excluding one burst leaves the others alone`() {
        val vm = viewModel()
        vm.toggleGroup(vm.groupKey(0))
        vm.toggleGroup(vm.groupKey(1))

        vm.excludeGroup(vm.groupKey(1))

        assertEquals(setOf(2L, 3L), dao.rows.keys)
        assertEquals(listOf(listOf(10L, 11L)), vm.groupIds())
        assertEquals(setOf(11L), vm.state.value.selected)
    }

    @Test
    fun `a ticked photo that was kept goes to the trash too, and undo gives back the keep`() {
        decided(3, Decision.KEEP)
        val vm = viewModel()
        vm.toggle(3)

        vm.excludeGroup(vm.groupKey(1))
        assertEquals(Decision.TRASH, dao.rows[3L]?.decision)

        vm.undoLast()

        assertEquals(Decision.KEEP, dao.rows[3L]?.decision)
        assertNull(dao.rows[2L])
        assertEquals(listOf(1L, 2L, 3L), vm.groupIds()[1])
    }

    @Test
    fun `undo brings the excluded photos back to their burst`() {
        val vm = viewModel()
        vm.toggleGroup(vm.groupKey(0))
        vm.toggleGroup(vm.groupKey(1))
        vm.excludeSelected()

        vm.undoLast()

        assertTrue(dao.rows.isEmpty())
        assertEquals(listOf(listOf(10L, 11L), listOf(1L, 2L, 3L)), vm.groupIds())
    }

    @Test
    fun `nothing ticked means excluding does nothing`() {
        val vm = viewModel()

        vm.excludeSelected()

        assertTrue(dao.rows.isEmpty())
        assertNull(vm.state.value.message)
    }

    @Test
    fun `when the analysis fails the bursts stay, there is no best, and the user is told`() {
        val vm = viewModel(FakeAnalysis(scores, fail = true))

        assertTrue(vm.state.value.analysisFailed)
        assertFalse(vm.state.value.analyzing)
        assertTrue(vm.state.value.best.isEmpty())
        assertEquals(2, vm.state.value.groups.size)
    }

    @Test
    fun `the message is cleared once shown`() {
        val vm = viewModel()
        vm.toggleGroup(vm.groupKey(0))
        vm.excludeSelected()

        vm.messageShown()

        assertNull(vm.state.value.message)
    }

    // ---- General kind: photos outside the camera folder, matched by how they look ----

    /** WhatsApp photos 31 and 32 look alike, 33 and 34 look alike, 35 looks like nothing else. */
    private val general = listOf(
        photo(31, "WhatsApp/Media/WhatsApp Images/", takenMillis = 3_100).copy(sizeBytes = 100),
        photo(32, "WhatsApp/Media/WhatsApp Images/", takenMillis = 3_200).copy(sizeBytes = 500),
        photo(33, "WhatsApp/Media/WhatsApp Images/", takenMillis = 3_300).copy(sizeBytes = 400),
        photo(34, "WhatsApp/Media/WhatsApp Images/", takenMillis = 3_400).copy(sizeBytes = 90),
        photo(35, "WhatsApp/Media/WhatsApp Images/", takenMillis = 3_500).copy(sizeBytes = 50),
    )

    private fun look(a: Int, b: Int = 0) = PerceptualHash(
        0x5555555555555555L xor ((1L shl a) - 1),
        0x5555555555555555L xor ((1L shl b) - 1),
        0x5555555555555555L,
        0x5555555555555555L,
    )

    private val looks = mapOf(31L to look(0), 32L to look(2), 33L to look(0, 40), 34L to look(2, 40), 35L to look(60, 60))
    // The sharpest of each pair is the smaller file, to show that for lookalikes the score does not decide.
    private val generalScores = mapOf(31L to 50.0, 32L to 5.0, 33L to 4.0, 34L to 40.0, 35L to 9.0)

    private fun generalViewModel(analysis: FakeAnalysis): SimilarViewModel {
        val source = FakeMediaSource(general.reversed() + gallery) // the camera's burst photos are in the gallery too
        return SimilarViewModel(
            repository = MediaRepositoryImpl(source, dao, clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
            photos = analysis,
            kind = SimilarKind.General,
            zone = { ZoneOffset.UTC },
            computation = Dispatchers.Unconfined,
        )
    }

    @Test
    fun `general kind waits for the user before analysing, when photos are still to analyse`() {
        val analysis = FakeAnalysis(generalScores, looks)
        val vm = generalViewModel(analysis)

        // 5 candidates (the camera's photos are not counted), none analysed, waiting for the user
        assertEquals(SimilarPhase.Hashing(done = 0, total = 5, started = false), vm.state.value.phase)
        assertTrue(analysis.hashedBlocks.isEmpty())
    }

    @Test
    fun `after the user accepts, the photos are analysed and the groups listed, newest first`() {
        val analysis = FakeAnalysis(generalScores, looks)
        val vm = generalViewModel(analysis)

        vm.startAnalysis()

        assertEquals(SimilarPhase.Ready, vm.state.value.phase)
        assertEquals(listOf(listOf(33L, 34L), listOf(31L, 32L)), vm.groupIds())
        assertEquals(listOf(listOf(31L, 32L, 33L, 34L, 35L)), analysis.hashedBlocks.map { it.sorted() })
    }

    @Test
    fun `progress is shown while the photos are analysed`() {
        val hashGate = CompletableDeferred<Unit>()
        val vm = generalViewModel(FakeAnalysis(generalScores, looks, hashGate = hashGate))

        vm.startAnalysis()

        assertEquals(SimilarPhase.Hashing(done = 0, total = 5, started = true), vm.state.value.phase)

        hashGate.complete(Unit)

        assertEquals(SimilarPhase.Ready, vm.state.value.phase)
        assertEquals(2, vm.state.value.groups.size)
    }

    @Test
    fun `with every photo already analysed there is no warning and no work`() {
        val analysis = FakeAnalysis(generalScores, looks, cached = looks.keys)
        val vm = generalViewModel(analysis)

        assertEquals(SimilarPhase.Ready, vm.state.value.phase)
        assertEquals(2, vm.state.value.groups.size)
        assertTrue(analysis.hashedBlocks.isEmpty())
    }

    @Test
    fun `when some photos were analysed before, only the rest is analysed`() {
        val analysis = FakeAnalysis(generalScores, looks, cached = setOf(31L, 32L))
        val vm = generalViewModel(analysis)

        assertEquals(SimilarPhase.Hashing(done = 2, total = 5, started = false), vm.state.value.phase)

        vm.startAnalysis()

        assertEquals(listOf(listOf(33L, 34L, 35L)), analysis.hashedBlocks.map { it.sorted() })
        assertEquals(2, vm.state.value.groups.size)
    }

    @Test
    fun `general groups suggest the biggest copy, not the sharpest, tick nothing, and Selecionar ticks all the others`() {
        val vm = generalViewModel(FakeAnalysis(generalScores, looks))
        vm.startAnalysis()

        assertTrue(vm.state.value.selected.isEmpty())
        assertEquals(setOf(32L, 33L), vm.state.value.best.values.toSet()) // the bigger file of each pair
        assertFalse(vm.state.value.analyzing) // no sharpness to wait for

        vm.toggleGroup(vm.groupKey(0)) // the newer pair, 33 and 34: 33 is the best
        vm.toggleGroup(vm.groupKey(1))

        assertEquals(setOf(34L, 31L), vm.state.value.selected)
    }

    @Test
    fun `excluding general photos trashes them like the camera's`() {
        val vm = generalViewModel(FakeAnalysis(generalScores, looks))
        vm.startAnalysis()
        vm.toggleGroup(vm.groupKey(1))

        vm.excludeSelected()

        assertEquals(setOf(31L), dao.rows.keys) // 32 is the bigger file of its pair
        assertEquals(Decision.TRASH, dao.rows[31L]?.decision)
        assertEquals(listOf(listOf(33L, 34L)), vm.groupIds()) // the pair left with one photo is gone
        vm.undoLast()
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `the camera kind never asks for the wait`() {
        val vm = viewModel()

        assertEquals(SimilarPhase.Ready, vm.state.value.phase) // straight to the groups, no Hashing phase
    }

    @Test
    fun `select all ticks every photo but the best of every group, and again unticks them`() {
        val vm = viewModel()

        vm.toggleAll()
        assertEquals(setOf(11L, 2L, 3L), vm.state.value.selected)
        assertEquals(setOf(11L, 2L, 3L), vm.state.value.allMarkable)

        vm.toggleAll()
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `select all leaves out the kept photos and keeps what the user ticked by hand`() {
        decided(3, Decision.KEEP)
        val vm = viewModel()
        vm.toggle(1) // the best of its burst, ticked by hand

        vm.toggleAll()

        assertEquals(setOf(1L, 2L, 11L), vm.state.value.selected)
        vm.toggleAll() // unticks only what it ticks; the hand-ticked best stays
        assertEquals(setOf(1L), vm.state.value.selected)
    }

    @Test
    fun `select all does nothing before any burst has been analysed`() {
        val vm = viewModel(FakeAnalysis(scores, gate = CompletableDeferred()))

        vm.toggleAll()

        assertTrue(vm.state.value.markable.isEmpty())
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `select all covers the general groups too, and excluding sends them all to the trash`() {
        val vm = generalViewModel(FakeAnalysis(generalScores, looks))
        vm.startAnalysis()

        vm.toggleAll()
        vm.excludeSelected()

        assertEquals(setOf(31L, 34L), dao.rows.keys) // 32 and 33 are the bigger files
        assertTrue(vm.state.value.groups.isEmpty())
    }

    @Test
    fun `each group exposes the photos its own Selecionar ticks, the kept ones left out`() {
        decided(3, Decision.KEEP)
        val vm = viewModel()

        assertEquals(mapOf(vm.groupKey(0) to setOf(11L), vm.groupKey(1) to setOf(2L)), vm.state.value.markable)
    }

    @Test
    fun `a group whose best photo is not known yet exposes nothing to tick`() {
        val vm = viewModel(FakeAnalysis(scores, gate = CompletableDeferred()))

        assertTrue(vm.state.value.markable.isEmpty())
    }

    @Test
    fun `a group keeps its key after its first photo goes to the trash`() {
        val vm = viewModel()
        val key = vm.groupKey(1) // photos 1, 2, 3

        vm.toggle(1)
        vm.excludeGroup(key)

        assertEquals(listOf(2L, 3L), vm.state.value.groups.first { it.key == key }.items.map { it.id })
    }
}
