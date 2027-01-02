package io.github.zyvrae.yearglyph.data

import android.net.Uri
import android.util.Log
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The only way to change a day. Every change is a read, edit and write under one lock.
 *
 * In the app [context] must not be the main thread: leaving the app blocks that thread for a last save,
 * which would wait for ever if the lock were held by work that has to come back to it.
 */
class Journal(
    private val dao: JournalDao,
    val photos: PhotoStore,
    private val context: CoroutineContext = EmptyCoroutineContext,
    private val now: () -> Long,
) {
    private val lock = Mutex()

    private suspend fun <T> locked(work: suspend () -> T): T = withContext(context) { lock.withLock { work() } }

    val days: Flow<List<Day>> = combine(dao.watchEntries(), dao.watchPhotos(), ::join).distinctUntilChanged().patient()

    /** One day alone, so that saving it does not read the whole year again. */
    fun watch(date: LocalDate): Flow<Day> = date.toString().let { key ->
        combine(dao.watchEntry(key), dao.watchPhotosOf(key)) { entry, photos -> entry?.toDay(photos) ?: Day(date) }.distinctUntilChanged().patient()
    }

    /** A disk that cannot be read for a moment must not close the app. */
    private fun <T> Flow<T>.patient() = retryWhen { e, _ ->
        Log.e("yearglyph", "Could not read", e)
        delay(2_000)
        true
    }

    suspend fun day(date: LocalDate): Day = locked { read(date) }

    suspend fun all(): List<Day> = locked { join(dao.allEntries(), dao.allPhotos()) }

    suspend fun saveText(date: LocalDate, text: String): Day = edit(date) { it.copy(text = text) }

    suspend fun saveMood(date: LocalDate, mood: Pair<Double, Double>?): Day =
        edit(date) { it.copy(moodX = mood?.first, moodY = mood?.second) }

    /** Copies the pictures in and returns how many could not be added. [onFailed] is called for each of those. */
    suspend fun addPhotos(date: LocalDate, sources: List<Uri>, onFailed: () -> Unit = {}): Int {
        var failed = 0
        for (source in sources) {
            val id = photos.import(source)
            if (id == null) {
                failed++
                onFailed()
                continue
            }
            var added = false
            orDelete(id) {
                edit(date) { day ->
                    added = day.photos.size < MAX_PHOTOS
                    if (added) day.copy(photos = day.photos + id) else day
                }
            }
            if (!added) {
                photos.delete(id)
                failed++
                onFailed()
            }
        }
        return failed
    }

    /** The old picture is deleted only once the new one is safely stored. */
    suspend fun replacePhoto(date: LocalDate, old: String, source: Uri): Boolean {
        val id = photos.import(source) ?: return false
        var replaced = false
        orDelete(id) {
            edit(date) { day ->
                replaced = old in day.photos
                day.copy(photos = day.photos.map { if (it == old) id else it })
            }
        }
        photos.delete(if (replaced) old else id)
        return replaced
    }

    /** If [work] fails, no day knows the new picture [id], so its file must go. */
    private suspend fun orDelete(id: String, work: suspend () -> Unit) = try {
        work()
    } catch (e: Exception) {
        photos.delete(id)
        throw e
    }

    suspend fun removePhoto(date: LocalDate, id: String) {
        var removed = false
        edit(date) { day ->
            removed = id in day.photos
            day.copy(photos = day.photos - id)
        }
        // A photo that belongs to another day keeps its file.
        if (removed) photos.delete(id)
    }

    /** Writes imported days exactly as given, all or none, then clears the pictures they replaced. */
    suspend fun replaceDays(days: List<Day>) = locked {
        val old = days.flatMap { read(it.date).photos }
        dao.storeAll(days)
        old.forEach(photos::delete)
    }

    private suspend fun edit(date: LocalDate, change: (Day) -> Day): Day = locked {
        val before = read(date)
        val after = change(before)
        if (after == before) return@locked before
        val time = now()
        val stamped = after.copy(createdAt = if (before.isEmpty) time else before.createdAt, editedAt = time)
        dao.store(stamped)
        if (stamped.isEmpty) Day(date) else stamped
    }

    private suspend fun read(date: LocalDate): Day {
        val key = date.toString()
        return dao.entry(key)?.toDay(dao.photos(key)) ?: Day(date)
    }

    private fun join(entries: List<EntryRow>, photos: List<PhotoRow>): List<Day> {
        val byDate = photos.groupBy { it.date }
        return entries.map { it.toDay(byDate[it.date].orEmpty()) }
    }

    private fun EntryRow.toDay(photos: List<PhotoRow>) =
        Day(LocalDate.parse(date), text, moodX, moodY, photos.map { it.id }, createdAt, editedAt)
}
