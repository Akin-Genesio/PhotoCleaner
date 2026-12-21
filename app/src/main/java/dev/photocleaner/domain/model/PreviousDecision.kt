// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/** What an item's decision was before a bulk change, so the change can be undone. [decision] is null when there was none. */
data class PreviousDecision(val item: MediaItem, val decision: Decision?)
