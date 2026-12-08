package dev.photocleaner.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The upgrade from the database that shipped before videos (version 1) to the one with `mediaType`
 * (version 2). A user's review progress lives in this table: losing it would mean reviewing again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun `version 1 rows keep their data and become photos`() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'KEEP', 100, 1000, 'Camera', 5000)")
            execSQL("INSERT INTO media_decision VALUES (2, 'TRASH', 250, 2000, NULL, 5001)")
            execSQL("INSERT INTO media_decision VALUES (3, 'DELETED', 400, 3000, 'WhatsApp Images', 5002)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 2, true)

        migrated.query(
            "SELECT mediaId, decision, sizeBytes, dateTakenMillis, bucketName, decidedAt, mediaType FROM media_decision ORDER BY mediaId",
        ).use { c ->
            val rows = buildList {
                while (c.moveToNext()) {
                    add(listOf(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getString(4), c.getLong(5), c.getString(6)))
                }
            }
            assertEquals(
                listOf(
                    listOf(1L, "KEEP", 100L, 1000L, "Camera", 5000L, "IMAGE"),
                    listOf(2L, "TRASH", 250L, 2000L, null, 5001L, "IMAGE"),
                    listOf(3L, "DELETED", 400L, 3000L, "WhatsApp Images", 5002L, "IMAGE"),
                ),
                rows,
            )
        }
    }

    @Test
    fun `an empty version 1 database upgrades too`() {
        helper.createDatabase(DB_NAME, 1).close()

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 2, true)

        migrated.query("SELECT COUNT(*) FROM media_decision").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
        }
    }

    @Test
    fun `version 2 rows are untouched by version 3, which only adds the score table`() {
        helper.createDatabase(DB_NAME, 2).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'KEEP', 100, 1000, 'Camera', 5000, 'IMAGE')")
            execSQL("INSERT INTO media_decision VALUES (2, 'TRASH', 250, 2000, NULL, 5001, 'VIDEO')")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 3, true)

        migrated.query("SELECT mediaId, decision, sizeBytes, dateTakenMillis, bucketName, decidedAt, mediaType FROM media_decision ORDER BY mediaId").use { c ->
            val rows = buildList {
                while (c.moveToNext()) add(listOf(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getString(4), c.getLong(5), c.getString(6)))
            }
            assertEquals(
                listOf(
                    listOf(1L, "KEEP", 100L, 1000L, "Camera", 5000L, "IMAGE"),
                    listOf(2L, "TRASH", 250L, 2000L, null, 5001L, "VIDEO"),
                ),
                rows,
            )
        }
        migrated.execSQL("INSERT INTO photo_score VALUES (7, 12.5, 99)")
        migrated.query("SELECT sharpness FROM photo_score WHERE mediaId = 7").use { c ->
            c.moveToFirst()
            assertEquals(12.5, c.getDouble(0), 0.0)
        }
    }

    @Test
    fun `a database from version 1 reaches version 3 in one go`() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'KEEP', 100, 1000, 'Camera', 5000)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 3, true)

        migrated.query("SELECT mediaType FROM media_decision").use { c ->
            c.moveToFirst()
            assertEquals("IMAGE", c.getString(0))
        }
    }

    private companion object {
        const val DB_NAME = "migration-test"
    }
}
