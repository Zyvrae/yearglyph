package io.github.zyvrae.yearglyph

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.zyvrae.yearglyph.data.Backup
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.DayEditor
import io.github.zyvrae.yearglyph.data.MAX_PHOTOS
import io.github.zyvrae.yearglyph.data.Refused
import io.github.zyvrae.yearglyph.data.lateNightYesterday
import io.github.zyvrae.yearglyph.ui.BackupState
import io.github.zyvrae.yearglyph.ui.Copying
import io.github.zyvrae.yearglyph.ui.Tab
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What may have been left open on top of a day when the app was closed. */
private val LEFT_OPEN = listOf("mood", "viewDate", "pickDate", "writing")

/** Something to say on the page of one day. */
data class Notice(val date: LocalDate, val text: String)

/** A photo open on top of the day it belongs to. */
data class OpenPhoto(val date: LocalDate, val id: String)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    app: Application,
    private val saved: SavedStateHandle,
) : AndroidViewModel(app) {
    private val scope = (app as App).scope
    val journal = (app as App).journal

    /** Replaced in tests. */
    internal var now: () -> LocalDateTime = LocalDateTime::now

    // What lies open on top of a day, with the date it was opened for. Kept in saved state, because a phone
    // short of memory may close the app while the photo picker is in front. Until all of it is closed, neither
    // midnight nor 3:00 changes the day.
    var moodFor: LocalDate? by mutableStateOf(date("mood"))
        private set
    var viewing: OpenPhoto? by mutableStateOf(date("viewDate")?.let { day -> saved.get<String>("viewPhoto")?.let { OpenPhoto(day, it) } })
        private set
    private var pickingFor: LocalDate?
        get() = date("pickDate")
        set(value) { saved["pickDate"] = value?.toString() }
    private val covered get() = moodFor != null || viewing != null || pickingFor != null || writingOn != null ||
        (opened != null && opened === editor)

    var today: LocalDate by mutableStateOf(date("today").takeIf { LEFT_OPEN.any { saved.get<String>(it) != null } } ?: now().toLocalDate())
        private set
    var yesterday: LocalDate? by mutableStateOf(lateNightYesterday(now()))
        private set
    var tab by mutableStateOf(saved.get<String>("tab")?.let(Tab::valueOf) ?: Tab.Today)
        private set

    /** The day on the Today page: today, or yesterday late at night. */
    var editor by mutableStateOf(newEditor(date("date") ?: today))
        private set

    /** A day opened from the Year page, lying on top of it. It shares [editor] when both are the same day. */
    var opened by mutableStateOf(date("opened")?.let { if (it == editor.date) editor else newEditor(it) })
        private set

    /** The day whose writing page is open. */
    var writingOn: LocalDate? by mutableStateOf(date("writing"))
        private set
    var copying by mutableStateOf<Copying?>(null)
        private set

    /** One pick at a time: the next may start when every photo of the last has arrived. */
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf<Notice?>(null)
        private set

    /** All days, for the Year page. It rests while somebody writes: nobody can see it then. */
    val days: StateFlow<List<Day>> = snapshotFlow { writingOn != null }
        .flatMapLatest { if (it) emptyFlow() else journal.days }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        saved["today"] = today.toString()
        viewModelScope.launch {
            editor.load()
            opened?.takeIf { it !== editor }?.load()
        }
        viewModelScope.launch {
            while (true) {
                delay(15_000)
                checkDate()
            }
        }
    }

    private fun date(key: String): LocalDate? = saved.get<String>(key)?.let(LocalDate::parse)

    private fun newEditor(date: LocalDate) = getApplication<App>().editors.of(date)

    fun checkDate() {
        // Never pull the page away from somebody who is writing, or from under something that is open on it.
        if (covered) return
        val moment = now()
        yesterday = lateNightYesterday(moment)
        val date = moment.toLocalDate()
        if (date != today) {
            val wasToday = editor.date == today
            today = date
            saved["today"] = date.toString()
            if (wasToday) return open(date)
        }
        // A night spent on yesterday's page ends at 3:00: in the morning the app opens on today.
        if (editor.date != today && yesterday == null) open(today)
    }

    /** Back on screen. In the morning, whatever was left open on last night's page is closed first. */
    fun resumed() {
        val moment = now()
        if (moment.toLocalDate() != today && pickingFor == null && lateNightYesterday(moment) == null) {
            moodFor = null
            saved["mood"] = null
            viewing = null
            saved["viewDate"] = null
            saved["viewPhoto"] = null
            if (opened === editor) {
                opened = null
                saved["opened"] = null
            }
            writingOn = null
            saved["writing"] = null
        }
        checkDate()
    }

    fun select(to: Tab) {
        if (to != tab) goTo(to)
        if (to == Tab.Today) open(today)
    }

    /** The finger let go and the pages came to rest on [to]. */
    fun settled(to: Tab) {
        if (to != tab) select(to)
    }

    fun openYesterday() {
        yesterday?.let(::open)
    }

    fun openFromYear(date: LocalDate) {
        // A day after today opens only if it has been written: the clock may have been set back since.
        if (date > today && days.value.none { it.date == date } || opened?.date == date) return
        goTo(Tab.Year)
        val old = opened
        val new = if (date == editor.date) editor else newEditor(date)
        opened = new
        saved["opened"] = date.toString()
        change(old, new.takeIf { it !== editor })
    }

    fun closeDay() {
        val old = opened ?: return
        opened = null
        saved["opened"] = null
        change(old, null)
        checkDate()
    }

    fun write(date: LocalDate) {
        writingOn = date
        saved["writing"] = date.toString()
    }

    fun doneWriting() {
        writingOn = null
        saved["writing"] = null
        checkDate()
    }

    private fun goTo(to: Tab) {
        tab = to
        saved["tab"] = to.name
    }

    private fun open(date: LocalDate) {
        notice = null
        if (editor.date == date) return
        val old = editor
        val new = opened?.takeIf { it.date == date } ?: newEditor(date)
        editor = new
        saved["date"] = if (date == today) null else date.toString()
        change(old, new.takeIf { it !== opened })
    }

    private var changing: Job? = null

    /** Not tied to this screen: the old text must be saved whatever happens, and before the same day is read again. */
    private fun change(old: DayEditor?, new: DayEditor?) {
        val before = changing
        changing = scope.launch {
            before?.join()
            old?.flush()
            new?.load()
        }
    }

    fun leaving() {
        editor.flushBlocking()
        opened?.flushBlocking()
    }

    fun openMood(date: LocalDate) {
        moodFor = date
        saved["mood"] = moodFor.toString()
    }

    fun closeMood() {
        moodFor = null
        saved["mood"] = null
        checkDate()
    }

    fun view(date: LocalDate, id: String) {
        viewing = OpenPhoto(date, id)
        saved["viewDate"] = date.toString()
        saved["viewPhoto"] = id
    }

    fun closePhoto() {
        viewing = null
        saved["viewDate"] = null
        saved["viewPhoto"] = null
        checkDate()
    }

    private var replacing: String?
        get() = saved["pickReplace"]
        set(value) { saved["pickReplace"] = value }

    /** False while photos are still being copied: then no picker may open. */
    fun aboutToPick(date: LocalDate, replace: String?): Boolean {
        if (busy || pickingFor != null) return false
        pickingFor = date
        replacing = replace
        return true
    }

    fun picked(uris: List<Uri>) {
        val date = pickingFor ?: return
        val old = replacing
        pickingFor = null
        replacing = null
        checkDate()
        if (uris.isEmpty()) return
        notice = null
        busy = true
        scope.launch {
            val failed = try {
                if (old != null) {
                    if (journal.replacePhoto(date, old, uris.first())) 0 else 1
                } else {
                    // A fixed number of places, so each photo that arrives takes one and the rest count down.
                    copying = Copying(date, minOf(MAX_PHOTOS, journal.day(date).photos.size + uris.size))
                    journal.addPhotos(date, uris) { copying = copying?.let { it.copy(places = it.places - 1) } }
                }
            } catch (e: Exception) {
                Log.e("yearglyph", "Could not add photos", e)
                uris.size
            } finally {
                copying = null
                busy = false
            }
            if (failed > 0) notice = Notice(date, (if (failed == 1) "One photo could not be added." else "$failed photos could not be added.") + why())
        }
    }

    fun removePhoto(date: LocalDate, id: String) {
        copying = copying?.let { if (it.date == date) it.copy(places = it.places - 1) else it }
        trying(date, "The photo could not be removed.") { journal.removePhoto(date, id) }
    }

    fun setMood(date: LocalDate, mood: Pair<Double, Double>?) {
        trying(date, "The mood could not be saved.") { journal.saveMood(date, mood) }
    }

    private fun why() = if (journal.photos.isFull) " The phone is full." else ""

    private fun trying(date: LocalDate, otherwise: String, work: suspend () -> Unit) {
        notice = null
        scope.launch {
            try {
                work()
            } catch (e: Exception) {
                Log.e("yearglyph", otherwise, e)
                notice = Notice(date, otherwise + why())
            }
        }
    }

    // Backup

    private val backup = Backup(journal, File(app.filesDir, "staging"))
    private var incoming: Backup.Incoming? = null
    var backupState by mutableStateOf<BackupState>(BackupState.Idle)
        private set

    fun export(to: Uri?) {
        if (to == null) return
        working("Exporting. Keep the app open.") {
            flushAll()
            val resolver = getApplication<Application>().contentResolver
            val done = try {
                val out = resolver.openOutputStream(to, "wt") ?: throw IOException("No output")
                val written = backup.export(out, System.currentTimeMillis())
                backup.check(resolver.openInputStream(to) ?: throw IOException("No way to read it back"), written)
                written
            } catch (e: Exception) {
                // Half a backup must not be mistaken for a whole one.
                try { DocumentsContract.deleteDocument(resolver, to) } catch (_: Exception) { }
                throw Refused("The export did not finish, so it was thrown away. Check the free space or choose another place, then try again.", e)
            }
            "Exported and checked: ${count(done.days, "day")} and ${count(done.photos, "photo")}." + missing(done.missingPhotos)
        }
    }

    fun import(from: Uri?) {
        if (from == null) return
        working("Reading the backup") {
            flushAll()
            val input = try {
                getApplication<Application>().contentResolver.openInputStream(from) ?: throw IOException("No data")
            } catch (e: Exception) { // Also a SecurityException, or a cloud file without a connection.
                throw Refused("This file could not be opened.", e)
            }
            val read = backup.read(input)
            if (read.existing.isEmpty()) return@working finish(read, false)
            incoming = read
            backupState = BackupState.Asking(read.existing, read.size)
            null
        }
    }

    fun answerImport(replace: Boolean) {
        val read = incoming ?: return
        incoming = null
        working("Importing") { finish(read, replace) }
    }

    fun cancelImport() {
        incoming = null
        backupState = BackupState.Done("Nothing was changed.")
        scope.launch(Dispatchers.IO) { backup.discard() }
    }

    private suspend fun finish(read: Backup.Incoming, replace: Boolean): String {
        // The days on screen may be replaced: nobody types until their new words are here.
        val onScreen = withContext(Dispatchers.Main) { setOfNotNull(editor, opened).onEach { it.hold() } }
        val written = try {
            flushAll()
            backup.apply(read, replace)
        } finally {
            onScreen.forEach { it.load() }
        }
        return "Imported ${count(written, "day")}." + missing(read.missingPhotos)
    }

    private suspend fun flushAll() {
        for (each in setOfNotNull(editor, opened)) {
            if (!each.flush()) throw Refused("Your last words could not be saved, so this was stopped." + why())
        }
    }

    private fun working(what: String, job: suspend () -> String?) {
        backupState = BackupState.Working(what)
        scope.launch(Dispatchers.IO) {
            try {
                job()?.let { backupState = BackupState.Done(it) }
            } catch (e: Throwable) { // Running out of memory is an error, not an exception.
                Log.e("yearglyph", what, e)
                backupState = BackupState.Done((e as? Refused)?.message ?: "Something went wrong. Nothing was changed.")
            }
        }
    }

    private fun count(n: Int, what: String) = if (n == 1) "1 $what" else "$n ${what}s"
    private fun missing(n: Int) = if (n == 0) "" else " ${count(n, "photo")} could not be found."
}
