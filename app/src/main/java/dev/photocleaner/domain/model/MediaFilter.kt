// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * Photo groups the phone already creates, recognised by folder and album name.
 * The declaration order is the order of the buttons on the home screen.
 */
enum class Category {
    Camera,
    WhatsApp,
    Instagram,
    Screenshots,
    Downloads,

    /** Every video, whatever its folder. The only category decided by the kind of media, not by the folder. */
    Videos,
    ;

    fun matches(item: MediaItem): Boolean = this in categoriesOf(item)
}

/**
 * Every category a photo belongs to; a photo can be in more than one. Matching ignores case and looks
 * at the folder (`RELATIVE_PATH`) and the album name. Parsing happens once per photo, which matters
 * because the home screen classifies the whole gallery.
 *
 * - Camera: `DCIM/Camera/` (the phone also has `dcim/Camera/`), but not `DCIM/OpenCamera/`.
 * - WhatsApp: any folder or album with "whatsapp": the new `Android/media/com.whatsapp/...` location,
 *   the old `WhatsApp/Media/...` one, and `Pictures/WhatsApp`. Images sent as documents count too.
 * - Instagram: any folder or album with "instagram".
 * - Screenshots: a folder named exactly "Screenshots" (`DCIM/Screenshots/`, `Pictures/Screenshots/`).
 * - Downloads: the first folder is `Download` or `Downloads`.
 * - Videos: the item is a video, in any folder. A WhatsApp video is therefore in WhatsApp and in Videos.
 */
fun categoriesOf(item: MediaItem): Set<Category> {
    val path = item.relativePath.orEmpty().lowercase()
    val album = item.bucketName.orEmpty().lowercase()
    val segments = path.split('/').filter { it.isNotEmpty() }
    // Without a folder, the album name is all there is to go by.
    val onlyAlbum = segments.isEmpty()

    return buildSet {
        if ((segments.getOrNull(0) == "dcim" && segments.getOrNull(1) == "camera") || (onlyAlbum && album == "camera")) {
            add(Category.Camera)
        }
        if ("whatsapp" in path || "whatsapp" in album) add(Category.WhatsApp)
        if ("instagram" in path || "instagram" in album) add(Category.Instagram)
        if ("screenshots" in segments || album == "screenshots") add(Category.Screenshots)
        val first = segments.getOrNull(0)
        if (first == "download" || first == "downloads" || (onlyAlbum && (album == "download" || album == "downloads"))) {
            add(Category.Downloads)
        }
        if (item.type == MediaType.VIDEO) add(Category.Videos)
    }
}

/** Month a photo belongs to, in the given time zone (the phone's own, in the app). */
fun MediaItem.yearMonth(zone: ZoneId): YearMonth =
    YearMonth.from(Instant.ofEpochMilli(dateTakenMillis).atZone(zone))

/** What the user chose to review on the home screen. */
sealed interface MediaFilter {
    data object All : MediaFilter
    data class InCategory(val category: Category) : MediaFilter
    data class Month(val month: YearMonth) : MediaFilter

    /** Everything the system marks as a favourite, wherever the file is: it gathers, it does not hold anything. */
    data object Favorites : MediaFilter

    /** The items put in the album called [name]. An album lists items without moving them, so it is a view like [Favorites]. */
    data class InAlbum(val name: String) : MediaFilter

    /**
     * @param favorites the ids marked as favourites, which only [Favorites] looks at.
     * @param albumMembers the ids in the album [InAlbum] names, which only it looks at.
     */
    fun matches(item: MediaItem, zone: ZoneId, favorites: Set<Long> = emptySet(), albumMembers: Set<Long> = emptySet()): Boolean = when (this) {
        All -> true
        is InCategory -> category.matches(item)
        is Month -> item.yearMonth(zone) == month
        Favorites -> item.id in favorites
        is InAlbum -> item.id in albumMembers
    }
}

/**
 * The ids that make up this choice when it is a list the app keeps (Favoritas, an album), or null when the choice
 * is decided by the item itself. An album is found by name, ignoring case.
 */
fun MediaFilter.membersOf(favorites: Set<Long>, albums: List<AlbumRecord>): Set<Long>? = when (this) {
    MediaFilter.Favorites -> favorites
    is MediaFilter.InAlbum -> albums.firstOrNull { it.name.equals(name, ignoreCase = true) }?.members.orEmpty()
    else -> null
}
