// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

/** What the app remembers about asking the user for the media-management access. */
interface MediaAccessSettings {
    /** True once the user has answered the app's explanation, either way, so it is not shown again. */
    var promptAnswered: Boolean

    /**
     * True once the app has shown the system's photo permission dialog. Android reports "cannot ask again" the same way
     * before the first request and after the last allowed denial, so only this memory tells the two apart.
     */
    var permissionAsked: Boolean
}
