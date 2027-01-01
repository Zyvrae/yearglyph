package io.github.zyvrae.yearglyph

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zyvrae.yearglyph.data.Journal
import io.github.zyvrae.yearglyph.data.PhotoStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class PhotoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = PhotoStore(context.contentResolver, context.filesDir)
    private val journal = Journal(FakeDao(), store) { 1 }
    private val date = LocalDate.of(2027, 1, 1)

    /** Landscape pixels with a red left edge, marked as needing a quarter turn, with a location. */
    private fun sideways(w: Int = 3000, h: Int = 1500): Uri {
        val file = File.createTempFile("camera", ".jpg", context.cacheDir)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.BLUE)
            drawRect(0f, 0f, w / 4f, h.toFloat(), Paint().apply { color = Color.RED })
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setLatLong(48.1486, 17.1077)
            saveAttributes()
        }
        return Uri.fromFile(file)
    }

    private fun assertUpright(bitmap: Bitmap) {
        assertEquals(1024, bitmap.width)
        assertEquals(2048, bitmap.height)
        // Turned clockwise, the left edge becomes the top edge.
        assertTrue(Color.red(bitmap.getPixel(512, 100)) > 200)
        assertTrue(Color.blue(bitmap.getPixel(512, 1900)) > 200)
    }

    @Test fun copiesUprightSmallerAndWithoutLocation() = runBlocking {
        val id = store.import(sideways())!!
        assertUpright(BitmapFactory.decodeFile(store.photo(id).path))
        val exif = ExifInterface(store.photo(id))
        assertNull(exif.latLong)
        assertTrue(exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) <= 1) // Unset or normal: nothing left to turn.
        val thumb = BitmapFactory.decodeFile(store.thumb(id).path)
        assertEquals(480, thumb.height)
    }

    @Test fun olderAndroidTurnsPicturesToo() = assertUpright(store.decodeLegacy(sideways()))

    @Test fun smallPicturesAreNotEnlarged() = assertEquals(800 to 600, PhotoStore.fit(800, 600, 2048))

    @Test fun keepsThreeInOrderThenReplacesAndRemoves() = runBlocking {
        val uris = List(4) { sideways(40, 20) }
        assertEquals(1, journal.addPhotos(date, uris))
        val (a, b, c) = journal.day(date).photos
        assertTrue(journal.replacePhoto(date, b, uris[3]))
        val now = journal.day(date).photos
        assertEquals(a, now[0]); assertEquals(c, now[2])
        assertFalse(store.photo(b).exists())
        now.forEach { journal.removePhoto(date, it) }
        assertTrue(journal.day(date).isEmpty)
        assertEquals(0, context.filesDir.resolve("photos").list()!!.size)
    }

    @Test fun aBrokenFileIsReportedNotStored() = runBlocking {
        val bad = File(context.cacheDir, "bad.jpg").apply { writeText("not a picture") }
        assertEquals(1, journal.addPhotos(date, listOf(Uri.fromFile(bad))))
        assertTrue(journal.day(date).isEmpty)
    }
}
