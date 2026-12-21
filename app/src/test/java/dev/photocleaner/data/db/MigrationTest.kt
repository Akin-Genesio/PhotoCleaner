// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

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

    @Test
    fun `version 3 rows are untouched by version 4, which only adds the hash table`() {
        helper.createDatabase(DB_NAME, 3).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'KEEP', 100, 1000, 'Camera', 5000, 'IMAGE')")
            execSQL("INSERT INTO photo_score VALUES (1, 12.5, 99)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 4, true)

        migrated.query("SELECT decision FROM media_decision WHERE mediaId = 1").use { c ->
            c.moveToFirst()
            assertEquals("KEEP", c.getString(0))
        }
        migrated.query("SELECT sharpness FROM photo_score WHERE mediaId = 1").use { c ->
            c.moveToFirst()
            assertEquals(12.5, c.getDouble(0), 0.0)
        }
        migrated.execSQL("INSERT INTO photo_hash VALUES (7, 1, 2, 3, 4, 99)")
        migrated.query("SELECT h0, h1, h2, h3 FROM photo_hash WHERE mediaId = 7").use { c ->
            c.moveToFirst()
            assertEquals(listOf(1L, 2L, 3L, 4L), listOf(c.getLong(0), c.getLong(1), c.getLong(2), c.getLong(3)))
        }
    }

    @Test
    fun `a database from version 1 reaches version 4 in one go`() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'TRASH', 100, 1000, 'Camera', 5000)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 4, true)

        migrated.query("SELECT decision, mediaType FROM media_decision").use { c ->
            c.moveToFirst()
            assertEquals("TRASH", c.getString(0))
            assertEquals("IMAGE", c.getString(1))
        }
    }

    @Test
    fun `version 4 rows are untouched by version 6, which only adds the album tables`() {
        helper.createDatabase(DB_NAME, 4).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'KEEP', 100, 1000, 'Camera', 5000, 'IMAGE')")
            execSQL("INSERT INTO photo_hash VALUES (1, 1, 2, 3, 4, 99)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 6, true, MIGRATION_4_6)

        migrated.query("SELECT decision FROM media_decision WHERE mediaId = 1").use { c ->
            c.moveToFirst()
            assertEquals("KEEP", c.getString(0))
        }
        migrated.query("SELECT h0 FROM photo_hash WHERE mediaId = 1").use { c ->
            c.moveToFirst()
            assertEquals(1L, c.getLong(0))
        }
        migrated.execSQL("INSERT INTO album VALUES ('viagem', 'Viagem', 7)")
        migrated.execSQL("INSERT INTO album_item VALUES ('viagem', 7)")
        migrated.execSQL("INSERT INTO album_item VALUES ('viagem', 8)")
        migrated.query("SELECT name, coverId FROM album WHERE albumKey = 'viagem'").use { c ->
            c.moveToFirst()
            assertEquals("Viagem", c.getString(0))
            assertEquals(7L, c.getLong(1))
        }
        migrated.query("SELECT COUNT(*) FROM album_item WHERE albumKey = 'viagem'").use { c ->
            c.moveToFirst()
            assertEquals(2, c.getInt(0))
        }
    }

    @Test
    fun `a database from version 1 reaches version 6 in one go`() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'TRASH', 100, 1000, 'Camera', 5000)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 6, true, MIGRATION_4_6)

        migrated.query("SELECT decision FROM media_decision").use { c ->
            c.moveToFirst()
            assertEquals("TRASH", c.getString(0))
        }
    }

    @Test
    fun `the phone that had the first draft of albums, version 5, loses only its draft tables`() {
        helper.createDatabase(DB_NAME, 4).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'KEEP', 100, 1000, 'Camera', 5000, 'IMAGE')")
            // What the dropped draft left behind, as it would be on that phone at version 5.
            execSQL("CREATE TABLE album_origin (mediaId INTEGER NOT NULL, originalRelativePath TEXT NOT NULL, PRIMARY KEY(mediaId))")
            execSQL("CREATE TABLE album_cover (albumKey TEXT NOT NULL, mediaId INTEGER NOT NULL, PRIMARY KEY(albumKey))")
            execSQL("INSERT INTO album_origin VALUES (7, 'WhatsApp/Media/WhatsApp Images/')")
            execSQL("PRAGMA user_version = 5")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 6, true, MIGRATION_5_6)

        migrated.query("SELECT decision FROM media_decision WHERE mediaId = 1").use { c ->
            c.moveToFirst()
            assertEquals("KEEP", c.getString(0)) // the review progress is untouched
        }
        migrated.query("SELECT COUNT(*) FROM sqlite_master WHERE name IN ('album_origin', 'album_cover')").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
        }
        migrated.execSQL("INSERT INTO album VALUES ('viagem', 'Viagem', NULL)")
    }

    @Test
    fun `version 6 rows are untouched by version 7, which only adds the vault table`() {
        helper.createDatabase(DB_NAME, 6).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'KEEP', 100, 1000, 'Camera', 5000, 'IMAGE')")
            execSQL("INSERT INTO album VALUES ('viagem', 'Viagem', NULL)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 7, true)

        migrated.query("SELECT decision FROM media_decision WHERE mediaId = 1").use { c ->
            c.moveToFirst()
            assertEquals("KEEP", c.getString(0))
        }
        migrated.query("SELECT COUNT(*) FROM album").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
        }
        migrated.execSQL(
            "INSERT INTO vault_item VALUES ('u', 5, 'IMAGE', 'a.jpg', 'image/jpeg', 10, 1, 1, 1, 0, NULL, 1, 'abc', 1)",
        )
    }

    @Test
    fun `version 7 rows are untouched by version 8, which only adds the non-photo table`() {
        helper.createDatabase(DB_NAME, 7).apply {
            execSQL("INSERT INTO media_decision VALUES (1, 'KEEP', 100, 1000, 'Camera', 5000, 'IMAGE')")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, 8, true)

        migrated.query("SELECT decision FROM media_decision WHERE mediaId = 1").use { c ->
            c.moveToFirst()
            assertEquals("KEEP", c.getString(0))
        }
        migrated.execSQL("INSERT INTO non_photo VALUES (5, 0.8, 'TEXT', 1)")
        migrated.execSQL("INSERT INTO non_photo VALUES (6, 0.1, NULL, 1)")
        migrated.query("SELECT COUNT(*) FROM non_photo").use { c ->
            c.moveToFirst()
            assertEquals(2, c.getInt(0))
        }
    }

    private companion object {
        const val DB_NAME = "migration-test"
    }
}
