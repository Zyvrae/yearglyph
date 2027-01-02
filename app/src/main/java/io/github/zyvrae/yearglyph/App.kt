package io.github.zyvrae.yearglyph

import android.app.Application
import io.github.zyvrae.yearglyph.data.Journal
import io.github.zyvrae.yearglyph.data.JournalDb
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.ui.Board
import io.github.zyvrae.yearglyph.ui.Months
import io.github.zyvrae.yearglyph.ui.Thumbs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    /** Outlives every screen, so a save or a photo copy is never cut off by leaving. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val journal by lazy {
        Journal(JournalDb.open(this).dao(), PhotoStore(contentResolver, filesDir), Dispatchers.IO, System::currentTimeMillis)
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
