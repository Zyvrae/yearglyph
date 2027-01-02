package io.github.zyvrae.yearglyph.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.glyph.Glyph
import java.time.LocalDate
import java.time.YearMonth

/** 12 month columns and 31 rows, in pixels. */
data class BoardShape(val year: Int, val width: Int, val height: Int) {
    val column get() = width / 12f
    val row get() = height / 31f

    fun centerX(date: LocalDate) = (date.monthValue - 0.5f) * column
    fun centerY(date: LocalDate) = (date.dayOfMonth - 0.5f) * row

    /** The day at a point, or null outside the board and below the end of a short month. */
    fun dayAt(x: Float, y: Float): LocalDate? {
        if (x < 0 || y < 0 || x >= width || y >= height) return null
        val month = YearMonth.of(year, (x / column).toInt().coerceAtMost(11) + 1)
        val day = (y / row).toInt() + 1
        return if (day <= month.lengthOfMonth()) month.atDay(day) else null
    }

    fun days(): Sequence<LocalDate> =
        generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == year }
}

data class BoardKey(val shape: BoardShape, val photos: Boolean, val today: LocalDate, val days: List<Day>)

/** Draws the year once into a bitmap and keeps the last two, so the board opens at once. */
object Board {
    private val kept = ArrayDeque<Pair<BoardKey, Bitmap>>()

    @Synchronized fun peek(key: BoardKey): Bitmap? = kept.find { it.first == key }?.second

    /** What was drawn most recently. */
    val last: BoardKey? @Synchronized get() = kept.lastOrNull()?.first

    @Synchronized fun clear() = kept.clear()

    fun draw(key: BoardKey, store: PhotoStore): Bitmap {
        peek(key)?.let { return it }
        val bitmap = render(key, store)
        synchronized(this) {
            kept.addLast(key to bitmap)
            while (kept.size > 2) kept.removeFirst()
        }
        return bitmap
    }

    private fun render(key: BoardKey, store: PhotoStore): Bitmap {
        val shape = key.shape
        val bitmap = Bitmap.createBitmap(shape.width, shape.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val written = key.days.associateBy { it.date }
        val side = minOf(shape.column, shape.row) * 0.8f
        val pitch = side / Glyph.SIDE
        for (date in shape.days()) {
            val cx = shape.centerX(date)
            val cy = shape.centerY(date)
            val day = written[date]
            if (day == null) {
                paint.color = when {
                    date == key.today -> 0xFF9A9CA3.toInt()
                    date < key.today -> 0xFF4A4C53.toInt()
                    else -> 0xFF232429.toInt()
                }
                canvas.drawCircle(cx, cy, pitch * 0.5f, paint)
                continue
            }
            val photo = if (key.photos) day.photos.firstOrNull()?.let { store.load(it, (shape.column * 1.5f).toInt()) } else null
            if (photo != null) {
                val w = shape.column * 0.92f
                val h = shape.row * 0.9f
                paint.color = -1
                canvas.drawBitmap(photo, crop(photo, w / h), RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), paint)
            } else if (key.photos) {
                // Written, but without a picture: one brighter dot.
                paint.color = 0xFFF4F4F2.toInt()
                canvas.drawCircle(cx, cy, pitch * 0.6f, paint)
            } else {
                paint.color = Glyph.color(day.moodX)
                val lit = Glyph.lit(Glyph.words(day.text), day.photos.size, day.moodX != null)
                Glyph.forEachDot(Glyph.order(date)) { row, column, rank ->
                    if (rank < lit) canvas.drawCircle(
                        cx + (column - 2) * pitch, cy + (row - 2) * pitch, pitch * 0.43f, paint,
                    )
                }
            }
        }
        return bitmap
    }

    private fun crop(bitmap: Bitmap, ratio: Float): Rect {
        val w = minOf(bitmap.width.toFloat(), bitmap.height * ratio)
        val h = w / ratio
        val left = (bitmap.width - w) / 2
        val top = (bitmap.height - h) / 2
        return Rect(left.toInt(), top.toInt(), (left + w).toInt(), (top + h).toInt())
    }
}
