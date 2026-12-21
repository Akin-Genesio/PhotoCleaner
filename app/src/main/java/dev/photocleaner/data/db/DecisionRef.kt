// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import dev.photocleaner.domain.model.Decision

/** Just the id and decision of a row: enough to mark items in a grid without loading every column. */
data class DecisionRef(val mediaId: Long, val decision: Decision)
