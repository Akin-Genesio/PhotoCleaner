package dev.photocleaner.domain.repository

/** What the app remembers about asking the user for the media-management access. */
interface MediaAccessSettings {
    /** True once the user has answered the app's explanation, either way, so it is not shown again. */
    var promptAnswered: Boolean
}
