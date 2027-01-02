package io.github.zyvrae.yearglyph.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@Composable
fun PhotoViewer(
    ids: List<String>, start: String, canReplace: Boolean, onShown: (String) -> Unit,
    onReplace: (String) -> Unit, onRemove: (String) -> Unit, onClose: () -> Unit,
) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PhotoViewerContent(ids, start, canReplace, onShown, onReplace, onRemove, onClose)
    }
}

/** The photos of one day: swipe between them, pinch to look closer, drag down to close. */
@Composable
fun PhotoViewerContent(
    ids: List<String>, start: String, canReplace: Boolean, onShown: (String) -> Unit,
    onReplace: (String) -> Unit, onRemove: (String) -> Unit, onClose: () -> Unit,
) {
    val photos = remember { ids.ifEmpty { listOf(start) } }
    val pager = rememberPagerState(photos.indexOf(start).coerceAtLeast(0)) { photos.size }
    val shown = photos[pager.currentPage]
    var asking by remember(shown) { mutableStateOf(false) }
    var near by remember { mutableStateOf(false) } // Zoomed in: the finger moves the photo, not the pages.
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val leave by rememberUpdatedState(onClose)
    val tell by rememberUpdatedState(onShown)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { tell(photos[it]) } }

    Column(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Black, alpha = (1f - abs(drag.value) / size.height * 1.6f).coerceIn(0.2f, 1f)) }
            .safeDrawingTop().safeDrawingBottom(),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            PillButton("Close", onClose, filled = false)
            if (photos.size > 1) BasicText("${pager.currentPage + 1} of ${photos.size}", Modifier.padding(end = 22.dp), style = Type.quiet)
        }
        HorizontalPager(
            pager, Modifier.weight(1f).fillMaxWidth().graphicsLayer { translationY = drag.value },
            pageSpacing = 16.dp, userScrollEnabled = !near, key = { photos[it] },
        ) { page ->
            Zoomable(
                active = page == pager.currentPage,
                onZoomed = { near = it },
                onDrag = { scope.launch { drag.snapTo(drag.value + it) } },
                onDrop = { velocity, height ->
                    if (drag.value > height * 0.16f || velocity > 1400f && drag.value > 0) leave()
                    else scope.launch { drag.animateTo(0f, spring(stiffness = 500f)) }
                },
            ) {
                when (val picture = picture(photos[page], 1600)) {
                    is Picture.Ready -> Image(
                        picture.bitmap.asImageBitmap(), if (photos.size > 1) "Photo ${page + 1} of ${photos.size}" else "Photo",
                        Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                    )
                    Picture.Missing -> BasicText("This photo is not on this phone. Import a backup to bring it back.", Modifier.padding(32.dp), style = Type.quiet)
                    Picture.Loading -> Unit
                }
            }
        }
        if (asking) BasicText(
            "Remove this photo from yearglyph?", Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp), style = Type.label,
        )
        Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.SpaceBetween) {
            if (asking) {
                PillButton("Keep", { asking = false }, filled = false)
                PillButton("Remove", { onRemove(shown) })
            } else {
                PillButton("Remove", { asking = true }, filled = false)
                PillButton("Replace", { onReplace(shown) }, enabled = canReplace)
            }
        }
    }
}

@Composable
private fun Zoomable(
    active: Boolean, onZoomed: (Boolean) -> Unit, onDrag: (Float) -> Unit, onDrop: (velocity: Float, height: Int) -> Unit,
    content: @Composable () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    val zoomed by rememberUpdatedState(onZoomed)
    val dragged by rememberUpdatedState(onDrag)
    val dropped by rememberUpdatedState(onDrop)
    LaunchedEffect(active) {
        if (!active) { scale = 1f; shift = Offset.Zero }
    }
    Box(
        Modifier.fillMaxSize().clipToBounds()
            .pointerInput(Unit) {
                fun keepInside(at: Offset) = Offset(
                    at.x.coerceIn(-size.width * (scale - 1) / 2, size.width * (scale - 1) / 2),
                    at.y.coerceIn(-size.height * (scale - 1) / 2, size.height * (scale - 1) / 2),
                )
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val speed = VelocityTracker()
                    var sum = Offset.Zero
                    var pulling = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers == 0) break
                        if (fingers > 1 && !pulling) {
                            val before = scale
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            val centre = event.calculateCentroid() - Offset(size.width / 2f, size.height / 2f)
                            shift = keepInside((shift - centre) * (scale / before) + centre + event.calculatePan())
                            zoomed(scale > 1.01f)
                            event.changes.forEach { it.consume() }
                        } else if (scale > 1.01f) {
                            shift = keepInside(shift + event.calculatePan())
                            event.changes.forEach { it.consume() }
                        } else {
                            val change = event.changes.first { it.pressed }
                            sum += change.positionChange()
                            speed.addPosition(change.uptimeMillis, change.position)
                            if (!pulling && !change.isConsumed && sum.y > viewConfiguration.touchSlop && sum.y > abs(sum.x) * 1.5f) pulling = true
                            if (pulling) {
                                dragged(change.positionChange().y)
                                change.consume()
                            }
                        }
                    }
                    if (pulling) dropped(speed.calculateVelocity().y, size.height)
                    else if (scale <= 1.01f) {
                        scale = 1f
                        shift = Offset.Zero
                        zoomed(false)
                    }
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = shift.x
                translationY = shift.y
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}
