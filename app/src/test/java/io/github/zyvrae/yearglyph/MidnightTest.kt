package io.github.zyvrae.yearglyph

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zyvrae.yearglyph.ui.Tab
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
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
        vm.writing = true
        vm.editor.onChange(TextFieldValue("Before"))
        at(second, 0, 1)
        assertEquals(first, vm.editor.date)
        vm.editor.onChange(TextFieldValue("Before and after"))

        vm.writing = false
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
        assertTrue(vm.dayFromYear)
        assertEquals(Tab.Year, vm.tab)
    }
}
