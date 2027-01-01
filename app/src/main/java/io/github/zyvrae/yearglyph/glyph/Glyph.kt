package io.github.zyvrae.yearglyph.glyph

import java.time.LocalDate

/**
 * The glyph rule. It must never change: a glyph has to look the same on every phone, for ever.
 *
 * 5 x 5 dots, mirrored left to right, leaves 15 independent cells: index = row * 3 + column, where
 * column 2 is the mirror axis. Year and day number give a fixed order of those cells. Cells light in
 * that order, so writing more only ever adds dots.
 */
object Glyph {
    const val SIDE = 5
    const val CELLS = 15
    private val wordSteps = intArrayOf(1, 10, 25, 50, 100, 200)

    fun order(date: LocalDate): IntArray {
        var state = date.year * 1000L + date.dayOfYear
        fun next(): Long { // SplitMix64, written out so no platform generator is involved.
            state += -0x61c8864680b583ebL
            var z = state
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return z xor (z ushr 31)
        }
        val cells = IntArray(CELLS) { it }
        for (i in CELLS - 1 downTo 1) {
            val j = ((next() ushr 1) % (i + 1)).toInt()
            val keep = cells[i]
            cells[i] = cells[j]
            cells[j] = keep
        }
        return cells
    }

    /** How many of the 15 cells are lit: 0 for a blank day, otherwise 4 to 13. */
    fun lit(words: Int, photos: Int, hasMood: Boolean): Int =
        if (words == 0 && photos == 0 && !hasMood) 0
        else 4 + wordSteps.count { words >= it } + photos

    /** Words are runs of anything between white space. */
    fun words(text: String): Int {
        var count = 0
        var inside = false
        for (c in text) {
            val blank = c.isWhitespace()
            if (!blank && !inside) count++
            inside = !blank
        }
        return count
    }

    /** Calls [dot] for each of the 25 dots with its row, column, and place in the lighting order. */
    inline fun forEachDot(order: IntArray, dot: (row: Int, column: Int, rank: Int) -> Unit) {
        for (rank in order.indices) {
            val row = order[rank] / 3
            val column = order[rank] % 3
            dot(row, column, rank)
            if (column != 2) dot(row, SIDE - 1 - column, rank)
        }
    }

    /** Rough, middle, good, mixed in plain sRGB so every phone gets the same numbers. */
    fun color(moodX: Double?): Int {
        val x = (moodX ?: 0.5).coerceIn(0.0, 1.0)
        return if (x < 0.5) mix(ROUGH, MIDDLE, x * 2) else mix(MIDDLE, GOOD, x * 2 - 1)
    }

    private fun mix(a: Int, b: Int, t: Double): Int {
        fun channel(shift: Int): Int {
            val from = a shr shift and 0xFF
            val to = b shr shift and 0xFF
            return (from + (to - from) * t + 0.5).toInt() shl shift
        }
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }

    const val ROUGH = 0xFFFF3B30.toInt()
    const val MIDDLE = 0xFFF4F4F2.toInt()
    const val GOOD = 0xFF7AA8FF.toInt()
}
