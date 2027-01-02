package io.github.zyvrae.yearglyph

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zyvrae.yearglyph.data.Backup
import io.github.zyvrae.yearglyph.data.Journal
import io.github.zyvrae.yearglyph.data.JournalDb
import io.github.zyvrae.yearglyph.data.MAX_TEXT
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.ui.BackupState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The app on a phone whose storage can be filled up. */
class FullApp : App() {
    val dao = FakeDao()
    override val journal by lazy { Journal(dao, PhotoStore(contentResolver, filesDir)) { 1L } }
}

/** Each of these broke the app once. */
@RunWith(AndroidJUnit4::class)
@Config(application = FullApp::class)
class BreakTest {
    private val app = ApplicationProvider.getApplicationContext<FullApp>()
    private val day = LocalDate.of(2027, 3, 2)
    private val before = day.minusDays(1)
    private val uncaught = ArrayList<Throwable>()
    private val vm by lazy { screen() }

    init {
        Thread.setDefaultUncaughtExceptionHandler { _, e -> synchronized(uncaught) { uncaught += e } }
    }

    private fun screen() = MainViewModel(app, SavedStateHandle()).also {
        it.now = { LocalDateTime.of(day, java.time.LocalTime.NOON) }
        it.checkDate()
        waitFor("the day") { it.editor.ready }
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        repeat(600) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        error("Never happened: $what. Uncaught: $uncaught")
    }

    private fun stored(date: LocalDate) = runBlocking { app.journal.day(date) }
    private fun type(text: String) = vm.opened!!.onChange(TextFieldValue(text))

    private fun openFromYear(date: LocalDate) {
        vm.openFromYear(date)
        waitFor("the opened day") { vm.opened?.ready == true }
    }

    // Storage full

    @Test fun textThatCouldNotBeSavedIsStillThereWhenTheDayIsOpenedAgain() {
        vm
        openFromYear(before)
        app.dao.failing = true
        type("Only in memory")
        vm.closeDay()
        waitFor("the failed save") { app.dao.refused > 0 }
        openFromYear(before)
        assertEquals("Only in memory", vm.opened!!.field.text)
        type("Only in memory, and more")
        app.dao.failing = false
        waitFor("the save") { stored(before).text == "Only in memory, and more" }
        Thread.sleep(2_500) // No older editor comes along later and puts the old words back.
        assertEquals("Only in memory, and more", stored(before).text)
    }

    @Test fun unsavedTextOutlivesItsScreen() {
        vm
        app.dao.failing = true
        vm.editor.onChange(TextFieldValue("Kept"))
        vm.leaving()
        assertEquals("Kept", screen().editor.field.text) // Closed with Back and opened again.
    }

    @Test fun aMoodThatCannotBeSavedSaysSo() {
        vm
        app.dao.failing = true
        vm.setMood(day, 0.9 to 0.9)
        waitFor("a message") { vm.notice != null }
        assertEquals(day, vm.notice!!.date)
        assertEquals(emptyList<Throwable>(), uncaught)
    }

    @Test fun aPhotoThatCannotBeSavedSaysSoAndLeavesNothingBehind() {
        vm
        app.dao.failing = true
        vm.aboutToPick(day, null)
        vm.picked(listOf(picture()))
        waitFor("a message") { vm.notice != null && !vm.busy }
        assertEquals(emptyList<Throwable>(), uncaught)
        assertEquals(0, File(app.filesDir, "photos").list().orEmpty().size)
    }

    @Test fun theSamePhotoTwiceIsTwoPhotosAndRemovingOneKeepsTheOther() = runBlocking {
        val same = picture()
        assertEquals(0, app.journal.addPhotos(day, listOf(same, same)))
        val (a, b) = app.journal.day(day).photos
        app.journal.removePhoto(day, a)
        assertEquals(listOf(b), app.journal.day(day).photos)
        assertTrue(app.journal.photos.photo(b).exists())
    }

    @Test fun removingWhileOthersAreAddedMixesNothingUp() = runBlocking {
        app.journal.addPhotos(day, listOf(picture()))
        val old = app.journal.day(day).photos.single()
        val adding = launch(Dispatchers.IO) { app.journal.addPhotos(day, List(2) { picture() }) }
        val removing = launch(Dispatchers.IO) { app.journal.removePhoto(day, old) }
        joinAll(adding, removing)
        val left = app.journal.day(day).photos
        assertEquals(2, left.size)
        assertTrue(old !in left)
        assertEquals(left.map { "$it.jpg" }.toSet(), File(app.filesDir, "photos").list().orEmpty().toSet())
    }

