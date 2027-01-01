package io.github.zyvrae.yearglyph

import io.github.zyvrae.yearglyph.glyph.Glyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GlyphTest {
    /** Written down once. These must hold for ever, on every phone. */
    @Test fun theShuffleNeverChanges() {
        val expected = mapOf(
            LocalDate.of(2027, 1, 1) to listOf(7, 10, 5, 9, 6, 13, 0, 8, 12, 14, 4, 3, 1, 2, 11),
            LocalDate.of(2027, 12, 31) to listOf(7, 11, 6, 12, 2, 5, 4, 1, 10, 14, 3, 13, 9, 8, 0),
            LocalDate.of(2028, 2, 29) to listOf(2, 12, 14, 5, 7, 0, 6, 9, 13, 8, 1, 4, 11, 10, 3),
        )
        expected.forEach { (date, order) -> assertEquals(order, Glyph.order(date).toList()) }
    }

    @Test fun everyOrderHoldsEachCellOnce() {
        var date = LocalDate.of(2027, 1, 1)
        val seen = HashSet<List<Int>>()
        repeat(366 * 3) {
            val order = Glyph.order(date).toList()
            assertEquals((0 until Glyph.CELLS).toList(), order.sorted())
            seen += order
            date = date.plusDays(1)
        }
        assertEquals(366 * 3, seen.size)
    }

    @Test fun countsLitCells() {
        assertEquals(0, Glyph.lit(0, 0, false))
        assertEquals(4, Glyph.lit(0, 0, true))
        assertEquals(5, Glyph.lit(0, 1, false))
        val steps = mapOf(1 to 5, 9 to 5, 10 to 6, 24 to 6, 25 to 7, 49 to 7, 50 to 8, 99 to 8, 100 to 9, 199 to 9, 200 to 10, 5000 to 10)
        steps.forEach { (words, lit) -> assertEquals("$words words", lit, Glyph.lit(words, 0, false)) }
        assertEquals(13, Glyph.lit(200, 3, true))
    }

    @Test fun writingMoreOnlyAddsDots() {
        val order = Glyph.order(LocalDate.of(2027, 1, 1))
        var before = emptySet<Int>()
        for (words in 1..250) {
            val now = order.take(Glyph.lit(words, 0, false)).toSet()
            assertTrue(now.containsAll(before))
            before = now
        }
    }

    @Test fun isMirroredLeftToRight() {
        val dots = HashMap<Pair<Int, Int>, Int>()
        Glyph.forEachDot(Glyph.order(LocalDate.of(2027, 6, 1))) { row, column, rank -> dots[row to column] = rank }
        assertEquals(25, dots.size)
        dots.forEach { (at, rank) -> assertEquals(rank, dots[at.first to 4 - at.second]) }
    }

    @Test fun countsWords() {
        assertEquals(0, Glyph.words(" \n\t "))
        assertEquals(4, Glyph.words("  one two\nthree,  four "))
    }

    @Test fun mixesMoodColours() {
        assertEquals(0xFFFF3B30.toInt(), Glyph.color(0.0))
        assertEquals(0xFFF4F4F2.toInt(), Glyph.color(0.5))
        assertEquals(0xFFF4F4F2.toInt(), Glyph.color(null))
        assertEquals(0xFF7AA8FF.toInt(), Glyph.color(1.0))
        assertEquals(0xFFB7CEF9.toInt(), Glyph.color(0.75))
    }
}
