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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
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
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.ui.AppFrame
import io.github.zyvrae.yearglyph.ui.BackupState
import io.github.zyvrae.yearglyph.ui.Board
import io.github.zyvrae.yearglyph.ui.Copying
import io.github.zyvrae.yearglyph.ui.DayActions
import io.github.zyvrae.yearglyph.ui.DayScreen
import io.github.zyvrae.yearglyph.ui.DayUi
import io.github.zyvrae.yearglyph.ui.LocalPhotos
import io.github.zyvrae.yearglyph.ui.MoodPad
import io.github.zyvrae.yearglyph.ui.Panel
import io.github.zyvrae.yearglyph.ui.PhotoViewerContent
import io.github.zyvrae.yearglyph.ui.SettingsScreen
import io.github.zyvrae.yearglyph.ui.Tab
import io.github.zyvrae.yearglyph.ui.Thumbs
import io.github.zyvrae.yearglyph.ui.YearScreen
import io.github.zyvrae.yearglyph.ui.YearglyphTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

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

    /** Uses the app's own frame, so the bar is exactly where the app puts it. */
    private fun shoot(
        name: String, tab: Tab? = Tab.Today, inset: Boolean = true, ready: () -> Boolean = { true },
        scrollToEnd: Boolean = false, content: @Composable (room: Dp) -> Unit,
    ) {
        compose.setContent {
            YearglyphTheme {
                CompositionLocalProvider(LocalPhotos provides store) {
                    AppFrame(
                        tab ?: Tab.Today, {}, bar = tab != null, fade = tab != Tab.Year || name.startsWith("past"),
                        insets = if (inset) insets else WindowInsets(), content = content,
                    )
                }
            }
        }
        if (scrollToEnd) repeat(2) { compose.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.1f) } }
        compose.waitUntil(20_000) { ready() }
        Thread.sleep(150) // The finished bitmap still has to reach the main thread.
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    private fun full() = Day(
        first, story, 0.82, 0.7,
        listOf(photo(0xFF24324A, 0xFFD9A15B), photo(0xFF54301F, 0xFF101418), photo(0xFF8FA9C4, 0xFF2B3A2C)), evening, evening,
    )

    private fun ui(day: Day, field: String = day.text) = DayUi(day, first, TextFieldValue(field, TextRange(field.length)))
    private val actions = DayActions(onMood = {})

    @Test fun todayEmpty() = shoot("today-empty") { DayScreen(ui(Day(first)), actions, false, room = it) }

    @Test fun todayFull() = full().let { day -> shoot("today-full") { DayScreen(ui(day), actions, false, room = it) } }

    private fun assertClearOfTheBar() {
        val line = compose.onNodeWithText("Saved", substring = true).getBoundsInRoot()
        val bar = compose.onNodeWithText("Settings").onParent().getBoundsInRoot()
        assertTrue("saved line ends at ${line.bottom}, bar starts at ${bar.top}", line.bottom <= bar.top - 40.dp)
    }

    @Test fun todayShort() = full().copy(text = "Tea on the castle hill, and the first boats of the year.").let { day ->
        shoot("today-short") { DayScreen(ui(day), actions, false, room = it) }
        assertClearOfTheBar() // Without any scrolling.
    }

    @Test fun todayEnd() = full().let { day ->
        shoot("today-full-end", scrollToEnd = true) { DayScreen(ui(day), actions, false, room = it) }
        assertClearOfTheBar()
    }

    @Test fun addingTwo() = full().let { day ->
        val one = day.copy(photos = day.photos.take(1))
        shoot("today-adding") { DayScreen(DayUi(one, first, TextFieldValue("Two on their way."), copying = Copying(first, 2), canAdd = false), actions, false, room = it) }
        compose.onAllNodesWithText("Adding").assertCountEquals(1)
        Unit
    }

    @Test fun keyboardOpen() = full().let { day ->
        shoot("keyboard-open", tab = null) {
            Column {
                DayScreen(ui(day), actions, true, Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(290.dp).background(Panel)) // Stands in for the keyboard.
            }
        }
    }

    @Test @Config(qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f)
    fun largeText() = full().let { day -> shoot("text-200") { DayScreen(ui(day), actions, false, room = it) } }

    @Test fun moodPad() = shoot("mood-pad", tab = null, inset = false) { MoodPad("HOW WAS\nTODAY?", null, {}, {}, {}, sliders = false) }

    @Test fun moodPadGood() = shoot("mood-pad-good", tab = null, inset = false) { MoodPad("HOW WAS\nTODAY?", 0.8 to 0.75, {}, {}, {}, sliders = false) }

    @Test fun moodPadSliders() = shoot("mood-pad-sliders", tab = null, inset = false) { MoodPad("HOW WAS\nTODAY?", 0.2 to 0.5, {}, {}, {}, sliders = true) }

    private fun year(count: Int, pictures: List<String> = emptyList()): List<Day> = (0 until count).map { i ->
        val date = first.plusDays(if (count == 1) 0 else i + i / 14L * 2)
        val mood = if (i % 9 == 4) null else 0.5 + 0.5 * sin(i / 11.0) * cos(i * 1.7)
        Day(
            date, "word ".repeat(1 + i * 37 % 230) + "end", mood, mood,
            if (pictures.isEmpty() || i % 3 == 1) emptyList() else listOf(pictures[i % pictures.size]), 1, 1,
        )
    }

    private fun board(name: String, days: List<Day>, photos: Boolean = false, touching: LocalDate? = null, list: Boolean = false) {
        val today = days.last().date
        Board.clear()
        shoot(name, Tab.Year, ready = { list || Board.last?.days == days }) { YearScreen(days, today, {}, list, photos, touching) }
    }

    @Test fun yearWithOne() = board("year-1", year(1))
    @Test fun yearWithTwoHundred() = board("year-200", year(200))
    @Test fun yearTouched() = board("year-touched", year(200), touching = LocalDate.of(2027, 5, 21))
    @Test fun yearForTalkBack() = board("year-list", year(200), list = true)
    @Test fun yearPhotos() = board(
        "year-photos",
        year(200, listOf(photo(0xFF24324A, 0xFFD9A15B), photo(0xFF54301F, 0xFF101418), photo(0xFF8FA9C4, 0xFF2B3A2C), photo(0xFFB0453A, 0xFF1B1B2B))),
        photos = true,
    )

    @Test @Config(qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f) fun yearLargeText() = board("year-text-200", year(200))

    @Test fun settings() = shoot("settings", Tab.Settings) {
        SettingsScreen(BackupState.Asking(listOf(first, first.plusDays(3)), 12), {}, {}, {}, {}, {})
    }

    @Test fun pastDay() = shoot("past-day", Tab.Year) {
        DayScreen(DayUi(full().copy(date = LocalDate.of(2027, 3, 28), moodX = 0.1), LocalDate.of(2027, 4, 1), TextFieldValue("A hard one."), back = "Year"), actions, false, room = it)
    }.also { assertClearOfTheBar() }

    @Test fun viewer() = photo(0xFF24324A, 0xFFD9A15B).let { id ->
        shoot("photo", tab = null, ready = { compose.onAllNodesWithContentDescription("Photo").fetchSemanticsNodes().isNotEmpty() }) {
            PhotoViewerContent(id, true, {}, {}, {})
        }
    }
}
