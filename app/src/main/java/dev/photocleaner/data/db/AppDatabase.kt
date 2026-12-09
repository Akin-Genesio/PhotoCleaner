package dev.photocleaner.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

// Never enable destructive migration here: it would silently erase the user's review progress.
// Version 2 adds media_decision.mediaType (default 'IMAGE'); version 3 adds the photo_score table;
// version 4 adds the photo_hash table.
// Room derives the migrations from the exported schemas in app/schemas, so keep those files in git.
@Database(
    entities = [DecisionEntity::class, PhotoScoreEntity::class, PhotoHashEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun decisionDao(): DecisionDao
    abstract fun photoScoreDao(): PhotoScoreDao
    abstract fun photoHashDao(): PhotoHashDao
}
