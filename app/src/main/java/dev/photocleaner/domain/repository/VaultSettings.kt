// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

/** What the app remembers about the vault. */
interface VaultSettings {
    /** True once the user has read what the vault does and does not protect, so it is not shown again. */
    var noticeAccepted: Boolean
}
