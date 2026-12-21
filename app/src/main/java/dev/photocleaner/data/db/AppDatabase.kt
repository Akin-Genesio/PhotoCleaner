// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

// Never enable destructive migration here: it would silently erase the user's review progress.
// Version 2 adds media_decision.mediaType (default 'IMAGE'); version 3 adds the photo_score table;
// version 4 adds the photo_hash table; version 6 adds the album and album_item tables (a first draft of albums used version 5 on one
// phone; see Migrations.kt); version 7 adds the vault_item table; version 8 adds the non_photo table.
// Room derives the migrations from the exported schemas in app/schemas, so keep those files in git.
@Database(
    entities = [DecisionEntity::class, PhotoScoreEntity::class, PhotoHashEntity::class, AlbumEntity::class, AlbumItemEntity::class, VaultItemEntity::class, NonPhotoEntity::class],
    version = 8,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun decisionDao(): DecisionDao
    abstract fun photoScoreDao(): PhotoScoreDao
    abstract fun photoHashDao(): PhotoHashDao
    abstract fun albumDao(): AlbumDao
    abstract fun vaultDao(): VaultDao
    abstract fun nonPhotoDao(): NonPhotoDao
}
