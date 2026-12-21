// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

// AGP 9+ has built-in Kotlin support, so the `org.jetbrains.kotlin.android`
// plugin must NOT be applied. Only the Compose compiler plugin is needed.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
