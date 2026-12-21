// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.debug

import android.content.Context
import android.database.sqlite.SQLiteDatabase

/** Runs [block] on the app's own database file and returns its message; any failure becomes "Falhou: ...". */
internal fun withAppDatabase(context: Context, block: (SQLiteDatabase) -> String): String = try {
    SQLiteDatabase.openDatabase(context.getDatabasePath("photocleaner.db").path, null, SQLiteDatabase.OPEN_READWRITE).use(block)
} catch (e: Exception) {
    "Falhou: ${e.message}"
}
