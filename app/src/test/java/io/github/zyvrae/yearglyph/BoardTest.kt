package io.github.zyvrae.yearglyph

import io.github.zyvrae.yearglyph.ui.BoardShape
import io.github.zyvrae.yearglyph.ui.MonthShape
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoardTest {
    private val plain = BoardShape(2027, 1200, 3100)
    private val leap = BoardShape(2028, 1200, 3100)

    @Test fun hasOnePlacePerDay() {
        assertEquals(365, plain.days().count())
        assertEquals(366, leap.days().count())
    }

    @Test fun everyDayIsFoundWhereItIsDrawn() = listOf(plain, leap).forEach { shape ->
        shape.days().forEach { assertEquals(it, shape.dayAt(shape.centerX(it), shape.centerY(it))) }
    }

    @Test fun shortMonthsEndEarly() {
        assertNull(plain.dayAt(150f, 2850f))
        assertEquals(LocalDate.of(2028, 2, 29), leap.dayAt(150f, 2850f))
        assertNull(plain.dayAt(350f, 3050f))
        assertNull(plain.dayAt(-1f, 50f))
        assertNull(plain.dayAt(1200f, 50f))
    }

    @Test fun monthsStartOnTheRightWeekday() {
        // 1 January 2027 is a Friday.
        val monday = MonthShape(YearMonth.of(2027, 1), DayOfWeek.MONDAY, 700, 100f)
        val sunday = MonthShape(YearMonth.of(2027, 1), DayOfWeek.SUNDAY, 700, 100f)
        assertEquals(LocalDate.of(2027, 1, 1), monday.dayAt(450f, 50f))
        assertEquals(LocalDate.of(2027, 1, 1), sunday.dayAt(550f, 50f))
        assertNull(monday.dayAt(350f, 50f))
        assertNull(monday.dayAt(50f, 550f))
        assertEquals(5, monday.rows)
        assertEquals(6, sunday.rows)
        for (shape in listOf(monday, sunday)) shape.days().forEach { assertEquals(it, shape.dayAt(shape.centerX(it), shape.centerY(it))) }
    }
}
