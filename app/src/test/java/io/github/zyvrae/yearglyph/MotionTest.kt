package io.github.zyvrae.yearglyph

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The whole app, looked at frame by frame while it moves. */
@RunWith(AndroidJUnit4::class)
@Config(application = FullApp::class, qualifiers = "w360dp-h800dp-xhdpi")
class MotionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun open() {
        val day = LocalDate.of(2027, 7, 18)
        runBlocking { (compose.activity.application as FullApp).journal.saveText(day, "Walked by the river before breakfast, and somebody was singing by an open window.") }
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        compose.runOnUiThread { vm.now = { LocalDateTime.of(day, LocalTime.NOON) }; vm.checkDate() }
        compose.waitUntil(10_000) { vm.editor.ready && vm.editor.date == day }
        compose.mainClock.advanceTimeBy(2_000) // The neighbours are there.
        compose.waitForIdle()
    }

    private fun visit(vararg tabs: String) {
        for (tab in tabs) {
            compose.onAllNodes(hasText(tab) and isSelectable()).onLast().performClick()
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
        }
    }

    /** The pages once slid to the year and back, because the cursor asked to be seen. */
    @Test fun thePageStaysWhileWritingOpens() {
        open()
        visit("Year", "Settings", "Today")
        fun left() = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot().left
        val rest = left()
        assertEquals("Not quite on its place", 20f, rest.value, 0.1f)
        compose.mainClock.autoAdvance = false
        compose.onNode(hasSetTextAction()).performTouchInput { down(center); up() }
        repeat(40) { frame ->
            compose.mainClock.advanceTimeByFrame()
            assertEquals("Frame $frame", rest.value, left().value, 0.5f)
        }
    }
}
