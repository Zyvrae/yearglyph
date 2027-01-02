package io.github.zyvrae.yearglyph

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.DayText
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.glyph.Glyph
import io.github.zyvrae.yearglyph.ui.AppFrame
import io.github.zyvrae.yearglyph.ui.BackupState
import io.github.zyvrae.yearglyph.ui.Board
import io.github.zyvrae.yearglyph.ui.Copying
import io.github.zyvrae.yearglyph.ui.DayActions
import io.github.zyvrae.yearglyph.ui.DayScreen
import io.github.zyvrae.yearglyph.ui.DayUi
import io.github.zyvrae.yearglyph.ui.LocalPhotos
import io.github.zyvrae.yearglyph.ui.Months
import io.github.zyvrae.yearglyph.ui.MoodPad
import io.github.zyvrae.yearglyph.ui.Panel
import io.github.zyvrae.yearglyph.ui.PhotoViewerContent
import io.github.zyvrae.yearglyph.ui.SettingsScreen
import io.github.zyvrae.yearglyph.ui.Tab
import io.github.zyvrae.yearglyph.ui.Thumbs
import io.github.zyvrae.yearglyph.ui.YearScreen
import io.github.zyvrae.yearglyph.ui.YearStart
import io.github.zyvrae.yearglyph.ui.YearglyphTheme
import io.github.zyvrae.yearglyph.ui.savedLine
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = PhotoStore(context.contentResolver, context.filesDir)
    private val first = LocalDate.of(2027, 1, 1)
    private val evening = LocalDateTime.of(2027, 1, 1, 21, 42).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val story = "Woke late to a quiet street and the last of the smoke still hanging over the river. " +
        "We walked up to the castle with a flask of tea and counted the boats. Ema says this is the year " +
        "she learns to swim. I said I would write one honest thing every day, so here is the first: I am glad to be here."

    private fun photo(a: Long, b: Long): String {
        val bitmap = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 500f, 1200f, a.toInt(), b.toInt(), Shader.TileMode.CLAMP) })
            drawCircle(600f, 420f, 190f, Paint().apply { color = 0x66FFFFFF })
        }
        val file = File.createTempFile("photo", ".jpg", context.cacheDir)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return runBlocking { store.import(Uri.fromFile(file))!! }.also { Thumbs.load(store, it) }
    }

    // A status bar and the tall three-button navigation bar: the least room the app has to work with.
    private val insets = WindowInsets(top = 28.dp, bottom = 48.dp)

    private class Written(override val field: TextFieldValue, override val date: LocalDate) : DayText {
        override val words = Glyph.words(field.text)
        override val ready = true
        override val problem = null
        override fun onChange(value: TextFieldValue) = Unit
    }

    /** Uses the app's own frame, so the bar is exactly where the app puts it. */
    private fun shoot(
        name: String, tab: Tab? = Tab.Today, ready: () -> Boolean = { true }, before: () -> Unit = {}, content: @Composable (room: Dp) -> Unit,
    ) {
        compose.setContent {
            YearglyphTheme {
                CompositionLocalProvider(LocalPhotos provides store) {
                    AppFrame(tab ?: Tab.Today, {}, bar = tab != null, insets = insets, content = content)
                }
            }
        }
        compose.waitUntil(20_000) { ready() }
        repeat(3) { Thread.sleep(80); compose.waitForIdle() } // The finished bitmap still has to reach the main thread.
        before()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    private fun pictures() = listOf(photo(0xFF24324A, 0xFFD9A15B), photo(0xFF54301F, 0xFF101418), photo(0xFF8FA9C4, 0xFF2B3A2C))
    private fun full() = Day(first, story, 0.82, 0.7, pictures(), evening, evening)

    @Composable
    private fun Page(day: Day, room: Dp, writing: Boolean = false, today: LocalDate = first, back: String? = null, yesterday: LocalDate? = null, copying: Copying? = null, modifier: Modifier = Modifier, space: WindowInsets = insets, keyboard: Dp = 0.dp) =
        DayScreen(
            DayUi(day.date, today, day.photos, day.moodX, copying = copying, canAdd = copying == null, yesterday = yesterday, back = back),
            Written(TextFieldValue(day.text, TextRange(day.text.length)), day.date),
            { if (day.isEmpty) null else savedLine(day.editedAt, today) }, DayActions(), writing, modifier, room, space, ime = WindowInsets(bottom = keyboard),
        )

    private fun day(name: String, day: Day, tab: Tab = Tab.Today, before: () -> Unit = {}) = shoot(name, tab, before = before) { Page(day, it) }

    private fun assertClearOfTheBar() {
        val line = compose.onNodeWithText("Saved", substring = true).getBoundsInRoot()
        val bar = compose.onNodeWithText("Settings").onParent().getBoundsInRoot()
        assertTrue("saved line ends at ${line.bottom}, bar starts at ${bar.top}", line.bottom <= bar.top)
    }

    @Test fun todayEmpty() = day("today-empty", Day(first))
    @Test fun todayLate() = shoot("today-late") { Page(Day(first), it, yesterday = first.minusDays(1)) }
    @Test fun todayFull() = day("today-full", full())
    @Test fun todayOnePhoto() = full().let { day("today-one-photo", it.copy(text = "Snow on the hill.", photos = it.photos.take(1), moodX = 0.1)) }
    @Test fun todayTwoPhotos() = full().let { day("today-two-photos", it.copy(text = "Snow on the hill.", photos = it.photos.take(2), moodX = null, moodY = null)) }

    @Test fun todayShort() = day("today-short", full().copy(text = "Tea on the castle hill, and the first boats of the year."))
        .also { assertClearOfTheBar() } // Without any scrolling.

    @Test fun todayEnd() = day("today-full-end", full().copy(text = "$story $story"), before = {
        repeat(3) { compose.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.1f) } }
    }).also { assertClearOfTheBar() }

    @Test fun addingTwo() {
        val day = full().let { it.copy(text = "Two on their way.", photos = it.photos.take(1)) }
        shoot("today-adding") { Page(day, it, copying = Copying(first, 2)) }
        compose.onAllNodesWithText("Adding").assertCountEquals(1)
        Unit
    }

    private fun writing(name: String, day: Day, keyboard: Dp = 290.dp) = shoot(name, tab = null) {
        Column {
            Page(day, it, writing = true, modifier = Modifier.weight(1f), space = WindowInsets(top = 28.dp))
            Box(Modifier.fillMaxWidth().height(keyboard).background(Panel)) // Stands in for the keyboard.
        }
    }

    @Test fun writingLong() = writing("writing", full().copy(text = "$story $story"))
    @Test fun writingNew() = writing("writing-new", Day(first))
    @Test @Config(qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f) fun writingLargeText() = writing("writing-text-200", full(), 250.dp)
    @Test @Config(qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f) fun largeText() = day("text-200", full())
    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun landscape() = day("today-landscape", full())
    /** The bars and the keyboard once left no room for the line being written. */
    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun writingLandscape() {
        shoot("writing-landscape", tab = null) { Page(full(), 0.dp, writing = true, space = WindowInsets(top = 24.dp), keyboard = 200.dp) }
        val top = compose.onNodeWithText("Done").getBoundsInRoot().bottom
        val bottom = minOf(160.dp, compose.onNodeWithText("Good day").getUnclippedBoundsInRoot().top)
        assertTrue("Only ${bottom - top} left to write in", bottom - top >= 48.dp)
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun yearLandscape() = board("year-landscape", year(200, LocalDate.of(2027, 7, 20), pictures()), start = YearStart(year = true))
    @Test @Config(qualifiers = "w320dp-h533dp-hdpi") fun smallScreen() = day("today-small", full())

    @Test fun pastDay() = shoot("past-day", Tab.Year) {
        Page(full().copy(date = LocalDate.of(2027, 3, 28), moodX = 0.1, text = "A hard one."), it, today = LocalDate.of(2027, 4, 1), back = "Year")
    }.also { assertClearOfTheBar() }

    @Test fun moodPad() = shoot("mood-pad", tab = null) { MoodPad("HOW WAS\nTODAY?", null, {}, {}, {}, sliders = false) }

    @Test fun moodPadGood() = shoot("mood-pad-good", tab = null) { MoodPad("HOW WAS\nTODAY?", 0.8 to 0.75, {}, {}, {}, sliders = false) }

    @Test fun moodPadSliders() = shoot("mood-pad-sliders", tab = null) { MoodPad("HOW WAS\nTODAY?", 0.2 to 0.5, {}, {}, {}, sliders = true) }

    /** [count] written days ending on [last], with a few gaps and a photo now and then. */
    private fun year(count: Int, last: LocalDate, pictures: List<String> = emptyList()): List<Day> = (0 until count).map { i ->
        val date = last.minusDays((count - 1 - i).toLong())
        val mood = if (i % 9 == 4) null else 0.5 + 0.5 * sin(i / 11.0) * cos(i * 1.7)
        Day(
            date, if (i % 4 == 0) story else "Walked home the long way. " + "word ".repeat(i * 37 % 230), mood, mood,
            if (pictures.isEmpty() || i % 3 == 1) emptyList() else List(1 + i % 3) { pictures[(i + it) % pictures.size] }, 1, 1,
        )
    }

    private fun board(name: String, days: List<Day>, today: LocalDate = days.last().date, start: YearStart = YearStart(), list: Boolean = false) {
        Board.clear()
        Months.clear()
        shoot(name, Tab.Year, ready = { list || if (start.year) Board.last?.days == days else Months.size > 0 }) {
            YearScreen(days, today, { _, _, _ -> }, it, insets, list, start)
        }
    }

    private val second = LocalDate.of(2027, 1, 2)
    private val march = LocalDate.of(2027, 3, 1)
    private val silvester = LocalDate.of(2027, 12, 31)

    @Test fun monthTwo() = board("month-2", year(2, second, pictures()))
    @Test fun monthSixty() = board("month-60", year(60, march, pictures()), start = YearStart(chosen = LocalDate.of(2027, 2, 15)))
    @Test fun monthAll() = board("month-365", year(365, silvester, pictures()))
    @Test fun monthPhotos() = board("month-photos", year(365, silvester, pictures()), start = YearStart(photos = true))
    @Test fun monthNothing() = board("month-nothing", year(40, LocalDate.of(2027, 2, 20), pictures()), LocalDate.of(2027, 2, 24), YearStart(chosen = LocalDate.of(2027, 2, 22)))
    @Test @Config(qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f) fun monthLargeText() = board("month-text-200", year(60, march, pictures()))
    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun monthLandscape() = board("month-landscape", year(60, LocalDate.of(2027, 3, 17), pictures()))
    @Test @Config(qualifiers = "w320dp-h533dp-hdpi") fun monthSmall() = board("month-small", year(60, march, pictures()))

    @Test fun yearTwo() = board("year-2", year(2, second), start = YearStart(year = true))
    @Test fun yearSixty() = board("year-60", year(60, march), start = YearStart(year = true))
    @Test fun yearAll() = board("year-365", year(365, silvester), start = YearStart(year = true))
    @Test fun yearPhotos() = board("year-photos", year(365, silvester, pictures()), start = YearStart(year = true, photos = true))
    @Test fun yearTouched() = board("year-touched", year(200, LocalDate.of(2027, 7, 20), pictures()), start = YearStart(year = true, touching = LocalDate.of(2027, 5, 21)))
    @Test fun yearForTalkBack() = board("year-list", year(200, LocalDate.of(2027, 7, 20)), list = true)
    @Test @Config(qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f) fun yearLargeText() = board("year-text-200", year(200, LocalDate.of(2027, 7, 20)), start = YearStart(year = true))

    @Test fun settings() = shoot("settings", Tab.Settings) {
        SettingsScreen(BackupState.Asking(listOf(first, first.plusDays(3)), 12), {}, {}, {}, {}, {}, it, insets)
    }

    @Test fun viewer() = pictures().let { ids ->
        shoot("photo", tab = null, ready = { compose.onAllNodesWithContentDescription("Photo 2 of 3").fetchSemanticsNodes().isNotEmpty() }) {
            PhotoViewerContent(ids, ids[1], true, {}, {}, {}, {})
        }
    }
}
