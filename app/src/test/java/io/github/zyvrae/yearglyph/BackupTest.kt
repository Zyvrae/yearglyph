package io.github.zyvrae.yearglyph

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zyvrae.yearglyph.data.Backup
import io.github.zyvrae.yearglyph.data.Journal
import io.github.zyvrae.yearglyph.data.JournalDb
import io.github.zyvrae.yearglyph.data.PhotoStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class BackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val start = LocalDate.of(2027, 1, 1)
    private var clock = 1_798_800_000_000L

    /** A separate phone: its own database and its own files. */
    private inner class Phone(name: String) {
        val files = File(context.cacheDir, name)
        val db = JournalDb.open(context, "$name.db")
        val journal = Journal(db.dao(), PhotoStore(context.contentResolver, files)) { clock++ }
        val backup = Backup(journal, File(files, "staging"))
        fun bytes(id: String) = journal.photos.photo(id).readBytes()
    }

    private fun image(shade: Int): Uri {
        val file = File.createTempFile("image", ".jpg", context.cacheDir)
        val bitmap = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF000000.toInt() + shade * 0x050301) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    private suspend fun fill(phone: Phone) {
        repeat(40) { i ->
            val date = start.plusDays(i * 9L)
            if (i % 4 != 3) phone.journal.saveText(date, "Day $i: \"quotes\", \\ and\nnew lines, žluťoučký, நாள், 🎆")
            if (i % 3 == 0) phone.journal.saveMood(date, i / 40.0 to 1 - i / 47.0)
            phone.journal.addPhotos(date, List(i % 4) { image(i + it * 7) })
        }
    }

    private fun export(phone: Phone): ByteArray {
        val out = ByteArrayOutputStream()
        val exported = runBlocking { phone.backup.export(out, clock) }
        phone.backup.check(ByteArrayInputStream(out.toByteArray()), exported)
        return out.toByteArray()
    }

    @Test fun theExportNoticesItsOwnDamage() = runBlocking {
        val phone = Phone("noticed")
        phone.journal.addPhotos(start, listOf(image(1)))
        val out = ByteArrayOutputStream()
        val exported = phone.backup.export(out, clock)
        val bytes = out.toByteArray()
        val middle = bytes.size / 2
        bytes[middle] = (bytes[middle] + 1).toByte()
        assertThrows(IOException::class.java) { phone.backup.check(ByteArrayInputStream(bytes), exported) }
        Unit
    }

    @Test fun everyEntryAndPhotoComesBack() = runBlocking {
        val old = Phone("old")
        fill(old)
        val before = old.journal.all()
        val zip = export(old)

        // "Clear the data" is a phone with nothing on it.
        val new = Phone("new")
        val incoming = new.backup.read(ByteArrayInputStream(zip))
        assertTrue(incoming.existing.isEmpty())
        new.backup.apply(incoming, replace = false)

        val after = new.journal.all()
        assertEquals(before.size, after.size)
        assertTrue(before.sumOf { it.photos.size } > 50)
        before.zip(after).forEach { (a, b) ->
            assertEquals(a.copy(photos = emptyList()), b.copy(photos = emptyList()))
            assertEquals(a.photos.size, b.photos.size)
            a.photos.zip(b.photos).forEach { (x, y) ->
                assertArrayEquals(old.bytes(x), new.bytes(y))
                assertTrue(new.journal.photos.load(y, PhotoStore.THUMB_SIDE) != null)
            }
        }
    }

    @Test fun anExistingDayIsReplacedOnlyWhenAsked() = runBlocking {
        val phone = Phone("same")
        phone.journal.saveText(start, "First")
        phone.journal.addPhotos(start, listOf(image(3)))
        phone.journal.saveText(start.plusDays(1), "Second")
        val zip = export(phone)
        phone.journal.saveText(start, "Changed since")
        phone.journal.saveText(start.plusDays(1), "")

        val incoming = phone.backup.read(ByteArrayInputStream(zip))
        assertEquals(listOf(start), incoming.existing)
        assertEquals("Changed since", phone.journal.day(start).text)
        assertEquals(1, phone.backup.apply(incoming, replace = false))
        assertEquals("Changed since", phone.journal.day(start).text)
        assertEquals("Second", phone.journal.day(start.plusDays(1)).text)

        phone.backup.apply(phone.backup.read(ByteArrayInputStream(zip)), replace = true)
        assertEquals("First", phone.journal.day(start).text)
        assertEquals(1, File(phone.files, "photos").list()!!.size) // The replaced picture is gone.
    }

    @Test fun aDamagedOrForeignFileChangesNothing() = runBlocking {
        val phone = Phone("damaged")
        phone.journal.saveText(start, "Safe")
        phone.journal.addPhotos(start, listOf(image(1), image(2)))
        val zip = export(phone)
        val bad = listOf(zip.copyOf(zip.size / 2), "hello".toByteArray(), ByteArray(0))
        bad.forEach { bytes ->
            assertThrows(IOException::class.java) { runBlocking { phone.backup.read(ByteArrayInputStream(bytes)) } }
        }
        assertEquals("Safe", phone.journal.day(start).text)
    }
}
