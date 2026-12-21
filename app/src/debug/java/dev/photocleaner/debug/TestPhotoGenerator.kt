// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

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
private const val CAMERA_FOLDER = "DCIM/Camera"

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
     * on the similar-photos screen untouched. Their dates are a couple of minutes back. They go to
     * `DCIM/Camera`, because only the camera's photos are matched by date.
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
        for (shot in shots) {
            insertJpeg(context, CAMERA_FOLDER, "photocleaner_test_burst_${stamp}_${shot.name}.jpg", burstJpeg(context, shot, stamp + shot.offsetMillis))
        }
        shots.size
    }

    /**
     * Makes pictures to try the general "similar photos" on, outside the camera folder and with no capture date
     * (like WhatsApp's): a scene (A), the same scene recompressed smaller the way WhatsApp does (A_wa) and darker
     * (A_dark); a second scene with its recompressed copy (B, B_wa); an unrelated scene (E); two white pictures
     * with different words (C, D) and two plain ones (F, G). Expected groups: {A, A_wa, A_dark} and {B, B_wa},
     * with A the best; C, D, E, F and G stay alone (plain pictures all look alike and must never be grouped).
     *
     * @return how many photos were created.
     */
    suspend fun generateLookalikes(context: Context): Int = withContext(Dispatchers.IO) {
        val stamp = System.currentTimeMillis()
        val a = scene(seed = 1)
        val b = scene(seed = 2)
        val pictures = listOf(
            "A" to jpeg(a, 92),
            "A_wa" to jpeg(Bitmap.createScaledBitmap(a, 1000, 750, true), 40),
            "A_dark" to jpeg(scene(seed = 1, shade = 70), 85),
            "B" to jpeg(b, 92),
            "B_wa" to jpeg(Bitmap.createScaledBitmap(b, 1000, 750, true), 40),
            "E" to jpeg(scene(seed = 3), 92),
            "C" to jpeg(whiteWithWord("AAA", 120f, 300f), 90),
            "D" to jpeg(whiteWithWord("BBB", 700f, 700f), 90),
            "F" to jpeg(plain(Color.WHITE), 90),
            "G" to jpeg(plain(Color.rgb(235, 235, 235), width = 900, height = 1200), 90),
        )
        for ((name, bytes) in pictures) insertJpeg(context, TEST_FOLDER, "photocleaner_test_look_${stamp}_$name.jpg", bytes)
        pictures.size
    }

    /** Coloured shapes placed by [seed], like a photo: busy enough for a hash, the same every time. */
    private fun scene(seed: Long, shade: Int = 0, width: Int = 1200, height: Int = 900): Bitmap {
        val random = java.util.Random(seed)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256)),
            Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256)),
            android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawPaint(paint)
        paint.shader = null
        paint.strokeWidth = 14f
        repeat(45) {
            paint.color = Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256))
            val x = random.nextInt(width).toFloat()
            val y = random.nextInt(height).toFloat()
            when (random.nextInt(3)) {
                0 -> canvas.drawCircle(x, y, 30f + random.nextInt(140), paint)
                1 -> canvas.drawRect(x, y, x + 40 + random.nextInt(260), y + 40 + random.nextInt(200), paint)
                else -> canvas.drawLine(x, y, random.nextInt(width).toFloat(), random.nextInt(height).toFloat(), paint)
            }
        }
        if (shade > 0) canvas.drawColor(Color.argb(shade, 0, 0, 0))
        return bitmap
    }

    private fun whiteWithWord(word: String, x: Float, y: Float): Bitmap {
        val bitmap = plain(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 220f
        }
        Canvas(bitmap).drawText(word, x, y, paint)
        return bitmap
    }

    private fun plain(color: Int, width: Int = 1200, height: Int = 900): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(color) }

    private fun jpeg(bitmap: Bitmap, quality: Int): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

    /** Saves [bytes] in [folder] of the pictures collection, leaving the file visible to the gallery. */
    private fun insertJpeg(context: Context, folder: String, name: String, bytes: ByteArray) {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, folder)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(collection, values)) { "MediaStore refused the new photo" }
        resolver.openOutputStream(uri)!!.use { it.write(bytes) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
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
