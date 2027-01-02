package io.github.zyvrae.yearglyph

import android.content.Context
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zyvrae.yearglyph.data.DayEditor
import io.github.zyvrae.yearglyph.data.Journal
import io.github.zyvrae.yearglyph.data.JournalDb
import io.github.zyvrae.yearglyph.data.PhotoStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AutosaveTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val date = LocalDate.of(2027, 1, 1)
    private val dao = FakeDao()
    private val journal = Journal(dao, PhotoStore(context.contentResolver, context.filesDir)) { 1_000 }

    private fun TestScope.editor() = DayEditor(date, journal, backgroundScope) { currentTime }
    private fun DayEditor.type(text: String) = onChange(TextFieldValue(text))
    private fun stored() = dao.entries.value.find { it.date == date.toString() }?.text

    @Test fun savesHalfASecondAfterTypingStops() = runTest {
        val editor = editor().apply { load() }
        editor.type("Hel")
        advanceTimeBy(400)
        editor.type("Hello")
        advanceTimeBy(499); runCurrent()
        assertNull(stored())
        advanceTimeBy(1); runCurrent()
        assertEquals("Hello", stored())
        assertEquals(1, dao.writes)
    }

    @Test fun savesSomebodyWhoNeverStopsTyping() = runTest {
        val editor = editor().apply { load() }
        repeat(12) { editor.type("x".repeat(it + 1)); advanceTimeBy(300); runCurrent() }
        assertTrue(stored()!!.length >= 10)
    }

    @Test fun savesAtOnceWhenTheAppIsLeft() = runTest {
        val editor = editor().apply { load() }
        editor.type("Not yet saved")
        editor.flushBlocking()
        assertEquals("Not yet saved", stored())
    }

    @Test fun cannotOverwriteTextBeforeItIsLoaded() = runTest {
        journal.saveText(date, "Already here")
        val editor = editor()
        editor.type("x")
        editor.flush()
        assertEquals("Already here", stored())
        editor.load()
        assertEquals("Already here", editor.field.text)
    }

    @Test fun triesAgainAfterAFailedSave() = runTest {
        val editor = editor().apply { load() }
        dao.failing = true
        editor.type("Keep me")
        advanceTimeBy(600); runCurrent()
        assertNotNull(editor.problem)
        dao.failing = false
        advanceTimeBy(2_100); runCurrent()
        assertNull(editor.problem)
        assertEquals("Keep me", stored())
    }

    @Test fun anEmptyDayDoesNotExist() = runTest {
        journal.saveText(date, "Something")
        journal.saveText(date, "  \n")
        assertTrue(dao.entries.value.isEmpty())
        journal.saveMood(date, 0.2 to 0.8)
        assertEquals(1, dao.entries.value.size)
        journal.saveMood(date, null)
        assertTrue(dao.entries.value.isEmpty())
    }

    /** The same text through the real database, closed and opened again as after a killed app. */
    @Test fun textSurvivesReopeningTheDatabase() = runBlocking {
        fun journal(db: JournalDb) = Journal(db.dao(), journal.photos) { 1_000 }
        val db = JournalDb.open(context, "reopen.db")
        val editor = DayEditor(date, journal(db), CoroutineScope(Dispatchers.Default + Job()))
        editor.load()
        editor.type("New year 🎆 மகிழ்ச்சி")
        editor.flushBlocking()
        db.close()
        val again = JournalDb.open(context, "reopen.db")
        val day = journal(again).day(date)
        again.close()
        assertEquals("New year 🎆 மகிழ்ச்சி", day.text)
        assertEquals(1_000, day.createdAt)
    }
}
