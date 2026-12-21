// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.architecture

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Keeps the layers honest by reading the source files' imports. Dependencies point inwards:
 * `feature` and `data` depend on `domain`; `domain` depends on nothing Android and on no other layer.
 */
class ArchitectureTest {

    private val root = File("src/main/java/dev/photocleaner")

    private fun importsOf(layer: String): List<Pair<File, String>> {
        val dir = File(root, layer)
        assertTrue("source folder not found: ${dir.absolutePath}", dir.isDirectory)
        return dir.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().filter { it.startsWith("import ") }.map { file to it.removePrefix("import ").trim() }
        }.toList()
    }

    private fun assertNoImports(layer: String, forbidden: List<String>) {
        val violations = importsOf(layer)
            .filter { (_, import) -> forbidden.any { import.startsWith(it) } }
            .map { (file, import) -> "${file.relativeTo(root)} imports $import" }
        assertTrue("`$layer` breaks the layering:\n" + violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun `domain is plain Kotlin and knows no other layer`() {
        assertNoImports(
            "domain",
            listOf(
                "android.", "androidx.", "coil3.",
                "dev.photocleaner.data", "dev.photocleaner.feature", "dev.photocleaner.ui",
                "dev.photocleaner.platform", "dev.photocleaner.navigation", "dev.photocleaner.debug",
            ),
        )
    }

    @Test
    fun `features reach the gallery and the database only through the domain`() {
        assertNoImports("feature", listOf("dev.photocleaner.data"))
    }

    @Test
    fun `features do not reach for the application class, the composition root builds their ViewModels`() {
        assertNoImports("feature", listOf("dev.photocleaner.PhotoCleanerApp", "dev.photocleaner.AppContainer"))
    }

    @Test
    fun `data does not depend on the screens`() {
        assertNoImports("data", listOf("dev.photocleaner.feature", "dev.photocleaner.ui", "dev.photocleaner.navigation"))
    }

    @Test
    fun `shared ui does not depend on features`() {
        assertNoImports("ui", listOf("dev.photocleaner.feature", "dev.photocleaner.data"))
    }
}
