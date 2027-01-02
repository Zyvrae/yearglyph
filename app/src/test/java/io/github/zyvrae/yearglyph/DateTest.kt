package io.github.zyvrae.yearglyph

import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.lateNightYesterday
import io.github.zyvrae.yearglyph.ui.big
import io.github.zyvrae.yearglyph.ui.dayLine
import io.github.zyvrae.yearglyph.ui.moodLine
import io.github.zyvrae.yearglyph.ui.moodWord
import io.github.zyvrae.yearglyph.ui.spoken
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DateTest {
    @Test fun yesterdayIsOfferedFromMidnightUntilThree() {
        val newYearsEve = LocalDate.of(2026, 12, 31)
        assertNull(lateNightYesterday(LocalDateTime.of(2026, 12, 31, 23, 59)))
        assertEquals(newYearsEve, lateNightYesterday(LocalDateTime.of(2027, 1, 1, 0, 0)))
        assertEquals(newYearsEve, lateNightYesterday(LocalDateTime.of(2027, 1, 1, 2, 59)))
        assertNull(lateNightYesterday(LocalDateTime.of(2027, 1, 1, 3, 0)))
    }

    @Test fun countsDaysInPlainAndLeapYears() {
        assertEquals("Friday, day 1 of 365", LocalDate.of(2027, 1, 1).dayLine())
        assertEquals("Tuesday, day 60 of 366", LocalDate.of(2028, 2, 29).dayLine())
        assertEquals("Sunday, day 366 of 366", LocalDate.of(2028, 12, 31).dayLine())
        assertEquals("29 FEB", LocalDate.of(2028, 2, 29).big())
    }

    @Test fun talkBackSaysTheDay() {
        val day = Day(LocalDate.of(2027, 3, 3), "x", 0.9, 0.5, listOf("a", "b"))
        assertEquals("3 March, good day, 2 photos", day.spoken())
    }

    @Test fun moodsInPlainWords() {
        assertEquals("bad day", moodWord(0.0))
        assertEquals("okay day", moodWord(0.5))
        assertEquals("good day", moodWord(1.0))
        assertEquals("Good and energetic", moodLine(0.9, 0.9))
        assertEquals("Okay and tired", moodLine(0.5, 0.1))
        assertEquals("Bad day", moodLine(0.1, 0.5))
    }
}
