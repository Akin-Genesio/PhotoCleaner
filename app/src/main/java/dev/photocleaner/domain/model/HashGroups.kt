// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/**
 * How many of the 256 bits of two hashes may differ for the pictures to count as similar (about 11%). The one
 * number to turn to make the groups stricter (lower) or wider (higher). Chosen from a review of a 15% sample of
 * the groups found on a real gallery: up to 28 bits no group was plainly wrong (a few were the same layout with
 * other content), and the first clear error appeared at 29.
 */
const val HASH_MAX_DISTANCE = 28

/**
 * The photos "general" similar photos look at: every photo [isCameraShot] does not cover (WhatsApp, Instagram,
 * screenshots, downloads...), whose dates say nothing so only their looks do, except what is in the trash.
 * The one place that decides it: the screen, the home count and the grouping all start from here.
 */
fun generalCandidates(items: List<MediaItem>, decisions: Map<Long, Decision>): List<MediaItem> =
    items.filter { it.type == MediaType.IMAGE && !isCameraShot(it) && decisions[it.id] != Decision.TRASH }

/**
 * What the home needs about the general similar photos, from the [hashes] already worked out. Looks can only be
 * compared once every candidate has a hash, so until then there are no groups to count.
 */
fun generalSimilarStat(items: List<MediaItem>, decisions: Map<Long, Decision>, hashes: Map<Long, PerceptualHash>): GeneralSimilarStat {
    val candidates = generalCandidates(items, decisions)
    val groups = if (hashes.size >= candidates.size) findSimilarByHash(items, hashes, decisions).stat() else SimilarStat(0, 0)
    return GeneralSimilarStat(candidates = candidates.size, analyzed = hashes.size, groups = groups)
}

/**
 * Finds similar photos outside the camera folder by how they look: photos whose hashes are within
 * [maxDistance] bits of each other, chained, are one group. Videos, photos in the trash and photos whose
 * hash is not [PerceptualHash.usable] (or is unknown) are left out; photos already kept stay, so they can be
 * compared with the rest. A chain longer than [maxGroupSize] is split again with a stricter distance until its
 * parts fit (and by date if even identical hashes are too many). Groups hold their photos oldest first and the
 * newest group comes first, like [findSimilarGroups].
 */
fun findSimilarByHash(
    items: List<MediaItem>,
    hashes: Map<Long, PerceptualHash>,
    decisions: Map<Long, Decision>,
    maxDistance: Int = HASH_MAX_DISTANCE,
    maxGroupSize: Int = SIMILAR_MAX_GROUP,
): List<SimilarGroup> {
    val candidates = generalCandidates(items, decisions)
        .filter { hashes[it.id]?.usable == true }
        .sortedWith(compareBy<MediaItem>({ it.dateTakenMillis }, { it.id }))
    return splitToFit(candidates, hashes, maxDistance, maxGroupSize)
        .filter { it.size >= 2 }
        .map { SimilarGroup(it) }
        .sortedWith(compareByDescending<SimilarGroup> { it.items.first().dateTakenMillis }.thenByDescending { it.key })
}

/** Chains of [members] whose hashes are within [distance], each as long as the one that [members] came in. */
private fun splitToFit(
    members: List<MediaItem>,
    hashes: Map<Long, PerceptualHash>,
    distance: Int,
    maxSize: Int,
): List<List<MediaItem>> {
    val chains = chains(members, hashes, distance)
    return chains.flatMap { chain ->
        when {
            chain.size <= maxSize -> listOf(chain)
            distance <= 0 -> chain.chunked(maxSize) // identical hashes and still too many
            else -> splitToFit(chain, hashes, distance * 2 / 3, maxSize)
        }
    }
}

/** Connected sets of [members]: two photos are linked when their hashes are within [distance] bits. Order is kept. */
private fun chains(members: List<MediaItem>, hashes: Map<Long, PerceptualHash>, distance: Int): List<List<MediaItem>> {
    val hash = Array(members.size) { hashes.getValue(members[it].id) }
    val parent = IntArray(members.size) { it }
    fun root(start: Int): Int {
        var i = start
        while (parent[i] != i) {
            parent[i] = parent[parent[i]]
            i = parent[i]
        }
        return i
    }
    for (i in members.indices) {
        for (j in i + 1 until members.size) {
            if (hash[i].isWithin(hash[j], distance)) {
                val a = root(i)
                val b = root(j)
                if (a != b) parent[maxOf(a, b)] = minOf(a, b)
            }
        }
    }
    val byRoot = LinkedHashMap<Int, MutableList<MediaItem>>()
    for (i in members.indices) byRoot.getOrPut(root(i)) { ArrayList() }.add(members[i])
    return byRoot.values.toList()
}
