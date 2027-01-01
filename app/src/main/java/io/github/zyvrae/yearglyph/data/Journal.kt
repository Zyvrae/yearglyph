package io.github.zyvrae.yearglyph.data

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** The only way to change a day. Every change is a read, edit and write under one lock. */
class Journal(private val dao: JournalDao, val photos: PhotoStore, private val now: () -> Long) {
    private val lock = Mutex()

    val days: Flow<List<Day>> = combine(dao.watchEntries(), dao.watchPhotos(), ::join).distinctUntilChanged()

    fun watch(date: LocalDate): Flow<Day> =
        days.map { all -> all.find { it.date == date } ?: Day(date) }.distinctUntilChanged()

    suspend fun day(date: LocalDate): Day = lock.withLock { read(date) }

    suspend fun all(): List<Day> = lock.withLock { join(dao.allEntries(), dao.allPhotos()) }

    suspend fun saveText(date: LocalDate, text: String): Day = edit(date) { it.copy(text = text) }

    suspend fun saveMood(date: LocalDate, mood: Pair<Double, Double>?): Day =
        edit(date) { it.copy(moodX = mood?.first, moodY = mood?.second) }

    /** Copies the pictures in and returns how many could not be added. */
    suspend fun addPhotos(date: LocalDate, sources: List<Uri>): Int {
        var failed = 0
        for (source in sources) {
            val id = photos.import(source)
            if (id == null) {
                failed++
                continue
            }
            var added = false
            edit(date) { day ->
                added = day.photos.size < MAX_PHOTOS
                if (added) day.copy(photos = day.photos + id) else day
            }
            if (!added) {
                photos.delete(id)
                failed++
            }
        }
        return failed
    }

    /** The old picture is deleted only once the new one is safely stored. */
    suspend fun replacePhoto(date: LocalDate, old: String, source: Uri): Boolean {
        val id = photos.import(source) ?: return false
        var replaced = false
        edit(date) { day ->
            replaced = old in day.photos
            day.copy(photos = day.photos.map { if (it == old) id else it })
        }
        photos.delete(if (replaced) old else id)
        return replaced
    }

    suspend fun removePhoto(date: LocalDate, id: String) {
        edit(date) { it.copy(photos = it.photos - id) }
        photos.delete(id)
    }

    /** Writes imported days exactly as given, all or none, then clears the pictures they replaced. */
    suspend fun replaceDays(days: List<Day>) = lock.withLock {
        val old = days.flatMap { read(it.date).photos }
        dao.storeAll(days)
        old.forEach(photos::delete)
    }

    private suspend fun edit(date: LocalDate, change: (Day) -> Day): Day = lock.withLock {
        val before = read(date)
        val after = change(before)
        if (after == before) return@withLock before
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
