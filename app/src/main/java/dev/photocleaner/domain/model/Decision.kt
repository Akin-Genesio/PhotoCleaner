// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

enum class Decision {
    KEEP,

    /** Marked for deletion; the photo is still on the phone and sits in the app's trash. */
    TRASH,

    /**
     * Deleted for good, after the user confirmed it in the system dialog. The row stays only so the
     * size can be added to "space freed": the photo itself no longer exists.
     */
    DELETED,
}
