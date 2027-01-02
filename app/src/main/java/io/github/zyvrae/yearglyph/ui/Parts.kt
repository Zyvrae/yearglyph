package io.github.zyvrae.yearglyph.ui

import android.graphics.Bitmap
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zyvrae.yearglyph.data.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Tab(val label: String) { Today("Today"), Year("Year"), Settings("Settings") }

/** The floating bottom bar. */
@Composable
fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(CircleShape).background(Panel).padding(horizontal = 8.dp, vertical = 4.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val on = tab == selected
            Column(
                Modifier.clip(CircleShape)
                    .selectable(on, role = Role.Tab) { onSelect(tab) }
                    .defaultMinSize(minWidth = 76.dp, minHeight = 52.dp)
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                BasicText(tab.label, style = Type.label.copy(color = if (on) Ink else Quiet), maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (on) Ink else Color.Transparent))
            }
        }
    }
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true) {
    Box(
        modifier.clip(CircleShape)
            .background(if (!filled) Color.Transparent else if (enabled) Ink else Panel)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = Type.label.copy(color = if (!filled) Ink else if (enabled) Black else Quiet),
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun Cross(modifier: Modifier = Modifier, color: Color = Quiet) = Canvas(modifier.size(18.dp)) {
    val w = 1.75.dp.toPx()
    drawLine(color, Offset(center.x, 0f), Offset(center.x, size.height), w, StrokeCap.Round)
    drawLine(color, Offset(0f, center.y), Offset(size.width, center.y), w, StrokeCap.Round)
}

@Composable
fun BackArrow(modifier: Modifier = Modifier, color: Color = Ink) = Canvas(modifier.size(18.dp)) {
    val w = 1.75.dp.toPx()
    val tip = Offset(size.width * 0.3f, center.y)
    drawLine(color, tip, Offset(size.width * 0.7f, size.height * 0.1f), w, StrokeCap.Round)
    drawLine(color, tip, Offset(size.width * 0.7f, size.height * 0.9f), w, StrokeCap.Round)
}

/** The lightest touch the phone can give, and only if its owner has touch feedback on. */
fun View.tick() { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }

val LocalPhotos = staticCompositionLocalOf<PhotoStore> { error("No photo store") }

sealed interface Picture {
    data object Loading : Picture
    data object Missing : Picture
    class Ready(val bitmap: Bitmap) : Picture
}

object Thumbs {
    private val kept = object : LruCache<String, Bitmap>(12 shl 20) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    fun clear() = kept.evictAll()
    fun peek(id: String): Bitmap? = kept[id]
    fun load(store: PhotoStore, id: String): Bitmap? =
        kept[id] ?: store.load(id, PhotoStore.THUMB_SIDE)?.also { kept.put(id, it) }
}

@Composable
fun picture(id: String, side: Int): Picture {
    val store = LocalPhotos.current
    val small = side <= PhotoStore.THUMB_SIDE
    val start = (if (small) Thumbs.peek(id) else null)?.let { Picture.Ready(it) } ?: Picture.Loading
    val state by produceState<Picture>(start, id, side) {
        value = withContext(Dispatchers.IO) {
            runCatching { if (small) Thumbs.load(store, id) else store.load(id, side) }.getOrNull()
        }?.let { Picture.Ready(it) } ?: Picture.Missing
    }
    return state
}

@Composable
fun Modifier.safeDrawingTop() = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))

@Composable
fun Modifier.safeDrawingBottom() = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))

/** Two choices side by side, such as Glyphs and Photos. */
@Composable
fun Choice(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.selectableGroup()) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.clip(CircleShape).selectable(on, role = Role.Tab) { onSelect(i) }
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).padding(vertical = 6.dp)
                    .clip(CircleShape).background(if (on) Panel else Color.Transparent)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { BasicText(label, style = Type.label.copy(color = if (on) Ink else Quiet), maxLines = 1) }
        }
    }
}
