package io.github.zyvrae.yearglyph.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/** Its message is a sentence for the person. Any other error is technical and never shown. */
class Refused(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * One zip: `yearglyph.json` and a `photos` folder. Photos are stored byte for byte.
 * [staging] must be on the same disk as the photos, so that they can be moved rather than copied.
 */
class Backup(private val journal: Journal, private val staging: File) {
    class Exported(val days: Int, val photos: Int, val missingPhotos: Int)

    /** A backup that has been read and checked, but has changed nothing yet. */
    class Incoming internal constructor(
        internal val days: List<Pair<Day, List<File>>>, val existing: List<LocalDate>, val missingPhotos: Int, internal val incomplete: Set<LocalDate>,
    ) {
        val size get() = days.size
    }

    suspend fun export(out: OutputStream, exportedAt: Long): Exported {
        val days = journal.all()
        var photoCount = 0
        var missing = 0
        val files = ArrayList<Pair<String, File>>()
        val entries = JSONArray()
        for (day in days) {
            val names = JSONArray()
            day.photos.forEachIndexed { i, id ->
                val file = journal.photos.photo(id)
                if (file.exists()) {
                    val name = "photos/${day.date}-${i + 1}.jpg"
                    names.put(name)
                    files += name to file
                    photoCount++
                } else missing++
            }
            entries.put(
                JSONObject()
                    .put("date", day.date.toString())
                    .put("text", day.text)
                    .put("moodX", day.moodX ?: JSONObject.NULL)
                    .put("moodY", day.moodY ?: JSONObject.NULL)
                    .put("createdAt", day.createdAt)
                    .put("editedAt", day.editedAt)
                    .put("photos", names),
            )
        }
        val json = JSONObject().put("format", FORMAT).put("version", VERSION).put("exportedAt", exportedAt).put("entries", entries)
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON))
            zip.write(json.toString(2).toByteArray())
            zip.closeEntry()
            for ((name, file) in files) {
                // Stored as they are. Never use setLevel here: Android 11 writes a broken zip when the level changes midway.
                val crc = CRC32()
                file.inputStream().use { input -> CheckedInputStream(input, crc).copyTo(NOWHERE) }
                zip.putNextEntry(
                    ZipEntry(name).apply {
                        method = ZipEntry.STORED
                        size = file.length()
                        compressedSize = size
                        this.crc = crc.value
                    },
                )
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return Exported(days.size, photoCount, missing)
    }

    /** Reads a finished export from start to end. Every part carries a checksum, so damage throws [IOException]. */
    fun check(input: InputStream, exported: Exported) {
        var parts = 0
        ZipInputStream(input.buffered()).use { zip ->
            while (zip.nextEntry != null) {
                zip.copyTo(NOWHERE)
                parts++
            }
        }
        if (parts != exported.photos + 1) throw IOException("The export is incomplete")
    }

    /** Throws [IOException] with a sentence for the person if this is not a whole yearglyph backup. */
    suspend fun read(input: InputStream): Incoming {
        discard()
        staging.mkdirs()
        var json: String? = null
        // Names from the zip are only ever looked up here, never used as paths.
        val photos = HashMap<String, File>()
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == JSON) {
                        json = ByteArrayOutputStream().also { zip.copyAtMost(it, MAX_JSON, TOO_LARGE) }.toString("UTF-8")
                    } else if (!entry.isDirectory && entry.name.startsWith("photos/")) {
                        val file = File(staging, "${photos.size}.jpg")
                        file.outputStream().use { zip.copyAtMost(it, journal.photos.free() - KEEP_FREE, NO_ROOM) }
                        photos[entry.name] = file
                    }
                }
            }
            val root = JSONObject(json ?: throw Refused(NOT_OURS))
            if (root.optString("format") != FORMAT) throw Refused(NOT_OURS)
            if (root.getInt("version") > VERSION) throw Refused("This backup comes from a newer yearglyph. Update the app first.")
            val existing = journal.all().associateBy { it.date }
            var missing = 0
            val incomplete = HashSet<LocalDate>()
            val list = root.getJSONArray("entries")
            val days = List(list.length()) { i ->
                val item = list.getJSONObject(i)
                val names = item.getJSONArray("photos").let { a -> List(a.length()) { a.getString(it) } }.take(MAX_PHOTOS)
                val date = LocalDate.parse(item.getString("date")).also { require(it.year in 1900..2999) }
                val text = item.getString("text").also { require(it.length <= MAX_TEXT * 3) }
                val files = names.mapNotNull { name -> photos.remove(name) }
                if (files.size < names.size) {
                    missing += names.size - files.size
                    incomplete += date
                }
                val x = item.mood("moodX")
                val y = item.mood("moodY")
                Day(
                    date, text,
                    x.takeIf { y != null }, y.takeIf { x != null },
                    emptyList(), item.getLong("createdAt"), item.getLong("editedAt"),
                ) to files
            }.filter { (day, files) -> !day.isEmpty || files.isNotEmpty() }.distinctBy { it.first.date }
            return Incoming(days, days.map { it.first.date }.filter { it in existing }, missing, incomplete)
        } catch (e: IOException) {
            discard()
            throw if (e is Refused) e else Refused("This file could not be read to the end. Nothing was changed.", e)
        } catch (e: Exception) {
            discard()
            throw Refused(NOT_OURS, e)
        } catch (e: OutOfMemoryError) {
            discard()
            throw Refused(TOO_LARGE, e)
        }
    }

    private fun InputStream.copyAtMost(out: OutputStream, limit: Long, otherwise: String) {
        val buffer = ByteArray(64 * 1024)
        var left = limit
        while (true) {
            val n = read(buffer)
            if (n < 0) return
            left -= n
            if (left < 0) throw Refused(otherwise)
            out.write(buffer, 0, n)
        }
    }

    /**
     * Returns how many days were written. Days that exist are left alone unless [replace] is true, and even
     * then if the file has lost some of their photos: the day on the phone may still have them.
     */
    suspend fun apply(incoming: Incoming, replace: Boolean): Int {
        val taken = ArrayList<String>()
        try {
            val present = journal.all().map { it.date }.toSet()
            val days = incoming.days.filter { it.first.date !in present || replace && it.first.date !in incoming.incomplete }.map { (day, files) ->
                day.copy(photos = files.map { file -> journal.photos.adopt(file).also { taken += it } })
            }
            journal.replaceDays(days)
            return days.size
        } catch (e: Exception) {
            taken.forEach(journal.photos::delete)
            throw e
        } finally {
            discard()
        }
    }

    fun discard() {
        staging.deleteRecursively()
    }

    private fun JSONObject.mood(key: String): Double? =
        if (isNull(key)) null else getDouble(key).also { require(it in 0.0..1.0) }

    private companion object {
        val NOWHERE = object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) = Unit
        }
        const val FORMAT = "yearglyph"
        const val VERSION = 1
        const val JSON = "yearglyph.json"
        const val MAX_JSON = 40_000_000L
        const val KEEP_FREE = 50_000_000L
        const val TOO_LARGE = "This backup is too large to read. Nothing was changed."
        const val NO_ROOM = "There is not enough space on the phone for this backup. Nothing was changed."
        const val NOT_OURS = "This is not a yearglyph backup. Nothing was changed."
    }
}
