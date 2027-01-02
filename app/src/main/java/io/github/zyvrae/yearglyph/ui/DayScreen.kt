package io.github.zyvrae.yearglyph.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.zyvrae.yearglyph.data.DayText
import io.github.zyvrae.yearglyph.data.MAX_PHOTOS
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.glyph.Glyph
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Photos on their way to [date]. Places up to [places] belong to them, counting the photos already there. */
data class Copying(val date: LocalDate, val places: Int)

/** What a day's page shows, apart from its words and the time they were saved: those change while typing. */
@Immutable
data class DayUi(
    val date: LocalDate,
    val today: LocalDate,
    val photos: List<String> = emptyList(),
    val moodX: Double? = null,
    val loaded: Boolean = true,
    val copying: Copying? = null,
    val canAdd: Boolean = true,
    val yesterday: LocalDate? = null,
    val back: String? = null,
    val message: String? = null,
)

@Immutable
class DayActions(
    val onWrite: () -> Unit = {},
    val onDone: () -> Unit = {},
    val onMood: () -> Unit = {},
    val onAddPhoto: () -> Unit = {},
    val onPhoto: (String) -> Unit = {},
    val onYesterday: () -> Unit = {},
    val onBack: () -> Unit = {},
)

private val Margin = 20.dp
private val BigGlyph = 136.dp
private val SmallGlyph = 40.dp
private val TopBar = 64.dp
private val Thumb = 44.dp
private val ThumbGap = 6.dp
private val Gap = 8.dp
private val GridPitch = 20.dp

/** Places that move. Filled while measuring and read by the scrolling that follows the cursor. */
private class Geometry {
    var textTop = 0f
    var barTop = 0f
    var barBottom = 0f
}

/**
 * One day, at rest or with its writing page open. Both are the same elements in two arrangements, and
 * [writing] moves every element from one place to the other: nothing is swapped. The progress is read only
 * while measuring, placing and drawing, so a moving page is never composed again.
 */