    /** A picture that is only in the cloud: the provider breaks off in the middle. */
    @Test fun aCloudPhotoWithoutInternetIsReportedAndTheOthersStay() {
        vm
        val cloud = Uri.parse("content://cloud/1")
        shadowOf(app.contentResolver).registerInputStreamSupplier(cloud) { throw java.io.IOException("No connection") }
        vm.aboutToPick(day, null)
        vm.picked(listOf(cloud, picture()))
        waitFor("a message") { vm.notice != null && !vm.busy }
        assertEquals(1, runBlocking { app.journal.day(day) }.photos.size)
        assertEquals(1, File(app.filesDir, "photos").list().orEmpty().size)
        assertEquals(emptyList<Throwable>(), uncaught)
    }

    @Test fun aFullPhoneIsNamedAsTheReason() {
        app.journal.photos.free = { 1_000_000 }
        vm.aboutToPick(day, null)
        vm.picked(listOf(Uri.fromFile(File(app.cacheDir, "missing.jpg"))))
        waitFor("a message") { vm.notice != null }
        assertTrue(vm.notice!!.text, "full" in vm.notice!!.text)
    }

    @Test fun anExportWithUnsavedTextIsRefused() {
        vm
        app.dao.failing = true
        vm.editor.onChange(TextFieldValue("Not on the disk yet"))
        vm.export(Uri.fromFile(File(app.cacheDir, "out.zip")))
        waitFor("the result") { vm.backupState is BackupState.Done }
        val said = (vm.backupState as BackupState.Done).message
        assertTrue(said, "saved" in said)
    }

    // Time

    @Test fun aDayWrittenBeforeTheClockWasSetBackCanStillBeRead() {
        runBlocking { app.journal.saveText(day.plusDays(3), "From the future") }
        val days = vm.days
        val watching = app.scope.launch { days.collect { } }
        waitFor("the days") { vm.days.value.isNotEmpty() }
        watching.cancel()
        openFromYear(day.plusDays(3))
        assertEquals("From the future", vm.opened!!.field.text)
    }

    @Test fun theClockMayGoBackAndForthWithoutMixingDays() {
        vm.editor.onChange(TextFieldValue("Second of March"))
        vm.now = { LocalDateTime.of(2026, 12, 31, 23, 59) }
        vm.checkDate()
        waitFor("New Year's Eve") { vm.editor.ready && vm.editor.date == LocalDate.of(2026, 12, 31) }
        vm.editor.onChange(TextFieldValue("Last day"))
        vm.now = { LocalDateTime.of(2028, 2, 29, 12, 0) }
        vm.checkDate()
        waitFor("the leap day") { vm.editor.ready && vm.editor.date == LocalDate.of(2028, 2, 29) }
        vm.editor.onChange(TextFieldValue("Leap"))
        vm.leaving()
        assertEquals("Second of March", stored(day).text)
        assertEquals("Last day", stored(LocalDate.of(2026, 12, 31)).text)
        assertEquals("Leap", stored(LocalDate.of(2028, 2, 29)).text)
    }

    // Text

    @Test fun aDayNeverGrowsTooLargeToBeReadAgain() = runBlocking {
        val db = JournalDb.open(app, "long.db")
        val journal = Journal(db.dao(), PhotoStore(app.contentResolver, app.filesDir)) { 1L }
        journal.saveText(day, "அ".repeat(MAX_TEXT)) // Three bytes each, the worst case.
        assertEquals(MAX_TEXT, journal.day(day).text.length)
        vm.editor.onChange(TextFieldValue("x".repeat(MAX_TEXT - 1)))
        vm.editor.onChange(TextFieldValue("x".repeat(MAX_TEXT + 500)))
        assertEquals(MAX_TEXT, vm.editor.field.text.length)
        vm.editor.onChange(TextFieldValue("x"))
        assertEquals("x", vm.editor.field.text)
    }

    // Photos

    private fun picture(name: String = "in.png", alpha: Boolean = false): Uri {
        val bitmap = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888).apply { if (!alpha) eraseColor(Color.GREEN) }
        bitmap.setPixel(5, 5, Color.BLACK)
        val file = File(app.cacheDir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(file)
    }

    @Test fun aTransparentDrawingIsNotBlackOnBlack() {
        val photos = app.journal.photos
        val id = runBlocking { photos.import(picture(alpha = true)) }!!
        val pixel = photos.load(id, 60)!!.getPixel(40, 30)
        assertTrue(Integer.toHexString(pixel), Color.red(pixel) > 240)
    }

    @Test fun whatAKilledCopyLeftIsCleared() {
        val part = File(app.filesDir, "photos/left.jpg.part").apply { parentFile!!.mkdirs(); writeText("half") }
        val photo = File(app.filesDir, "photos/whole.jpg").apply { writeText("whole") }
        runBlocking { app.journal.photos.clearLeftovers() }
        assertFalse(part.exists())
        assertTrue(photo.exists())
    }

