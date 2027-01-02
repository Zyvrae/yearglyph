package io.github.zyvrae.yearglyph.data

import android.util.Log
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.zyvrae.yearglyph.glyph.Glyph
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What one day holds at most, in characters. A longer one could not be read back from the database. */
const val MAX_TEXT = 200_000

/** The words of one day as the page shows them. */
interface DayText {
    val date: LocalDate
    val field: TextFieldValue
    val words: Int
    val ready: Boolean
    /** What to say when something is wrong, or null. */
    val problem: String?
    fun onChange(value: TextFieldValue)
}

/**
 * Owns the text of one date while it is on screen. Text always belongs to the date the editor was opened
 * for, even if midnight passes while writing.
 *
 * [scope] must not use the main thread: [flushBlocking] waits for it there.
 */
@Stable
class DayEditor(
    override val date: LocalDate,
    private val journal: Journal,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) : DayText {
    override var field by mutableStateOf(TextFieldValue())
        private set

    /** Typing is allowed only after the stored text is here, so it can never be overwritten by an empty field. */
    override var ready by mutableStateOf(false)
        private set
    override var problem by mutableStateOf<String?>(null)
        private set

    /** True while these words are nowhere but here. */
    val unsaved get() = dirty || saving.isLocked

    /** Counted away from the main thread and only after a short pause, because a day can be long. */
    override var words by mutableIntStateOf(0)
        private set
    private var counter: Job? = null

    @Volatile private var dirty = false
    private var dirtySince = 0L
    private var timer: Job? = null
    private val saving = Mutex()

    /** Keeps trying, because nobody may type until the stored words are here. Does nothing once they are. */
    suspend fun load() {
        while (!ready) {
            try {
                // Never while a save is under way: it would bring back the words from before it.
                saving.withLock {
                    if (!dirty) field = journal.day(date).text.let { TextFieldValue(it, TextRange(it.length)) }
                }
                words = Glyph.words(field.text)
                problem = null
                ready = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("yearglyph", "Could not read", e)
                problem = "This day could not be read. Trying again."
                delay(RETRY)
            }
        }
    }

    /** Stops typing for a moment, while an import may replace this day. [load] lets it go on. */
    fun hold() {
        ready = false
    }

    override fun onChange(value: TextFieldValue) {
        if (!ready) return
        val changed = value.text != field.text
        val tooLong = value.text.length > MAX_TEXT && value.text.length > field.text.length
        field = if (tooLong) fitting(value) else value
        if (!changed) return
        problem = if (tooLong) DAY_FULL else null
        counter?.cancel()
        counter = scope.launch {
            delay(COUNT_PAUSE)
            words = Glyph.words(field.text)
        }
        if (!dirty) dirtySince = clock()
        dirty = true
        // Wait for a pause, but not for ever: somebody who never stops typing is saved as well.
        val longest = (dirtySince + MAX_WAIT - clock()).coerceAtLeast(0)
        saveAfter(minOf(PAUSE, longest))
    }

    /** As much of what was typed or pasted as there is room for. Words that were there before always stay. */
    private fun fitting(value: TextFieldValue): TextFieldValue {
        val old = field.text
        val new = value.text
        val start = old.commonPrefixWith(new).length
        val end = old.drop(start).commonSuffixWith(new.drop(start)).length
        val rest = new.length - start - end
        var room = (MAX_TEXT - start - end).coerceIn(0, rest)
        if (room in 1..<rest && new[start + room - 1].isHighSurrogate()) room-- // Never half an emoji.
        return TextFieldValue(new.take(start + room) + new.takeLast(end), TextRange(start + room))
    }

    /** False if the words could not be stored. Words typed in the meantime are no failure. */
    suspend fun flush(): Boolean = withContext(NonCancellable) {
        saving.withLock {
            if (!dirty) return@withLock true
            dirty = false // Before reading the text: a key pressed during the save marks it again.
            try {
                journal.saveText(date, field.text)
                if (!dirty && problem != DAY_FULL) problem = null
                true
            } catch (e: Exception) {
                Log.e("yearglyph", "Could not save", e)
                dirty = true
                problem = if (journal.photos.isFull) "The phone is full. Not saved yet." else "Not saved yet. Trying again."
                saveAfter(RETRY)
                false
            }
        }
    }

    /** For leaving the app: returns once the text is on disk. */
    fun flushBlocking() {
        if (dirty || saving.isLocked) runBlocking { flush() }
    }

    private fun saveAfter(millis: Long) {
        timer?.cancel()
        timer = scope.launch {
            delay(millis)
            flush()
        }
    }

    companion object {
        const val DAY_FULL = "This day is full. Not everything was added."
        const val PAUSE = 500L
        const val COUNT_PAUSE = 120L
        const val MAX_WAIT = 3_000L
        const val RETRY = 2_000L
    }
}

/** Hands out editors. One that still holds unsaved words is handed out again, so nobody writes beside it. */
class Editors(private val journal: Journal, private val scope: CoroutineScope) {
    private val given = HashMap<LocalDate, DayEditor>()

    @Synchronized fun of(date: LocalDate): DayEditor {
        given.values.removeAll { !it.unsaved && it.date != date }
        given[date]?.takeIf { it.unsaved && it.ready }?.let { return it }
        return DayEditor(date, journal, scope).also { given[date] = it }
    }
}
