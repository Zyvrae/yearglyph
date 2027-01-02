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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The words of one day as the page shows them. */
interface DayText {
    val date: LocalDate
    val field: TextFieldValue
    val words: Int
    val ready: Boolean
    val failed: Boolean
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
    override var failed by mutableStateOf(false)
        private set

    /** Counted away from the main thread and only after a short pause, because a day can be long. */
    override var words by mutableIntStateOf(0)
        private set
    private var counter: Job? = null

    @Volatile private var dirty = false
    private var dirtySince = 0L
    private var timer: Job? = null
    private val saving = Mutex()

    suspend fun load() {
        val text = journal.day(date).text
        if (!dirty) field = TextFieldValue(text, TextRange(text.length))
        words = Glyph.words(field.text)
        ready = true
    }

    override fun onChange(value: TextFieldValue) {
        if (!ready) return
        val changed = value.text != field.text
        field = value
        if (!changed) return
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

    suspend fun flush() = withContext(NonCancellable) {
        saving.withLock {
            if (!dirty) return@withLock
            dirty = false // Before reading the text: a key pressed during the save marks it again.
            try {
                journal.saveText(date, field.text)
                failed = false
            } catch (e: Exception) {
                Log.e("yearglyph", "Could not save", e)
                dirty = true
                failed = true
                saveAfter(RETRY)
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
        const val PAUSE = 500L
        const val COUNT_PAUSE = 120L
        const val MAX_WAIT = 3_000L
        const val RETRY = 2_000L
    }
}