@Composable
fun DayScreen(
    ui: DayUi, text: DayText, saved: () -> String?, actions: DayActions, writing: Boolean,
    modifier: Modifier = Modifier, room: Dp = 0.dp, insets: WindowInsets = screenInsets, paused: Boolean = false,
    ime: WindowInsets = WindowInsets.ime,
) {
    val still = LocalStill.current
    val view = LocalView.current
    val focus = remember { FocusRequester() }
    val focused = remember { mutableStateOf(false) }
    val keys = LocalFocusManager.current
    val fold = animateFloatAsState(
        if (writing) 1f else 0f, tween(if (still) 0 else 300, easing = FastOutSlowInEasing), label = "fold",
    )
    val scroll = rememberScrollState()
    val geometry = remember { Geometry() }
    val lying = lyingDown()
    val viewport = remember { mutableIntStateOf(0) }
    val page = remember { derivedStateOf { scroll.value / viewport.intValue.coerceAtLeast(1) } }
    val laidOut = remember { mutableStateOf<TextLayoutResult?>(null, neverEqualPolicy()) }
    val lit by remember(ui.photos, ui.moodX, text) {
        derivedStateOf { Glyph.lit(text.words, ui.photos.size, ui.moodX != null) }
    }
    val color = Color(Glyph.color(ui.moodX))
    val glow by animateColorAsState(color, tween(if (still) 0 else 400), label = "glow")
    val spoken = "Glyph with $lit of ${Glyph.CELLS} dots. " + (moodWord(ui.moodX)?.sentence() ?: "No mood yet")

    LaunchedEffect(writing, paused) {
        if (writing) {
            // The mood pad needs the whole screen, so the keyboard waits until it is closed.
            if (paused) keys.clearFocus() else if (!focused.value) focus.requestFocus()
        } else {
            keys.clearFocus()
            if (still) scroll.scrollTo(0) else scroll.animateScrollTo(0, tween(300, easing = FastOutSlowInEasing))
        }
    }
    // A dot that lights while writing can be felt.
    LaunchedEffect(text) {
        var before = lit
        snapshotFlow { lit }.collect {
            if (it > before && focused.value) view.tick()
            before = it
        }
     }
    FollowCursor(text, writing, fold, scroll, viewport, geometry, laidOut, still)

    Box(
        modifier.fillMaxSize().background(Black).windowInsetsPadding(ime).clipToBounds()
            .layout { measurable, constraints ->
                viewport.intValue = constraints.maxHeight
                measurable.measure(constraints).run { layout(width, height) { place(0, 0) } }
            }
            .sinkAtTop(insets, { scroll.value }, { 1 - fold.value })
            .dotGrid(fold, scroll),
    ) {
        Layout(
            modifier = Modifier.fillMaxSize().verticalScroll(scroll, enabled = ui.loaded),
            contents = listOf(
                { Glow(glow, lit > 0) },
                { Header(ui, actions, if (lying) 0.dp else BigGlyph + 12.dp) },
                { if (ui.yesterday != null) Yesterday(actions.onYesterday) },
                {
                    Words(ui, text, Modifier.focusRequester(focus).onFocusChanged {
                        focused.value = it.isFocused
                        if (it.isFocused) actions.onWrite()
                    }, color, laidOut, { focused.value }) {
                        val screen = viewport.intValue.toFloat()
                        val from = (page.value - 1) * screen - geometry.textTop
                        from..from + 3 * screen
                    }
                },
                // Everything below the words belongs to them too: a tap there starts writing.
                { Box(Modifier.pointerInput(Unit) { detectTapGestures { focus.requestFocus() } }) },
                { AddPhotos(ui.canAdd, actions.onAddPhoto) },
                { QuietLine(ui, saved, actions) },
                { WritingTop(ui.date, text, actions.onDone, insets) },
                { WritingBar(ui, color, actions) },
                { Photos(ui, actions) },
                {
                    Box(
                        Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Set mood", role = Role.Button, onClick = actions.onMood)
                            .clearAndSetSemantics { contentDescription = spoken },
                    ) { GlyphView(ui.date, lit, ui.moodX, Modifier.fillMaxSize(), glow = false) }
                },
            ),
        ) { parts, constraints ->
            val (glowBox, header, yesterday, words, tapArea) = parts
            val (add, line, top, bar, photos) = parts.subList(5, 10)
            val glyph = parts[10]
            val f = fold.value
            val width = constraints.maxWidth
            val left = insets.getLeft(this, layoutDirection)
            val right = insets.getRight(this, layoutDirection)
            val safeTop = insets.getTop(this)
            val safeBottom = (insets.getBottom(this) - ime.getBottom(this)).coerceAtLeast(0)
            val margin = Margin.roundToPx()
            val x = left + margin
            val inner = width - left - right - 2 * margin
            val big = BigGlyph.roundToPx()
            val small = SmallGlyph.roundToPx()
            val gap = Gap.roundToPx()

            // Lying down, the words stand between the date and the glyph. They keep that place while writing.
            val dateWidth = if (lying) 176.dp.roundToPx() else inner
            val textX = if (lying) x + dateWidth + margin else x
            val textWidth = if (lying) inner - dateWidth - big - 2 * margin else inner

            // At rest.
            val head = header.first().measure(Constraints.fixedWidth(dateWidth))
            val back = if (ui.back != null) 48.dp.roundToPx() else 0
            val headTop = safeTop + if (ui.back != null) 0 else 16.dp.roundToPx()
            var y = headTop + if (lying) back else maxOf(head.height, back + big) + 16.dp.roundToPx()
            val late = yesterday.firstOrNull()?.measure(Constraints.fixedWidth(textWidth))
            val lateTop = y
            if (late != null) y += late.height + 16.dp.roundToPx()
            val restText = y
            val body = words.first().measure(Constraints(minWidth = textWidth, maxWidth = textWidth))
            val blank = text.words == 0 && ui.photos.isEmpty()
            val room0 = maxOf(body.height, (if (blank) 196.dp else 30.dp).roundToPx())
            val collageTop = restText + room0 + 16.dp.roundToPx()
            val places = collage(photos.size, textWidth, gap, 280.dp.roundToPx())
            val adder = if (photos.isEmpty()) add.first().measure(Constraints.fixedWidth(textWidth)) else null
            val collageHeight = adder?.height ?: places.maxOf { it.bottom }
            val lineTop = collageTop + collageHeight + 4.dp.roundToPx()
            val quiet = line.first().measure(Constraints.fixedWidth(textWidth))
            val restEnd = maxOf(lineTop + quiet.height, headTop + head.height) + room.roundToPx()

            // While writing.
            val topBar = top.first().measure(Constraints.fixedWidth(width))
            val low = bar.first().measure(Constraints.fixedWidth(width))
            val writeText = safeTop + TopBar.roundToPx() + 12.dp.roundToPx()
            // Lying down, the keyboard leaves room for one bar only: it pushes the lower one out.
            val barHeight = if (lying) (low.height * (1 - ime.getBottom(this) / 120.dp.toPx()).coerceIn(0f, 1f)).roundToInt() else low.height
            val writeEnd = writeText + body.height + 24.dp.roundToPx() + barHeight + safeBottom

            val textTop = lerp(restText, writeText, f)
            val height = maxOf(viewport.intValue, lerp(restEnd, writeEnd, f))
            geometry.textTop = textTop.toFloat()
            geometry.barTop = lerp(safeTop, safeTop + TopBar.roundToPx(), f).toFloat()
            geometry.barBottom = lerp(room.roundToPx(), barHeight + safeBottom, f).toFloat()

            val tap = tapArea.first().measure(
                Constraints.fixed(textWidth, lerp(room0 - body.height, (height - writeText - body.height).coerceAtLeast(0), f).coerceAtLeast(0)),
            )
            val halo = glowBox.first().measure(Constraints.fixed(520.dp.roundToPx(), 520.dp.roundToPx()))
            val symbol = glyph.first().measure(Constraints.fixed(big, big))
            val thumb = Thumb.roundToPx()
            val tiles = photos.mapIndexed { i, tile ->
                tile.measure(Constraints.fixed(lerp(places[i].width, thumb, f), lerp(places[i].height, thumb, f)))
            }

            layout(width, height) {
                // Elements that stay put while the words scroll below them.
                val pinTop = scroll.value
                val pinBottom = scroll.value + viewport.intValue - safeBottom - barHeight
                val glyphX = lerp(width - right - margin - big, x, f)
                val glyphY = lerp(headTop + back, pinTop + safeTop + (TopBar.roundToPx() - small) / 2, f)
                halo.placeWithLayer(glyphX + lerp(big, small, f) / 2 - halo.width / 2, lerp(headTop + back + big / 2, pinTop + safeTop, f) - halo.height / 2) {
                    compositingStrategy = CompositingStrategy.ModulateAlpha // One gradient needs no buffer of its own.
                    alpha = 1 - f * 0.55f
                }
                if (f < 1f) {
                    head.placeWithLayer(x, headTop) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (1 - 2 * f).coerceAtLeast(0f); translationY = -f * 24.dp.toPx() }
                    late?.placeWithLayer(textX, lateTop) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (1 - 2 * f).coerceAtLeast(0f) }
                    adder?.placeWithLayer(textX, collageTop) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (1 - 2 * f).coerceAtLeast(0f) }
                    quiet.placeWithLayer(textX, lineTop) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (1 - 2 * f).coerceAtLeast(0f) }
                }
                tap.place(textX, textTop + body.height)
                body.place(textX, textTop)
                if (f > 0f) {
                    topBar.placeWithLayer(0, pinTop, 1f) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = f }
                    low.placeWithLayer(0, pinBottom, 1f) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = f }
                }
                tiles.forEachIndexed { i, tile ->
                    tile.place(
                        lerp(textX + places[i].left, x + i * (thumb + ThumbGap.roundToPx()), f),
                        lerp(collageTop + places[i].top, pinBottom + (low.height - thumb) / 2, f), 2f,
                    )
                }
                symbol.placeWithLayer(glyphX, glyphY, 2f) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = lerp(1f, small / big.toFloat(), f)
                    scaleY = scaleX
                }
            }
        }
    }
}

