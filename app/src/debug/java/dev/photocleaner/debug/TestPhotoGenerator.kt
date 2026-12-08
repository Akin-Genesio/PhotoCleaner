package dev.photocleaner.debug

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.provider.MediaStore
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val TEST_FOLDER = "Pictures/PhotoCleanerTest"
private const val TEST_ALBUM = "PhotoCleanerTest"

/**
 * Makes throwaway photos so the delete flow can be tested without touching real ones. Each is a
 * colored picture labelled "TESTE nn", saved in `Pictures/PhotoCleanerTest` and put straight into
 * the trash. They are dated "now", so they are also the newest photos in the gallery.
 */
object TestPhotoGenerator {

    /** @return how many photos were created. */
    suspend fun generate(context: Context, count: Int): Int = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val repository = (context.applicationContext as PhotoCleanerApp).container.mediaRepository
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val stamp = System.currentTimeMillis()

        repeat(count) { index ->
            val number = index + 1
            val jpeg = jpegFor(number, total = count)
            val taken = stamp + number // later numbers are newer, so "TESTE 20" is the newest

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "photocleaner_test_${stamp}_%02d.jpg".format(number))
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, TEST_FOLDER)
                put(MediaStore.Images.Media.DATE_TAKEN, taken)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = checkNotNull(resolver.insert(collection, values)) { "MediaStore refused the new photo" }
            resolver.openOutputStream(uri)!!.use { it.write(jpeg) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)

            repository.decideAll(
                listOf(
                    MediaItem(
                        id = ContentUris.parseId(uri),
                        dateTakenMillis = taken,
                        sizeBytes = jpeg.size.toLong(),
                        mimeType = "image/jpeg",
                        bucketName = TEST_ALBUM,
                        relativePath = "$TEST_FOLDER/",
                    ),
                ),
                Decision.TRASH,
            )
        }
        count
    }

    private fun jpegFor(number: Int, total: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(720, 960, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // Spread the hues so neighbours in the trash grid are easy to tell apart.
        canvas.drawColor(Color.HSVToColor(floatArrayOf(360f * (number - 1) / total, 0.75f, 0.85f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
        }
        paint.textSize = 150f
        canvas.drawText("TESTE", 360f, 440f, paint)
        paint.textSize = 260f
        canvas.drawText("%02d".format(number), 360f, 700f, paint)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
            .also { bitmap.recycle() }
    }
}
