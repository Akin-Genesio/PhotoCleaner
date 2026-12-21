// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.photocleaner.R
import dev.photocleaner.domain.model.ReviewerLevel

/** The name of a reviewer level, as shown on the home screen and in the congratulations. */
@Composable
fun reviewerLevelName(level: ReviewerLevel): String = stringResource(
    when (level) {
        ReviewerLevel.Beginner -> R.string.reviewer_level_beginner
        ReviewerLevel.Intermediate -> R.string.reviewer_level_intermediate
        ReviewerLevel.Advanced -> R.string.reviewer_level_advanced
        ReviewerLevel.Master -> R.string.reviewer_level_master
    },
)