/**
 * Keeps the line with the cursor between the two bars. It glides to a new line; while the page or the
 * keyboard moves it goes along with them, frame by frame.
 */
@Composable
private fun FollowCursor(
    text: DayText, writing: Boolean, fold: State<Float>, scroll: ScrollState, viewport: MutableIntState,
    geometry: Geometry, laidOut: State<TextLayoutResult?>, still: Boolean,
) {
    val density = LocalDensity.current
    LaunchedEffect(text, writing) {
        if (!writing) return@LaunchedEffect
        var lastViewport = -1
        var lastLine = -1
        snapshotFlow {
            val layout = laidOut.value
            val at = text.field.selection.end.coerceAtMost(layout?.layoutInput?.text?.length ?: 0)
            Triple(layout?.getCursorRect(at), viewport.intValue, fold.value)
        }.collectLatest { (cursor, height, progress) ->
            if (cursor == null) return@collectLatest
            withFrameNanos { } // The new height of the page is known after this frame's layout.
            val space = with(density) { 10.dp.toPx() }
            val top = geometry.textTop + cursor.top
            val bottom = geometry.textTop + cursor.bottom
            val over = bottom + space - (scroll.value + height - geometry.barBottom)
            val under = scroll.value + geometry.barTop + space - top
            val by = if (over > 0) over else if (under > 0) -under else 0f
            val line = cursor.top.toInt()
            val moving = progress < 1f || height != lastViewport
            val jump = lastLine >= 0 && abs(line - lastLine) > cursor.height * 4
            lastViewport = height
            lastLine = line
            if (by == 0f) return@collectLatest
            if (moving || still || jump) scroll.scrollBy(by) else scroll.animateScrollBy(by, tween(160, easing = FastOutSlowInEasing))
        }
    }
}