    // Backup

    private val backup = Backup(app.journal, File(app.filesDir, "staging"))

    private fun zip(vararg parts: Pair<String, ByteArray>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip -> for ((name, bytes) in parts) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() } }
    }.toByteArray()

    private fun json(date: String, text: String = "Hi", photos: String = "") =
        """{"format":"yearglyph","version":1,"entries":[{"date":"$date","text":"$text","moodX":null,"moodY":null,"createdAt":1,"editedAt":1,"photos":[$photos]}]}""".toByteArray()

    private fun read(bytes: ByteArray) = runBlocking { backup.read(ByteArrayInputStream(bytes)) }

    @Test fun aHugeZipIsRefusedBeforeItFillsThePhone() {
        app.journal.photos.free = { 200_000_000 }
        val error = assertThrows(IOException::class.java) { read(zip("yearglyph.json" to ByteArray(80_000_000) { 32 })) }
        assertTrue(error.message, "too large" in error.message!!)
        app.journal.photos.free = { 50_000_500 }
        assertThrows(IOException::class.java) { read(zip("yearglyph.json" to json("2027-01-01"), "photos/a.jpg" to ByteArray(3_000_000))) }
        assertFalse(File(app.filesDir, "staging").exists())
    }

    @Test fun strangeDatesAndNamesAreRefusedOrHarmless() {
        assertThrows(IOException::class.java) { read(zip("yearglyph.json" to json("+999999999-01-01"))) }
        assertThrows(IOException::class.java) { read(zip("yearglyph.json" to json("2027-01-01", "x".repeat(2_500_000)))) }
        val evil = "photos/../../databases/yearglyph.db"
        val incoming = read(zip("yearglyph.json" to json("2027-01-01", photos = "\"$evil\""), evil to byteArrayOf(1, 2, 3), "../out.txt" to byteArrayOf(1)))
        assertEquals(1, runBlocking { backup.apply(incoming, false) })
        val id = stored(LocalDate.of(2027, 1, 1)).photos.single()
        assertEquals(3, app.journal.photos.photo(id).length())
        assertFalse(File(app.filesDir, "out.txt").exists() || File(app.filesDir.parentFile, "out.txt").exists())
    }

    @Test fun aBackupThatLostPhotosDoesNotReplaceAWholeDay() {
        runBlocking { app.journal.addPhotos(day, listOf(picture("a.png"), picture("b.png"))) }
        val whole = ByteArrayOutputStream().also { out -> runBlocking { backup.export(out, 1) } }.toByteArray()
        // Cut exactly between two files, where no checksum can notice it.
        val parts = ArrayList<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(whole)).use { z -> while (true) { val e = z.nextEntry ?: break; parts += e.name to z.readBytes() } }
        val incoming = read(zip(*parts.dropLast(1).toTypedArray()))
        assertEquals(1, incoming.missingPhotos)
        runBlocking { backup.apply(incoming, replace = true) }
        assertEquals(2, stored(day).photos.size)
    }

    @Test fun importingTwiceChangesNothingTheSecondTime() {
        runBlocking {
            app.journal.saveText(day, "Once")
            app.journal.addPhotos(day, listOf(picture("a.png")))
        }
        val bytes = ByteArrayOutputStream().also { out -> runBlocking { backup.export(out, 1) } }.toByteArray()
        repeat(2) { runBlocking { backup.apply(read(bytes), replace = true) } }
        val now = stored(day)
        assertEquals("Once", now.text)
        assertEquals(1, now.photos.size)
        assertNotNull(app.journal.photos.load(now.photos.single(), 60))
        assertEquals(1, File(app.filesDir, "photos").list()!!.size)
    }

    @Test fun wordsTypedWhileAnotherDayIsImportedStay() {
        vm.editor.onChange(TextFieldValue("Typed"))
        val file = File(app.cacheDir, "in.zip").apply { writeBytes(zip("yearglyph.json" to json("2027-01-01"))) }
        vm.import(Uri.fromFile(file))
        waitFor("the import") {
            if (vm.editor.ready) vm.editor.onChange(TextFieldValue(vm.editor.field.text + "."))
            vm.backupState is BackupState.Done
        }
        val typed = vm.editor.field.text
        assertTrue(typed, typed.startsWith("Typed"))
        vm.leaving()
        assertEquals(typed, stored(day).text)
        assertEquals("Hi", stored(LocalDate.of(2027, 1, 1)).text)
        assertNull(vm.notice)
    }

    @Test fun aFileThatIsGoneIsExplainedInWords() {
        vm.import(Uri.fromFile(File(app.cacheDir, "gone.zip")))
        waitFor("the result") { vm.backupState is BackupState.Done }
        assertEquals("This file could not be opened.", (vm.backupState as BackupState.Done).message)
    }
}
