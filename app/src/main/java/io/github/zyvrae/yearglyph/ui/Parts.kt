package io.github.zyvrae.yearglyph.ui

import android.graphics.Bitmap
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.zyvrae.yearglyph.data.PhotoStore
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Tab(val label: String) { Today("Today"), Year("Year"), Settings("Settings") }

/** The floating bottom bar. [position] is where the pages are: 0.5 is halfway from Today to Year. */
@Composable
fun BottomBar(selected: Tab, position: () -> Float, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) =
    Slide(Tab.entries.map { it.label }, selected.ordinal, position, { onSelect(Tab.entries[it]) }, modifier, tall = true)

/** Choices side by side with one pill that slides between them. [position] is read while drawing only. */
@Composable
fun Slide(
    options: List<String>, selected: Int, position: () -> Float, onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier, tall: Boolean = false,
) {
    val left = remember(options.size) { FloatArray(options.size) }
    val right = remember(options.size) { FloatArray(options.size) }
    val edge = if (tall) 5.dp else 4.dp
    val shift = with(LocalDensity.current) { edge.toPx() }
    Row(
        modifier.clip(CircleShape).background(Panel).drawBehind {
            val at = position().coerceIn(0f, options.lastIndex.toFloat())
            val from = at.toInt().coerceAtMost(options.lastIndex)
            val to = (from + 1).coerceAtMost(options.lastIndex)
            val start = lerp(left[from], left[to], at - from)
            val end = lerp(right[from], right[to], at - from)
            val inset = edge.toPx()
            val height = size.height - 2 * inset
            drawRoundRect(Raised, Offset(start, inset), Size(end - start, height), CornerRadius(height / 2))
        }.padding(horizontal = edge).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier.onPlaced {
                    left[i] = it.positionInParent().x + shift
                    right[i] = left[i] + it.size.width
                }
                    .clip(CircleShape)
                    .selectable(i == selected, remember { MutableInteractionSource() }, null, role = Role.Tab) { onSelect(i) }
                    .defaultMinSize(minWidth = if (tall) 88.dp else 56.dp, minHeight = if (tall) 60.dp else 48.dp)
                    .padding(horizontal = if (tall) 16.dp else 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    label, style = Type.label, maxLines = 1,
                    color = { lerp(Ink, Quiet, abs(position() - i).coerceIn(0f, 1f)) },
                )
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

/** Text sinks into black below the clock once the page has been scrolled. */
fun Modifier.sinkAtTop(insets: WindowInsets, scroll: () -> Int, strength: () -> Float = { 1f }) = drawWithCache {
    val height = insets.getTop(this) + 14.dp.toPx()
    val brush = Brush.verticalGradient(0.55f to Black.copy(alpha = 0.9f), 1f to Color.Transparent, endY = height)
    onDrawWithContent {
        drawContent()
        val alpha = (scroll() / 24.dp.toPx()).coerceIn(0f, 1f) * strength()
        if (alpha > 0f) drawRect(brush, size = Size(size.width, height), alpha = alpha)
    }
}

/** A phone on its side: little height, so things stand beside each other instead of below. Not with very large text. */
@Composable
fun lyingDown(): Boolean = LocalConfiguration.current.run { screenWidthDp >= 600 && screenHeightDp < 480 && fontScale <= 1.3f }

/** Nothing scrolls by itself to show the cursor: the writing page follows it, and the pages never move for it. */
val NoJump = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}