/** Where up to three photos lie: one fills the width, two share it, three are one large and two stacked. */
internal fun collage(count: Int, width: Int, gap: Int, most: Int): List<IntRect> {
    val half = (width - gap) / 2
    return when (count) {
        0 -> emptyList()
        1 -> listOf(IntRect(0, 0, width, minOf(width * 5 / 8, most)))
        2 -> minOf(half * 9 / 8, most).let { h -> listOf(IntRect(0, 0, half, h), IntRect(width - half, 0, width, h)) }
        else -> {
            val h = minOf(width * 5 / 8, most)
            val large = (width - gap) * 16 / 25
            val stacked = (h - gap) / 2
            listOf(
                IntRect(0, 0, large, h),
                IntRect(large + gap, 0, width, stacked),
                IntRect(large + gap, h - stacked, width, h),
            )
        }
    }
}

/** A faint grid behind the words, moving with them: one small tile, repeated by the GPU in a single call. */
private fun Modifier.dotGrid(fold: State<Float>, scroll: ScrollState) = drawWithCache {
    val pitch = GridPitch.roundToPx()
    val tile = ImageBitmap(pitch, pitch)
    androidx.compose.ui.graphics.Canvas(tile).drawCircle(Offset(pitch / 2f, pitch / 2f), 0.75.dp.toPx(), Paint().apply { color = GridDot })
    val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    val edge = ((size.width - pitch) / 2) % pitch
    onDrawBehind {
        val shown = fold.value
        if (shown > 0f) translate(edge - pitch, -(scroll.value % pitch).toFloat()) {
            drawRect(brush, size = Size(size.width + 2 * pitch, size.height + pitch), alpha = shown)
        }
    }
}

private val GridDot = Color(0xFF2E3036)

/** The mood shining softly out of the glyph's corner. */
@Composable
private fun Glow(color: Color, on: Boolean) {
    val strength by animateFloatAsState(if (on) 1f else 0f, tween(if (LocalStill.current) 0 else 500), label = "glow")
    Canvas(Modifier.fillMaxSize()) {
        if (strength == 0f) return@Canvas
        val reach = size.height / 2
        drawRect(
            Brush.radialGradient(
                0f to color.copy(alpha = 0.30f * strength), 0.35f to color.copy(alpha = 0.14f * strength),
                0.7f to color.copy(alpha = 0.035f * strength), 1f to Color.Transparent,
                center = center, radius = reach,
            ),
        )
    }
}

