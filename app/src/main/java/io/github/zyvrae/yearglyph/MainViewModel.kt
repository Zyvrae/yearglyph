package io.github.zyvrae.yearglyph

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.DayEditor
import io.github.zyvrae.yearglyph.data.lateNightYesterday
import io.github.zyvrae.yearglyph.ui.Tab
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    app: Application,
    private val saved: SavedStateHandle,
) : AndroidViewModel(app) {
    private val scope = (app as App).scope
    val journal = (app as App).journal

    /** Replaced in tests. */
    internal var now: () -> LocalDateTime = LocalDateTime::now

    var today: LocalDate by mutableStateOf(now().toLocalDate())
        private set
    var yesterday: LocalDate? by mutableStateOf(lateNightYesterday(now()))
        private set
    var tab by mutableStateOf(saved.get<String>("tab")?.let(Tab::valueOf) ?: Tab.Today)
        private set

    /** True while the Year tab shows one day in place of the board. */
    var dayFromYear by mutableStateOf(saved["fromYear"] ?: false)
        private set
    var editor by mutableStateOf(newEditor(saved.get<String>("date")?.let(LocalDate::parse) ?: today))
        private set
    var copying by mutableIntStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    /** Set by the screen: while the keyboard is open, midnight must not pull the page away. */
    var writing = false

    val day: StateFlow<Day> = snapshotFlow { editor.date }
        .flatMapLatest(journal::watch)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Day(editor.date))

    val days: StateFlow<List<Day>> =
        journal.days.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { editor.load() }
        viewModelScope.launch {
            while (true) {
                delay(15_000)
                checkDate()
            }
        }
    }

    private fun newEditor(date: LocalDate) = DayEditor(date, journal, scope)

    fun checkDate() {
        val moment = now()
        yesterday = lateNightYesterday(moment)
        val date = moment.toLocalDate()
        if (date == today || (writing && editor.date == today)) return
        val wasToday = editor.date == today
        today = date
        if (wasToday) open(date)
    }

    fun select(to: Tab) {
        setTab(to, false)
        if (to == Tab.Today) open(today)
    }

    fun openFromYear(date: LocalDate) {
        if (date > today) return
        if (date == today) return select(Tab.Today)
        setTab(Tab.Year, true)
        open(date)
    }

    fun openYesterday() {
        yesterday?.let(::open)
    }

    fun back() = if (tab == Tab.Year) setTab(Tab.Year, false) else select(Tab.Today)

    private fun setTab(to: Tab, fromYear: Boolean) {
        tab = to
        dayFromYear = fromYear
        saved["tab"] = to.name
        saved["fromYear"] = fromYear
    }

    private fun open(date: LocalDate) {
        message = null
        if (editor.date == date) return
        val old = editor
        val new = newEditor(date)
        editor = new
        saved["date"] = if (date == today) null else date.toString()
        viewModelScope.launch {
            old.flush()
            new.load()
        }
    }

    fun leaving() = editor.flushBlocking()

    /** After an import the text on screen may have been replaced. */
    suspend fun reload() {
        val new = newEditor(editor.date)
        new.load()
        editor = new
    }

    // The date travels through the photo picker in saved state: a phone short of memory may close the app meanwhile.
    private var pickingFor: String?
        get() = saved["pickDate"]
        set(value) { saved["pickDate"] = value }
    private var replacing: String?
        get() = saved["pickReplace"]
        set(value) { saved["pickReplace"] = value }

    fun aboutToPick(replace: String?) {
        pickingFor = editor.date.toString()
        replacing = replace
    }

    fun picked(uris: List<Uri>) {
        val date = pickingFor?.let(LocalDate::parse) ?: return
        val old = replacing
        pickingFor = null
        replacing = null
        if (uris.isEmpty()) return
        message = null
        scope.launch {
            val failed = if (old != null) {
                if (journal.replacePhoto(date, old, uris.first())) 0 else 1
            } else {
                copying = uris.size
                try { journal.addPhotos(date, uris) } finally { copying = 0 }
            }
            if (failed > 0) message = if (failed == 1) "One photo could not be added." else "$failed photos could not be added."
        }
    }

    fun removePhoto(id: String) {
        val date = editor.date
        scope.launch { journal.removePhoto(date, id) }
    }

    fun setMood(mood: Pair<Double, Double>?) {
        val date = editor.date
        scope.launch { journal.saveMood(date, mood) }
    }
}
