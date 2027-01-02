package io.github.zyvrae.yearglyph.data

import android.content.Context
import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

/** One row per local date. The date is ISO text (2027-01-01), so a change of time zone never moves an entry. */
@Entity(tableName = "entry")
data class EntryRow(
    @PrimaryKey val date: String,
    val text: String,
    @ColumnInfo(name = "mood_x") val moodX: Double?,
    @ColumnInfo(name = "mood_y") val moodY: Double?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "edited_at") val editedAt: Long,
)

@Entity(tableName = "photo", indices = [Index("date")])
data class PhotoRow(
    @PrimaryKey val id: String,
    val date: String,
    val position: Int,
)

@Dao
interface JournalDao {
    @Query("SELECT * FROM entry WHERE date = :date")
    suspend fun entry(date: String): EntryRow?

    @Query("SELECT * FROM photo WHERE date = :date ORDER BY position")
    suspend fun photos(date: String): List<PhotoRow>

    @Query("SELECT * FROM entry ORDER BY date")
    suspend fun allEntries(): List<EntryRow>

    @Query("SELECT * FROM photo ORDER BY date, position")
    suspend fun allPhotos(): List<PhotoRow>

    @Query("SELECT * FROM entry ORDER BY date")
    fun watchEntries(): Flow<List<EntryRow>>

    @Query("SELECT * FROM photo ORDER BY date, position")
    fun watchPhotos(): Flow<List<PhotoRow>>

    @Query("SELECT * FROM entry WHERE date = :date")
    fun watchEntry(date: String): Flow<EntryRow?>

    @Query("SELECT * FROM photo WHERE date = :date ORDER BY position")
    fun watchPhotosOf(date: String): Flow<List<PhotoRow>>

    @Upsert
    suspend fun put(entry: EntryRow)

    @Query("DELETE FROM entry WHERE date = :date")
    suspend fun deleteEntry(date: String)

    @Query("DELETE FROM photo WHERE date = :date")
    suspend fun deletePhotos(date: String)

    @Insert
    suspend fun insertPhotos(photos: List<PhotoRow>)

    /** Writes one whole day. An empty day is removed, so a blank entry never exists. */
    @Transaction
    suspend fun store(day: Day) {
        val date = day.date.toString()
        deletePhotos(date)
        if (day.isEmpty) {
            deleteEntry(date)
        } else {
            put(EntryRow(date, day.text, day.moodX, day.moodY, day.createdAt, day.editedAt))
            insertPhotos(day.photos.mapIndexed { i, id -> PhotoRow(id, date, i) })
        }
    }

    @Transaction
    suspend fun storeAll(days: List<Day>) = days.forEach { store(it) }
}

@Database(entities = [EntryRow::class, PhotoRow::class], version = 1)
abstract class JournalDb : RoomDatabase() {
    abstract fun dao(): JournalDao

    companion object {
        const val FILE = "yearglyph.db"

        fun open(context: Context, name: String = FILE): JournalDb =
            Room.databaseBuilder(context, JournalDb::class.java, name)
                .setDriver(AndroidSQLiteDriver())
                // One file with no write-ahead log: each save is fully on disk, and backups copy a complete database.
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
