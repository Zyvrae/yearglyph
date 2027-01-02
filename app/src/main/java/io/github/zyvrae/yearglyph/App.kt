package io.github.zyvrae.yearglyph

import android.app.Application
import android.util.Log
import io.github.zyvrae.yearglyph.data.Editors
import io.github.zyvrae.yearglyph.data.Journal
import io.github.zyvrae.yearglyph.data.JournalDb
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.ui.Board
import io.github.zyvrae.yearglyph.ui.Months
import io.github.zyvrae.yearglyph.ui.Thumbs
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class App : Application() {
    /** Outlives every screen, so a save or a photo copy is never cut off by leaving. */
    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.e("yearglyph", "Unexpected", e) },
    )
    open val journal by lazy {
        Journal(JournalDb.open(this).dao(), PhotoStore(contentResolver, filesDir), Dispatchers.IO, System::currentTimeMillis)
    }

    val editors by lazy { Editors(journal, scope) }

    /** What a killed import or copy left behind. Moved aside at once, before a new import can start. */
    override fun onCreate() {
        super.onCreate()
        val old = File(filesDir, "staging-old")
        File(filesDir, "staging").renameTo(old)
        scope.launch(Dispatchers.IO) {
            old.deleteRecursively()
            journal.photos.clearLeftovers()
        }
    }

    /** Pictures held for speed are the first thing to give up. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            Board.clear()
            Months.clear()
            Thumbs.clear()
        }
    }
}