@Composable
private fun Header(ui: DayUi, actions: DayActions, beside: Dp) {
    Column(Modifier.fillMaxWidth()) {
        if (ui.back != null) Row(
            Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = actions.onBack).padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackArrow()
            BasicText(ui.back, Modifier.padding(start = 6.dp), style = Type.label)
        }
        Column(Modifier.fillMaxWidth().padding(end = beside)) {
            BigDots(
                ui.date.dayOfMonth.toString() + "\n" + ui.date.month(), 72.dp,
                Modifier.semantics { heading(); contentDescription = ui.date.plain() },
            )
            BasicText(ui.date.dayLine(), Modifier.padding(top = 2.dp), style = Type.quiet)
        }
    }
}

/** Dotted capitals of a fixed height: they are large already, and grow smaller only to fit the width. */
@Composable
fun BigDots(text: String, size: Dp, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        // Every Doto letter is 0.6 em wide.
        val widest = text.split("\n").maxOf { it.length }
        val fit = with(density) { minOf(size, maxWidth / (widest * 0.61f)).toSp() }
        BasicText(text, style = TextStyle(fontFamily = Doto, color = Ink, fontSize = fit, lineHeight = fit * 0.92f), softWrap = false)
    }
}

@Composable
private fun Yesterday(onClick: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(20.dp)).background(Panel).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 14.dp),
    contentAlignment = Alignment.CenterStart,
) { BasicText("Still writing about yesterday?", style = Type.label) }

/** From this many characters on, a day draws its own lines. */
private const val LONG = 4_000

/**
 * The only part of the page that is composed again for every letter.
 *
 * The text field draws every line of a text for every letter, seen or not, and Android before version 12 copies
 * the whole text for each line: with 50,000 characters the keyboard gave up and letters were lost. So the field
 * of a long day is measured but not placed, and only the lines in [near] are drawn here. While something is
 * selected the field draws itself, with its handles and its menu.
 */
@Composable
private fun Words(
    ui: DayUi, text: DayText, modifier: Modifier, color: Color, laidOut: MutableState<TextLayoutResult?>,
    focused: () -> Boolean, near: () -> ClosedFloatingPointRange<Float>,
) {
    val cursor = remember(color) { SolidColor(color) }
    val still = LocalStill.current
    val own = text.field.text.length > LONG && text.field.selection.collapsed
    val measurer = rememberTextMeasurer(64)
    val shown = remember { mutableStateOf(true) }
    if (own) LaunchedEffect(text.field, still) {
        shown.value = true
        while (!still) {
            delay(500)
            shown.value = !shown.value
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides NoJump) {
        BasicTextField(
            text.field, text::onChange, modifier,
            readOnly = !text.ready,
            textStyle = Type.body,
            cursorBrush = cursor,
            onTextLayout = { laidOut.value = it },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        ) { inner ->
            val at = text.field.selection.start
            Box(
                if (!own) Modifier else Modifier.drawBehind {
                    val result = laidOut.value ?: return@drawBehind
                    val part = near()
                    drawLines(result, measurer, part.start, part.endInclusive)
                    if (focused() && shown.value) {
                        val line = result.getCursorRect(at.coerceAtMost(result.layoutInput.text.length))
                        val x = line.left.coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
                        drawLine(color, Offset(x, line.top), Offset(x, line.bottom), 2.dp.toPx())
                    }
                },
            ) {
                if (text.ready && text.field.text.isEmpty()) {
                    BasicText(if (ui.date == ui.today) "Write about today" else "Write about this day", style = Type.body.copy(color = Quiet))
                }
                Box(
                    if (!own) Modifier else Modifier.layout { field, constraints ->
                        field.measure(constraints).run { layout(width, height) {} }
                    },
                ) { inner() }
            }
        }
    }
}

@Composable
private fun AddPhotos(enabled: Boolean, onClick: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(22.dp)).background(Panel).clickable(enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 72.dp).padding(horizontal = 22.dp, vertical = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Cross(color = Ink)
    BasicText("Add photos", Modifier.padding(start = 16.dp), style = Type.label)
}

/** Mood and saved time, and a place for the next photo. */
@Composable
private fun QuietLine(ui: DayUi, saved: () -> String?, actions: DayActions) = Column {
    if (ui.message != null) BasicText(
        ui.message, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.label,
    )
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clickable(role = Role.Button, onClick = actions.onMood).heightIn(min = 48.dp).padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val mood = moodWord(ui.moodX)?.sentence() ?: "Add a mood"
            BasicText(listOfNotNull(mood, saved()).joinToString("  \u00B7  "), style = Type.small)
        }
        if (ui.photos.size in 1 until MAX_PHOTOS) TextButton("Add photo", ui.canAdd, actions.onAddPhoto)
    }
}

