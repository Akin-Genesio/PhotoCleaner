package dev.photocleaner.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

// Never enable destructive migration here: it would silently erase the user's review progress.
// Version 2 adds media_decision.mediaType (default 'IMAGE'); Room derives the migration from the
// exported schemas in app/schemas, so keep those files in git.
@Database(
    entities = [DecisionEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun decisionDao(): DecisionDao
}
