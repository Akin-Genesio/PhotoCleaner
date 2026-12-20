package dev.photocleaner.feature.review

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.photocleaner.R
import dev.photocleaner.domain.model.Celebration
import dev.photocleaner.domain.model.ReviewerLevel
import dev.photocleaner.platform.openPlayStorePage
import dev.photocleaner.ui.common.Fmt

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

/** A congratulation for a milestone, a finished month or a finished gallery, with the count of items and the level, and the ask for a Play Store rating. */
@Composable
fun CelebrationDialog(celebration: Celebration, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val items = Fmt.number(celebration.items)
    val headline = when (celebration) {
        is Celebration.Milestone -> pluralStringResource(R.plurals.celebration_reviewed, celebration.items, items)
        is Celebration.MonthDone -> pluralStringResource(R.plurals.celebration_month, celebration.items, items, Fmt.monthYear(celebration.month))
        is Celebration.AllDone -> pluralStringResource(R.plurals.celebration_all, celebration.items, items)
    }
    val level = stringResource(R.string.reviewer_level_line, reviewerLevelName(celebration.level))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.celebration_title)) },
        text = { Text(listOf(headline, level, stringResource(R.string.celebration_thanks)).joinToString("\n\n")) },
        confirmButton = {
            TextButton(onClick = {
                openPlayStorePage(context)
                onDismiss()
            }) { Text(stringResource(R.string.celebration_rate)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.celebration_close)) } },
    )
}
