package dev.photocleaner.debug

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.provider.MediaStore
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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

    /**
     * Makes a burst to try "Fotos parecidas" on: three photos 4 s apart (the sharp one, a bigger blurred
     * one and a blurred one the size of the sharp one, so sharpness has to beat resolution) and a pair
     * 30 s apart, which must not group. They have a real capture date and no decision, so they show up
     * on the similar-photos screen untouched. Their dates are a couple of minutes back.
     *
     * @return how many photos were created.
     */
    suspend fun generateBursts(context: Context): Int = withContext(Dispatchers.IO) {
        val stamp = System.currentTimeMillis() - 5 * 60_000L
        val shots = listOf(
            Shot("sharp", 0L, 1200, 900, blurred = false),
            Shot("blur_big", 4_000L, 1600, 1200, blurred = true),
            Shot("blur", 8_000L, 1200, 900, blurred = true),
            Shot("pair_a", 60_000L, 1200, 900, blurred = false),
            Shot("pair_b", 90_000L, 1200, 900, blurred = false),
        )
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        for (shot in shots) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "photocleaner_test_burst_${stamp}_${shot.name}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, TEST_FOLDER)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = checkNotNull(resolver.insert(collection, values)) { "MediaStore refused the new photo" }
            resolver.openOutputStream(uri)!!.use { it.write(burstJpeg(context, shot, stamp + shot.offsetMillis)) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        }
        shots.size
    }

    private class Shot(val name: String, val offsetMillis: Long, val width: Int, val height: Int, val blurred: Boolean)

    /**
     * Fine diagonal lines, which a focused lens keeps and a blurred one smears into grey. The capture
     * date goes in the EXIF, the only place MediaStore takes DATE_TAKEN from when it scans the file.
     */
    private fun burstJpeg(context: Context, shot: Shot, takenMillis: Long): ByteArray {
        // A blurred shot is drawn small and stretched back, which loses the fine detail the way blur does.
        val drawWidth = if (shot.blurred) shot.width / 8 else shot.width
        val drawHeight = if (shot.blurred) shot.height / 8 else shot.height
        val scale = drawWidth / 1200f
        val small = Bitmap.createBitmap(drawWidth, drawHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(small)
        canvas.drawColor(Color.rgb(235, 235, 225))
        val line = Paint().apply {
            color = Color.rgb(20, 20, 20)
            strokeWidth = maxOf(1f, 2f * scale)
        }
        var x = -1200f
        while (x < 2400f) {
            canvas.drawLine(x * scale, 0f, (x + 900f) * scale, 900f * scale, line)
            x += 8f
        }
        val bitmap = if (shot.blurred) Bitmap.createScaledBitmap(small, shot.width, shot.height, true).also { small.recycle() } else small
        val file = File.createTempFile("burst", ".jpg", context.cacheDir)
        try {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
            val zoned = Instant.ofEpochMilli(takenMillis).atZone(ZoneId.systemDefault())
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, zoned.format(DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")))
                setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, zoned.format(DateTimeFormatter.ofPattern("xxx")))
                saveAttributes()
            }
            return file.readBytes()
        } finally {
            file.delete()
        }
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
