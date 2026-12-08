package dev.photocleaner.domain.model

/** What an item's decision was before a bulk change, so the change can be undone. [decision] is null when there was none. */
data class PreviousDecision(val item: MediaItem, val decision: Decision?)
