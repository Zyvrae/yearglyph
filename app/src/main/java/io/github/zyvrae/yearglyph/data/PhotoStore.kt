package io.github.zyvrae.yearglyph.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps private copies of pictures. Each is decoded to upright pixels and written as a new JPEG,
 * so the location and every other piece of metadata is left behind.
 */
class PhotoStore(private val resolver: ContentResolver, filesDir: File) {
    private val photoDir = File(filesDir, "photos")
    private val thumbDir = File(filesDir, "thumbs")
    private val oneAtATime = Mutex() // Full-size decoding is heavy on a 4 GB phone.

    fun photo(id: String) = File(photoDir, "$id.jpg")
    fun thumb(id: String) = File(thumbDir, "$id.jpg")
    fun newId(): String = UUID.randomUUID().toString()

    suspend fun import(source: Uri): String? = withContext(Dispatchers.IO) {
        oneAtATime.withLock {
            val id = newId()
            try {
                val bitmap = onWhite(decode(source))
                writeJpeg(bitmap, photo(id), 90)
                writeThumb(id, bitmap)
                id
            } catch (e: Exception) {
                Log.w("yearglyph", "Could not copy a photo", e)
                delete(id)
                null
            } catch (e: OutOfMemoryError) {
                delete(id)
                null
            }
        }
    }

    /** Takes over a file that is already a yearglyph JPEG, from a backup. */
    fun adopt(file: File): String {
        val id = newId()
        photoDir.mkdirs()
        check(file.renameTo(photo(id))) { "Could not move a photo into place" }
        return id
    }

    /** Free bytes on the disk. Replaced in tests. */
    internal var free: () -> Long = { filesDir.usableSpace }
    val isFull get() = free() < 20_000_000

    /** A copy that was cut off leaves a `.part` file. Only those go: a whole picture is never deleted on a guess. */
    suspend fun clearLeftovers() = withContext(Dispatchers.IO) {
        oneAtATime.withLock {
            for (dir in listOf(photoDir, thumbDir)) dir.listFiles { file -> file.name.endsWith(".part") }?.forEach { it.delete() }
        }
    }

    fun delete(id: String) {
        photo(id).delete()
        thumb(id).delete()
    }

    /** Reads a stored picture no smaller than [side] pixels on its longest side, or null if the file is missing. */
    fun load(id: String, side: Int): Bitmap? {
        val small = side <= THUMB_SIDE
        if (small && !thumb(id).exists()) {
            val full = decodeFile(photo(id), THUMB_SIDE) ?: return null
            runCatching { writeThumb(id, full) }
        }
        return decodeFile(if (small) thumb(id) else photo(id), side)
    }

    private fun decodeFile(file: File, side: Int): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample(longest, side) })
    }

    /** A JPEG has no transparency, and a black drawing would vanish on black. */
    private fun onWhite(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
        return flat
    }

    private fun decode(source: Uri): Bitmap =
        if (Build.VERSION.SDK_INT >= 28) decodeModern(source) else decodeLegacy(source)

    /** ImageDecoder turns the picture upright by itself. */
    @androidx.annotation.RequiresApi(28)
    private fun decodeModern(source: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, source)) { decoder, info, _ ->
            val (w, h) = fit(info.size.width, info.size.height, PHOTO_SIDE)
            decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
        }

    internal fun decodeLegacy(source: Uri): Bitmap {
        fun open() = checkNotNull(resolver.openInputStream(source)) { "No data" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        val orientation = open().use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample(max(bounds.outWidth, bounds.outHeight), PHOTO_SIDE)
        }
        val raw = checkNotNull(open().use { BitmapFactory.decodeStream(it, null, options) }) { "Not a picture" }
        val (w, h) = fit(raw.width, raw.height, PHOTO_SIDE)
        val matrix = Matrix().apply {
            postScale(w / raw.width.toFloat(), h / raw.height.toFloat())
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(-90f)
            }
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }

    private fun writeThumb(id: String, from: Bitmap) {
        val (w, h) = fit(from.width, from.height, THUMB_SIDE)
        writeJpeg(Bitmap.createScaledBitmap(from, w, h, true), thumb(id), 82)
    }

    /** Writes beside the target and renames, so a half-written picture is never seen. */
    private fun writeJpeg(bitmap: Bitmap, target: File, quality: Int) {
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        try {
            FileOutputStream(part).use {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)) { "Could not write a photo" }
                it.fd.sync()
            }
            check(part.renameTo(target)) { "Could not move a photo into place" }
        } finally {
            part.delete()
        }
    }

    companion object {
        const val PHOTO_SIDE = 2048
        const val THUMB_SIDE = 480

        internal fun fit(w: Int, h: Int, side: Int): Pair<Int, Int> {
            val scale = minOf(1.0, side / max(w, h).toDouble())
            return max(1, (w * scale).roundToInt()) to max(1, (h * scale).roundToInt())
        }

        /** Largest power of two that keeps the picture at or above [side]. */
        private fun sample(longest: Int, side: Int): Int {
            var n = 1
            while (longest / (n * 2) >= side) n *= 2
            return n
        }
    }
}
