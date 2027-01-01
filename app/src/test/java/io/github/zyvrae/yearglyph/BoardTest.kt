package io.github.zyvrae.yearglyph

import io.github.zyvrae.yearglyph.ui.BoardShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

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
}
