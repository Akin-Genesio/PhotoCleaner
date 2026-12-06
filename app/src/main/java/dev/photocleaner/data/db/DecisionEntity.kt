package dev.photocleaner.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.photocleaner.model.Decision

/**
 * One reviewed photo. [mediaId] is the MediaStore `_ID`, which is specific to this device:
 * keep this table out of backups (see `allowBackup` in the manifest).
 *
 * Size, date and album are copied at decision time because the trash screen and the "space freed"
 * counter still need them after the file has been deleted from the gallery.
 */
@Entity(tableName = "media_decision")
data class DecisionEntity(
    @PrimaryKey val mediaId: Long,
    val decision: Decision,
    val sizeBytes: Long,
    val dateTakenMillis: Long,
    val bucketName: String?,
    val decidedAt: Long,
)
