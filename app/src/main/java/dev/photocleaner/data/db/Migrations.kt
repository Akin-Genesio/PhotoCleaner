// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private fun createAlbumTables(db: SupportSQLiteDatabase) {
    db.execSQL("CREATE TABLE IF NOT EXISTS `album` (`albumKey` TEXT NOT NULL, `name` TEXT NOT NULL, `coverId` INTEGER, PRIMARY KEY(`albumKey`))")
    db.execSQL("CREATE TABLE IF NOT EXISTS `album_item` (`albumKey` TEXT NOT NULL, `mediaId` INTEGER NOT NULL, PRIMARY KEY(`albumKey`, `mediaId`))")
}

/** Adds the album tables to a version 4 database, which is every database but one phone's (see [MIGRATION_5_6]). */
val MIGRATION_4_6 = object : Migration(4, 6) {
    override fun migrate(db: SupportSQLiteDatabase) = createAlbumTables(db)
}

/**
 * A first draft of albums, which moved files into folders, used version 5 with the tables album_origin and
 * album_cover on one development phone and was dropped before release. They hold nothing worth keeping, so they
 * go, and the album tables of version 6 take their place.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `album_origin`")
        db.execSQL("DROP TABLE IF EXISTS `album_cover`")
        createAlbumTables(db)
    }
}
