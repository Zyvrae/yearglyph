package io.github.zyvrae.yearglyph.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.glyph.Glyph
import java.time.DayOfWeek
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

/** One month as a calendar: seven columns, and as many rows as the month needs. */
data class MonthShape(val month: YearMonth, val weekStart: DayOfWeek, val width: Int, val row: Float) {
    private val lead = Math.floorMod(month.atDay(1).dayOfWeek.value - weekStart.value, 7)
    val column get() = width / 7f
    val rows get() = (lead + month.lengthOfMonth() + 6) / 7

    fun centerX(date: LocalDate) = ((lead + date.dayOfMonth - 1) % 7 + 0.5f) * column
    fun centerY(date: LocalDate) = ((lead + date.dayOfMonth - 1) / 7 + 0.5f) * row

    fun dayAt(x: Float, y: Float): LocalDate? {
        if (x < 0 || y < 0 || x >= width) return null
        val day = (y / row).toInt() * 7 + (x / column).toInt().coerceAtMost(6) - lead + 1
        return if (day in 1..month.lengthOfMonth()) month.atDay(day) else null
    }

    fun days(): List<LocalDate> = List(month.lengthOfMonth()) { month.atDay(it + 1) }
}

data class MonthKey(val shape: MonthShape, val photos: Boolean, val today: LocalDate, val days: List<Day>, val textSize: Float)

/** Calendar pages as pictures, so that swiping between months moves images and draws nothing. */
object Months {
    private val kept = LruCache<MonthKey, Bitmap>(5)

    val size get() = kept.size()
    fun peek(key: MonthKey): Bitmap? = kept[key]
    fun clear() = kept.evictAll()

    fun draw(key: MonthKey, store: PhotoStore, font: Typeface): Bitmap =
        peek(key) ?: render(key, store, font).also { kept.put(key, it) }

    private fun render(key: MonthKey, store: PhotoStore, font: Typeface): Bitmap {
        val shape = key.shape
        val bitmap = Bitmap.createBitmap(shape.width, (shape.row * shape.rows).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val written = key.days.associateBy { it.date }
        val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textSize = key.textSize
            textAlign = Paint.Align.CENTER
        }
        val side = minOf(shape.column * 0.72f, shape.row - key.textSize * 1.5f - shape.row * 0.10f)
        val pitch = side / Glyph.SIDE
        for (date in shape.days()) {
            val cx = shape.centerX(date)
            val top = shape.centerY(date) - shape.row / 2 + shape.row * 0.08f
            val cy = top + side / 2
            val day = written[date]
            val photo = if (key.photos) day?.photos?.firstOrNull()?.let { store.load(it, (side * 1.5f).toInt()) } else null
            if (photo != null) {
                val box = RectF(cx - side / 2, top, cx + side / 2, top + side)
                roundPhoto(canvas, photo, box, side * 0.24f, paint)
            } else {
                val lit = if (day == null) 0 else Glyph.lit(Glyph.words(day.text), day.photos.size, day.moodX != null)
                val color = Glyph.color(day?.moodX)
                Glyph.forEachDot(Glyph.order(date)) { row, column, rank ->
                    val on = rank < lit
                    paint.color = if (on) color else if (date > key.today) 0xFF1F2024.toInt() else 0xFF3A3C42.toInt()
                    canvas.drawCircle(cx + (column - 2) * pitch, cy + (row - 2) * pitch, pitch * if (on) 0.42f else 0.11f, paint)
                }
            }
            number.color = if (date == key.today) 0xFFF4F4F2.toInt() else if (date > key.today) 0xFF55575E.toInt() else 0xFF9A9CA3.toInt()
            canvas.drawText(date.dayOfMonth.toString(), cx, top + side + key.textSize * 1.25f, number)
        }
        return bitmap
    }

    private fun roundPhoto(canvas: Canvas, photo: Bitmap, box: RectF, radius: Float, paint: Paint) {
        val from = Board.crop(photo, box.width() / box.height())
        paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setRectToRect(RectF(from), box, Matrix.ScaleToFit.FILL) })
        }
        paint.color = -1
        canvas.drawRoundRect(box, radius, radius, paint)
        paint.shader = null
    }
}

data class BoardKey(val shape: BoardShape, val photos: Boolean, val today: LocalDate, val days: List<Day>)

/** Draws the year once into a bitmap and keeps the last two, so the board opens at once. */
object Board {
    private val kept = ArrayDeque<Pair<BoardKey, Bitmap>>()

    @Synchronized fun peek(key: BoardKey): Bitmap? = kept.find { it.first == key }?.second

    /** What was drawn most recently. */
    val last: BoardKey? @Synchronized get() = kept.lastOrNull()?.first

    @Synchronized fun clear() = kept.clear()

    /** The first look at a year of photos takes a while: [onPart] gets what is there so far, several times a second. */
    fun draw(key: BoardKey, store: PhotoStore, onPart: (Bitmap) -> Unit = {}): Bitmap {
        peek(key)?.let { return it }
        val bitmap = render(key, store, onPart)
        synchronized(this) {
            kept.addLast(key to bitmap)
            while (kept.size > 2) kept.removeFirst()
        }
        return bitmap
    }

    private fun render(key: BoardKey, store: PhotoStore, onPart: (Bitmap) -> Unit): Bitmap {
        val shape = key.shape
        val bitmap = Bitmap.createBitmap(shape.width, shape.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val written = key.days.associateBy { it.date }
        val side = minOf(shape.column, shape.row) * 0.8f
        val pitch = side / Glyph.SIDE
        if (key.today.year == shape.year) {
            // The current month stands in a light column, and today glows.
            val x = (key.today.monthValue - 1) * shape.column
            paint.color = 0xFF141518.toInt()
            canvas.drawRoundRect(x, 0f, x + shape.column, shape.row * key.today.lengthOfMonth(), shape.column * 0.3f, shape.column * 0.3f, paint)
            val cx = shape.centerX(key.today)
            val cy = shape.centerY(key.today)
            val reach = shape.column * 0.95f
            paint.shader = RadialGradient(cx, cy, reach, intArrayOf(0x66F4F4F2, 0x22F4F4F2, 0), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, reach, paint)
            paint.shader = null
        }
        var shown = System.nanoTime()
        for (date in shape.days()) {
            if (key.photos && System.nanoTime() - shown > 250_000_000) {
                onPart(bitmap.copy(Bitmap.Config.ARGB_8888, false))
                shown = System.nanoTime()
            }
            val cx = shape.centerX(date)
            val cy = shape.centerY(date)
            val day = written[date]
            if (day == null) {
                paint.color = when {
                    date == key.today -> 0xFFF4F4F2.toInt()
                    date < key.today -> 0xFF5A5C64.toInt()
                    else -> 0xFF33353B.toInt()
                }
                canvas.drawCircle(cx, cy, pitch * if (date == key.today) 0.9f else 0.6f, paint)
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

    internal fun crop(bitmap: Bitmap, ratio: Float): Rect {
        val w = minOf(bitmap.width.toFloat(), bitmap.height * ratio)
        val h = w / ratio
        val left = (bitmap.width - w) / 2
        val top = (bitmap.height - h) / 2
        return Rect(left.toInt(), top.toInt(), (left + w).toInt(), (top + h).toInt())
    }
}
