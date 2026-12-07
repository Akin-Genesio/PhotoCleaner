package dev.photocleaner.debug

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Release builds ship no test tools: this is deliberately empty. The debug build has the real one. */
@Composable
@Suppress("UNUSED_PARAMETER")
fun DebugTools(modifier: Modifier = Modifier) = Unit
