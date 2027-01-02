package io.github.zyvrae.yearglyph

import io.github.zyvrae.yearglyph.data.EntryRow
import io.github.zyvrae.yearglyph.data.JournalDao
import io.github.zyvrae.yearglyph.data.PhotoRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeDao : JournalDao {
    val entries = MutableStateFlow(emptyList<EntryRow>())
    val pictures = MutableStateFlow(emptyList<PhotoRow>())
    @Volatile var failing = false
    var writes = 0
    @Volatile var refused = 0

    override suspend fun entry(date: String) = entries.value.find { it.date == date }
    override suspend fun photos(date: String) = pictures.value.filter { it.date == date }.sortedBy { it.position }
    override suspend fun allEntries() = entries.value
    override suspend fun allPhotos() = pictures.value
    override fun watchEntries() = entries
    override fun watchPhotos() = pictures
    override fun watchEntry(date: String) = entries.map { all -> all.find { it.date == date } }
    override fun watchPhotosOf(date: String) = pictures.map { all -> all.filter { it.date == date }.sortedBy { it.position } }
    override suspend fun put(entry: EntryRow) {
        if (failing) { refused++; error("disk full") }
        writes++
        entries.update { all -> (all.filter { it.date != entry.date } + entry).sortedBy { it.date } }
    }
    override suspend fun deleteEntry(date: String) = entries.update { all -> all.filter { it.date != date } }
    override suspend fun deletePhotos(date: String) = pictures.update { all -> all.filter { it.date != date } }
    override suspend fun insertPhotos(photos: List<PhotoRow>) = pictures.update { it + photos }
}
