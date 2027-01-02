package io.github.zyvrae.yearglyph

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zyvrae.yearglyph.ui.Tab
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
@Config(application = App::class)
class MidnightTest {
    private val first = LocalDate.of(2027, 3, 1)
    private val second = first.plusDays(1)
    private val vm = MainViewModel(ApplicationProvider.getApplicationContext(), SavedStateHandle())

    private fun at(date: LocalDate, hour: Int, minute: Int) {
        vm.now = { LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)) }
        vm.checkDate()
        settle()
    }

    private fun settle() {
        repeat(200) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if (vm.editor.ready) return
            Thread.sleep(10)
        }
        error("The day never loaded")
    }

    private fun stored(date: LocalDate) = runBlocking { vm.journal.day(date).text }

    @Test fun writingAcrossMidnightStaysOnItsDay() {
        settle()
        at(first, 23, 58)
        assertEquals(first, vm.editor.date)
        vm.write(first)
        vm.editor.onChange(TextFieldValue("Before"))
        at(second, 0, 1)
        assertEquals(first, vm.editor.date)
        vm.editor.onChange(TextFieldValue("Before and after"))

        vm.doneWriting()
        at(second, 0, 2)
        assertEquals(second, vm.editor.date)
        assertEquals("", vm.editor.field.text)
        assertEquals("Before and after", stored(first))
        assertEquals("", stored(second))
        assertEquals(first, vm.yesterday)

        // "Still writing about yesterday?" goes back, and the morning opens on today.
        vm.openYesterday()
        settle()
        assertEquals("Before and after", vm.editor.field.text)
        at(second, 2, 59)
        assertEquals(first, vm.editor.date)
        at(second, 9, 0)
        assertEquals(second, vm.editor.date)
        assertNull(vm.yesterday)
    }

    @Test fun futureDaysDoNotOpen() {
        settle()
        at(first, 12, 0)
        vm.openFromYear(second)
        assertEquals(first, vm.editor.date)
        vm.openFromYear(first.minusDays(1))
        assertEquals(first.minusDays(1), vm.opened?.date)
        assertEquals(first, vm.editor.date)
        assertEquals(Tab.Year, vm.tab)
    }

    private fun day(date: LocalDate) = runBlocking { vm.journal.day(date) }

    private fun photo(shade: Int): Uri {
        val app = ApplicationProvider.getApplicationContext<App>()
        val file = File.createTempFile("photo", ".jpg", app.cacheDir)
        val bitmap = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).apply { eraseColor(shade) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        repeat(300) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        error("Never happened: $what")
    }

    @Test fun moodOpenedBeforeMidnightLandsOnItsOwnDay() {
        settle()
        at(first, 23, 59)
        vm.openMood(first)
        at(second, 0, 1)
        assertEquals(first, vm.editor.date)
        vm.setMood(first, 0.9 to 0.4)
        vm.closeMood()
        waitFor("the mood") { day(first).moodX != null || day(second).moodX != null }
        assertEquals(0.9, day(first).moodX)
        assertTrue(day(second).isEmpty)
        assertEquals(second, vm.editor.date) // The day changes once the pad is closed.
    }

    @Test fun photoRemovedAfterMidnightLeavesItsOwnDay() {
        settle()
        at(first, 23, 59)
        runBlocking { vm.journal.addPhotos(first, listOf(photo(1), photo(2))) }
        val (gone, kept) = day(first).photos
        vm.view(first, gone)
        at(second, 0, 1)
        assertEquals(first, vm.editor.date)
        vm.removePhoto(first, gone)
        vm.closePhoto()
        waitFor("the removal") { !vm.journal.photos.photo(gone).exists() }
        assertEquals(listOf(kept), day(first).photos)
        assertEquals(second, vm.editor.date)
    }

    @Test fun photoReplacedAfterMidnightStaysOnItsOwnDay() {
        settle()
        at(first, 23, 59)
        runBlocking { vm.journal.addPhotos(first, listOf(photo(1), photo(2))) }
        val (old, other) = day(first).photos
        vm.view(first, old)
        at(second, 0, 1)
        vm.aboutToPick(first, old)
        vm.closePhoto()
        at(second, 0, 2)
        assertEquals(first, vm.editor.date) // The picker is still open.
        vm.picked(listOf(photo(3)))
        waitFor("the replacement") { !vm.journal.photos.photo(old).exists() }
        val now = day(first).photos
        assertEquals(2, now.size)
        assertEquals(other, now[1])
        assertTrue(vm.journal.photos.photo(now[0]).exists())
        assertTrue(day(second).isEmpty)
        assertEquals(second, vm.editor.date)
    }

    @Test fun threeInTheMorningWaitsForTheMoodPadToo() {
        settle()
        at(second, 1, 0)
        vm.openYesterday()
        settle()
        vm.openMood(first)
        at(second, 3, 1)
        assertEquals(first, vm.editor.date)
        vm.closeMood()
        assertEquals(second, vm.editor.date)
    }

    @Test fun aPhotoOfAnotherDayIsNotDeleted() {
        runBlocking { vm.journal.addPhotos(first, listOf(photo(1))) }
        val id = day(first).photos.single()
        runBlocking { vm.journal.removePhoto(second, id) }
        assertEquals(listOf(id), day(first).photos)
        assertTrue(vm.journal.photos.photo(id).exists())
    }

    @Test fun aSecondPickWaitsUntilTheFirstIsCopied() {
        settle()
        at(first, 12, 0)
        assertTrue(vm.aboutToPick(first, null))
        vm.picked(listOf(photo(1), photo(2)))
        assertFalse(vm.aboutToPick(first, null))
        waitFor("both photos") { !vm.busy }
        assertEquals(2, day(first).photos.size)
        assertNull(vm.copying)
        assertTrue(vm.aboutToPick(first, null))
    }
}
