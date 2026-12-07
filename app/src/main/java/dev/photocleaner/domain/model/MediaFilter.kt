package dev.photocleaner.domain.model

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * Photo groups the phone already creates, recognised by folder and album name.
 * The declaration order is the order of the buttons on the home screen.
 */
enum class Category(val routeId: String) {
    Camera("camera"),
    WhatsApp("whatsapp"),
    Instagram("instagram"),
    Screenshots("screenshots"),
    Downloads("downloads"),

    /** Every video, whatever its folder. The only category decided by the kind of media, not by the folder. */
    Videos("videos"),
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

    fun matches(item: MediaItem, zone: ZoneId): Boolean = when (this) {
        All -> true
        is InCategory -> category.matches(item)
        is Month -> item.yearMonth(zone) == month
    }

    /** Text that travels in the navigation route: `all`, `cat-whatsapp` or `month-2024-03`. */
    fun toRouteArg(): String = when (this) {
        All -> "all"
        is InCategory -> "cat-${category.routeId}"
        is Month -> "month-$month"
    }

    companion object {
        /** Anything unrecognised falls back to [All] instead of crashing on a stale or hand-typed route. */
        fun fromRouteArg(arg: String?): MediaFilter = when {
            arg == null -> All
            arg.startsWith("cat-") -> Category.entries
                .firstOrNull { it.routeId == arg.removePrefix("cat-") }
                ?.let(::InCategory) ?: All
            arg.startsWith("month-") -> runCatching { YearMonth.parse(arg.removePrefix("month-")) }
                .getOrNull()?.let(::Month) ?: All
            else -> All
        }
    }
}
