// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Like `launch`, but a failure goes to [onError] instead of crashing, and cancellation is never
 * swallowed (the one detail every hand-written try/catch around a coroutine must remember).
 */
inline fun CoroutineScope.launchCatching(
    crossinline onError: (Exception) -> Unit,
    crossinline block: suspend () -> Unit,
): Job = launch {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError(e)
    }
}