@Composable
private fun TextButton(label: String, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 4.dp),
    contentAlignment = Alignment.Center,
) { BasicText(label, style = Type.label.copy(color = if (enabled) Ink else Quiet), maxLines = 1) }

@Composable
private fun WritingTop(date: LocalDate, text: DayText, onDone: () -> Unit, insets: WindowInsets) = Column(
    Modifier.background(Brush.verticalGradient(0.9f to Black, 1f to Color.Transparent)).pointerInput(Unit) { detectTapGestures { } },
) {
    Spacer(Modifier.windowInsetsTopHeight(insets))
    Row(Modifier.fillMaxWidth().heightIn(min = TopBar).padding(start = Margin + SmallGlyph + 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(date.withWeekday(), style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(
                text.problem ?: if (text.words == 1) "1 word" else "${text.words} words",
                style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        PillButton("Done", onDone, filled = false)
    }
}

/** Above the keyboard: the photos land on the left, in the space kept for them here. */
@Composable
private fun WritingBar(ui: DayUi, color: Color, actions: DayActions) = Row(
    Modifier.background(Black).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = Margin).heightIn(min = 60.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val count = maxOf(ui.photos.size, ui.places())
    if (count > 0) Spacer(Modifier.width((Thumb + ThumbGap) * count + 6.dp))
    if (count < MAX_PHOTOS) {
        if (count > 0 && LocalDensity.current.fontScale > 1.3f) Box(
            Modifier.size(48.dp).clickable(ui.canAdd, role = Role.Button, onClick = actions.onAddPhoto).semantics { contentDescription = "Add photo" },
            contentAlignment = Alignment.Center,
        ) { Cross() } else TextButton("Add photo", ui.canAdd, actions.onAddPhoto)
    }
    Spacer(Modifier.weight(1f))
    Row(
        Modifier.clickable(role = Role.Button, onClick = actions.onMood).heightIn(min = 48.dp).padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ui.moodX != null) Box(Modifier.padding(end = 8.dp).size(10.dp).clip(CircleShape).background(color))
        BasicText(moodWord(ui.moodX)?.sentence() ?: "Mood", style = Type.label, maxLines = 1)
    }
}

private fun DayUi.places() = copying?.takeIf { it.date == date }?.places ?: 0

@Composable
private fun Photos(ui: DayUi, actions: DayActions) {
    repeat(maxOf(ui.photos.size, ui.places())) { i ->
        val id = ui.photos.getOrNull(i)
        key(id ?: i) {
            val place = Modifier.clip(PhotoShape).background(Panel)
            if (id == null) Box(place, contentAlignment = Alignment.Center) { BasicText("Adding", style = Type.small, maxLines = 1) }
            else Box(
                place.clickable(role = Role.Button, onClickLabel = "Open") { actions.onPhoto(id) }
                    .semantics { contentDescription = "Photo ${i + 1} of ${ui.photos.size}" },
                contentAlignment = Alignment.Center,
            ) { PhotoFill(id, if (i == 0) 1024 else PhotoStore.THUMB_SIDE) }
        }
    }
}

/** Round like a card when large, and never rounder than a thumbnail should be. */
private object PhotoShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = with(density) { minOf(22.dp.toPx(), size.minDimension * 0.24f) }
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius)))
    }
}

/** A photo cropped to fill its place: at once from memory if it was seen before, and sharper a moment later. */
@Composable
fun PhotoFill(id: String, side: Int, modifier: Modifier = Modifier) {
    val small = picture(id, PhotoStore.THUMB_SIDE)
    val large = if (side > PhotoStore.THUMB_SIDE) picture(id, side) else null
    when (val shown = large as? Picture.Ready ?: small) {
        is Picture.Ready -> Image(shown.bitmap.asImageBitmap(), null, modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Picture.Missing -> BasicText("Not on this phone", modifier.padding(8.dp), style = Type.small.copy(textAlign = TextAlign.Center))
        Picture.Loading -> Unit
    }
}
