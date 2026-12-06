package dev.photocleaner.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

// Never enable destructive migration here: it would silently erase the user's review progress.
@Database(entities = [DecisionEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun decisionDao(): DecisionDao
}
