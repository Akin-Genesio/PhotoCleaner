// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/** Which end of the gallery a review or a grid starts from. */
enum class SortOrder {
    NewestFirst,
    OldestFirst,
    ;

    val other: SortOrder get() = if (this == NewestFirst) OldestFirst else NewestFirst
}

/** [this] (given newest first, as the gallery returns it) in the wanted [order]. */
fun <T> List<T>.inOrder(order: SortOrder): List<T> = if (order == SortOrder.OldestFirst) asReversed() else this
