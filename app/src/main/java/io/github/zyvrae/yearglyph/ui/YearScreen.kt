package io.github.zyvrae.yearglyph.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.text.util.LocalePreferences
import io.github.zyvrae.yearglyph.R
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.glyph.Glyph
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How the page opens. Only the screenshots ask for anything but the defaults. */
class YearStart(val year: Boolean = false, val photos: Boolean = false, val chosen: LocalDate? = null, val touching: LocalDate? = null)

private val Margin = 16.dp

/** The year in two views: one month as a calendar with a card for the chosen day, or all twelve as a board. */
@Composable
fun YearScreen(
    days: List<Day>,
    today: LocalDate,
    onOpen: (date: LocalDate, from: Rect?, write: Boolean) -> Unit,
    room: Dp = 0.dp,
    insets: WindowInsets = screenInsets,
    asList: Boolean = exploringByTouch(),
    start: YearStart = YearStart(),
) {
    val firstYear = minOf(days.firstOrNull()?.date?.year ?: today.year, today.year)
    val lastYear = maxOf(days.lastOrNull()?.date?.year ?: today.year, today.year)
    var chosenDay by rememberSaveable { mutableLongStateOf((start.chosen ?: today).toEpochDay()) }
    val chosen = LocalDate.ofEpochDay(chosenDay)
    if (asList) {
        var year by rememberSaveable { mutableIntStateOf(today.year) }
        val inYear = remember(days, year) { days.filter { it.date.year == year } }
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = Margin),
        ) {
            FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                BigDots("$year", 48.dp, Modifier.semantics { heading(); contentDescription = "$year" })
                OtherYears(year, firstYear, lastYear) { year = it }
            }
            BasicText(written(inYear.size), Modifier.padding(vertical = 8.dp), style = Type.quiet)
            DayList(inYear, year, today, room) { onOpen(it, null, false) }
        }
        return
    }
    // The months are counted from the first year with an entry, so an import may shift them.
    key(firstYear) {
        fun index(date: LocalDate) = ((date.year - firstYear) * 12 + date.monthValue - 1).coerceAtLeast(0)
        val pager = rememberPagerState(index(chosen)) { (lastYear - firstYear + 1) * 12 }
        var yearView by rememberSaveable { mutableStateOf(start.year) }
        var photos by rememberSaveable { mutableStateOf(start.photos) }
        val still = LocalStill.current
        val scope = rememberCoroutineScope()
        val zoom = animateFloatAsState(
            if (yearView) 1f else 0f, if (still) snap() else spring(dampingRatio = 0.92f, stiffness = 260f), label = "zoom",
        )
        val inMonth by remember { derivedStateOf { zoom.value < 0.999f } }
        val inYear by remember { derivedStateOf { zoom.value > 0.001f } }
        val month = YearMonth.of(firstYear, 1).plusMonths(pager.currentPage.toLong())
        val ofYear = remember(days, month.year) { days.filter { it.date.year == month.year } }
        val byDate = remember(days) { days.associateBy { it.date } }
        fun goTo(date: LocalDate) = scope.launch { pager.scrollToPage(index(date)) }

        // A new month comes with a day worth looking at: today, or the last one written.
        LaunchedEffect(pager, days) {
            snapshotFlow { pager.settledPage }.collect { page ->
                val now = YearMonth.of(firstYear, 1).plusMonths(page.toLong())
                if (YearMonth.from(LocalDate.ofEpochDay(chosenDay)) != now) chosenDay = (
                    if (now == YearMonth.from(today)) today
                    else days.lastOrNull { YearMonth.from(it.date) == now }?.date ?: now.atDay(1)
                ).toEpochDay()
            }
        }

        val lying = lyingDown()
        val viewport = remember { mutableIntStateOf(0) }
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)).layout { measurable, constraints ->
                viewport.intValue = constraints.maxHeight
                measurable.measure(constraints).run { layout(width, height) { place(0, 0) } }
            },
        ) {
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxSize().sinkAtTop(insets, { scroll.value }).verticalScroll(scroll).padding(horizontal = Margin)) {
                Spacer(Modifier.windowInsetsTopHeight(insets))
                val count = @Composable {
                    val written = if (yearView) ofYear.size else ofYear.count { it.date.monthValue == month.monthValue }
                    BasicText((if (yearView) "" else "${month.year}, ") + written(written), Modifier.padding(end = 12.dp), style = Type.quiet)
                }
                val slide = @Composable { Slide(listOf("Month", "Year"), if (yearView) 1 else 0, { zoom.value }, { yearView = it == 1 }) }
                var headHeight by remember { mutableIntStateOf(0) }
                Column(Modifier.onSizeChanged { headHeight = it.height }) {
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AnimatedContent(
                            if (yearView) "${month.year}" else month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).uppercase(Locale.ENGLISH),
                            Modifier.weight(1f),
                            { fadeIn(tween(if (still) 0 else 180)) togetherWith fadeOut(tween(if (still) 0 else 120)) using null }, label = "title",
                        ) { BigDots(it, 50.dp, Modifier.semantics { heading(); contentDescription = it.lowercase().sentence() }) }
                        if (yearView) OtherYears(month.year, firstYear, lastYear) { goTo(LocalDate.of(it, month.monthValue, 1)) }
                        if (lying) {
                            count()
                            slide()
                        }
                        ViewButton(photos) { photos = !photos }
                    }
                    if (lying) Spacer(Modifier.height(8.dp)) else FlowRow(
                        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), Arrangement.SpaceBetween,
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        count()
                        slide()
                    }
                }
                val below = with(LocalDensity.current) { insets.getTop(this) + headHeight + room.roundToPx() + 4.dp.roundToPx() }
                Layout(
                    contents = listOf(
                        {
                            val calendar = @Composable {
                                Weekdays(today)
                                MonthPager(pager, firstYear, days, photos, today, chosen) { chosenDay = it.toEpochDay() }
                            }
                            val card = @Composable { DayCard(byDate[chosen] ?: Day(chosen), today, onOpen, Modifier.padding(top = 12.dp)) }
                            if (inMonth) {
                                if (lying) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Margin * 2)) {
                                    Column(Modifier.weight(1f)) { calendar() }
                                    Box(Modifier.weight(1f)) { card() }
                                } else Column(Modifier.fillMaxWidth()) {
                                    calendar()
                                    card()
                                }
                            }
                        },
                        {
                            if (inYear) Column {
                                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).clearAndSetSemantics { }) {
                                    "JFMAMJJASOND".forEachIndexed { i, letter ->
                                        BasicText(
                                            "$letter", Modifier.weight(1f), maxLines = 1,
                                            style = Type.small.copy(
                                                textAlign = TextAlign.Center,
                                                color = if (today.year == month.year && i == today.monthValue - 1) Ink else Quiet,
                                            ),
                                        )
                                    }
                                }
                                BoardView(ofYear, month.year, photos, today, onOpen, start.touching, Modifier.weight(1f).fillMaxWidth())
                            }
                        },
                    ),
                    // While it zooms the board is larger than its place: it may reach the sides, but not the title.
                    modifier = Modifier.toTheSides(below = true),
                ) { (one, all), constraints ->
                    val boardHeight = (viewport.intValue - below).coerceAtLeast(240.dp.roundToPx())
                    val calendar = one.firstOrNull()?.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                    val board = all.firstOrNull()?.measure(Constraints.fixed(constraints.maxWidth, boardHeight))
                    val z = zoom.value
                    val height = when {
                        calendar == null -> boardHeight
                        board == null -> calendar.height
                        else -> lerp(calendar.height, boardHeight, z.coerceIn(0f, 1f))
                    }
                    val column = constraints.maxWidth / 12f
                    val at = (month.monthValue - 1) * column
                    layout(constraints.maxWidth, height) {
                        // The board comes closer around the month's own column, and the month settles into it.
                        board?.placeWithLayer(0, 0) {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            transformOrigin = TransformOrigin((at + column / 2) / size.width, 0f)
                            scaleX = lerp(3.2f, 1f, z)
                            scaleY = scaleX
                            alpha = ((z - 0.25f) / 0.6f).coerceIn(0f, 1f)
                        }
                        calendar?.placeWithLayer(0, 0) {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = lerp(1f, 1 / 12f, z)
                            scaleY = scaleX
                            translationX = at * z
                            alpha = (1 - (z - 0.1f) / 0.6f).coerceIn(0f, 1f)
                        }
                    }
                }
                Spacer(Modifier.height(room))
            }
        }
    }
}

private fun written(count: Int) = if (count == 1) "1 day written" else "$count days written"

/** Only once there is another year to go to. */
@Composable
private fun OtherYears(year: Int, first: Int, last: Int, onYear: (Int) -> Unit) = Row {
    if (year > first) PillButton("${year - 1}", { onYear(year - 1) }, filled = false)
    if (year < last) PillButton("${year + 1}", { onYear(year + 1) }, filled = false)
}

/** Shows what a tap leads to: pictures while glyphs are shown, dots while pictures are. */
@Composable
private fun ViewButton(photos: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = if (photos) "Show glyphs" else "Show photos" },
    contentAlignment = Alignment.Center,
) {
    Canvas(Modifier.size(20.dp)) {
        val line = 1.75.dp.toPx()
        if (photos) for (x in 0..2) for (y in 0..2) drawCircle(Ink, 2.1.dp.toPx(), Offset(size.width * (0.15f + 0.35f * x), size.height * (0.15f + 0.35f * y)))
        else {
            drawRoundRect(Ink, Offset(0f, line), Size(size.width, size.height - 2 * line), CornerRadius(5.dp.toPx()), Stroke(line))
            drawCircle(Ink, 1.7.dp.toPx(), Offset(size.width * 0.32f, size.height * 0.37f))
            drawPath(
                Path().apply {
                    moveTo(size.width * 0.18f, size.height * 0.78f)
                    lineTo(size.width * 0.45f, size.height * 0.56f)
                    lineTo(size.width * 0.58f, size.height * 0.68f)
                    lineTo(size.width * 0.74f, size.height * 0.48f)
                    lineTo(size.width * 0.86f, size.height * 0.60f)
                },
                Ink, style = Stroke(line, cap = StrokeCap.Round),
            )
        }
    }
}

/** The first day of the week as it is set on the phone. */
private fun weekStart(): DayOfWeek = when (LocalePreferences.getFirstDayOfWeek()) {
    LocalePreferences.FirstDayOfWeek.SUNDAY -> DayOfWeek.SUNDAY
    LocalePreferences.FirstDayOfWeek.SATURDAY -> DayOfWeek.SATURDAY
    LocalePreferences.FirstDayOfWeek.FRIDAY -> DayOfWeek.FRIDAY
    LocalePreferences.FirstDayOfWeek.TUESDAY -> DayOfWeek.TUESDAY
    LocalePreferences.FirstDayOfWeek.WEDNESDAY -> DayOfWeek.WEDNESDAY
    LocalePreferences.FirstDayOfWeek.THURSDAY -> DayOfWeek.THURSDAY
    LocalePreferences.FirstDayOfWeek.MONDAY -> DayOfWeek.MONDAY
    else -> WeekFields.of(Locale.getDefault()).firstDayOfWeek
}

@Composable
private fun Weekdays(today: LocalDate) {
    val first = remember { weekStart() }
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).clearAndSetSemantics { }) {
        repeat(7) { i ->
            val day = first.plus(i.toLong())
            BasicText(
                day.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), Modifier.weight(1f), maxLines = 1,
                style = Type.small.copy(textAlign = TextAlign.Center, color = if (day == today.dayOfWeek) Ink else Quiet),
            )
        }
    }
}

@Composable
private fun MonthPager(
    pager: PagerState, firstYear: Int, days: List<Day>, photos: Boolean, today: LocalDate, chosen: LocalDate, onChoose: (LocalDate) -> Unit,
) {
    val first = remember { weekStart() }
    val density = LocalDensity.current
    val text = with(density) { minOf(12.sp.toPx(), 18.dp.toPx()) }
    val row = with(density) { 32.dp.toPx() + text * 1.6f }
    fun shape(page: Int, width: Int) = MonthShape(YearMonth.of(firstYear, 1).plusMonths(page.toLong()), first, width, row)
    BoxWithConstraints {
        val width = constraints.maxWidth
        HorizontalPager(
            pager, contentPadding = PaddingValues(horizontal = Margin), pageSpacing = Margin * 2, beyondViewportPageCount = 1, verticalAlignment = Alignment.Top,
            // Five or six weeks: the card below moves with the finger instead of jumping.
            modifier = Modifier.toTheSides().layout { measurable, constraints ->
                val at = pager.currentPage + pager.currentPageOffsetFraction
                val from = at.toInt()
                val to = (from + 1).coerceAtMost(pager.pageCount - 1)
                val rows = lerp(shape(from, 7).rows.toFloat(), shape(to, 7).rows.toFloat(), at - from)
                val height = (rows * row).roundToInt()
                // As wide as the screen, so that months leave at its edge and the glow of today is not cut.
                val margin = Margin.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth + 2 * margin, (6 * row).roundToInt()))
                layout(constraints.maxWidth, height) { placeable.place(-margin, 0) }
            },
        ) { page ->
            val shape = remember(page, width, row, first) { shape(page, width) }
            MonthView(remember(days, shape) { days.filter { YearMonth.from(it.date) == shape.month } }, shape, photos, today, chosen, text, onChoose)
        }
    }
}

@Composable
private fun MonthView(
    days: List<Day>, shape: MonthShape, photos: Boolean, today: LocalDate, chosen: LocalDate, text: Float, onChoose: (LocalDate) -> Unit,
) {
    val store = LocalPhotos.current
    val context = LocalContext.current
    val still = LocalStill.current
    val key = MonthKey(shape, photos, today, days, text)
    // The old picture stays until the new one is ready, so a change never flashes.
    var drawn by remember(shape) { mutableStateOf(Months.peek(key)) }
    LaunchedEffect(key) { drawn = withContext(Dispatchers.Default) { Months.draw(key, store, context.resources.getFont(R.font.onest_medium)) } }
    val here = YearMonth.from(chosen) == shape.month
    val ring by animateOffsetAsState(
        if (here) Offset(shape.centerX(chosen), shape.centerY(chosen)) else Offset(shape.centerX(shape.month.atDay(1)), shape.centerY(shape.month.atDay(1))),
        if (still || !here) snap() else spring(dampingRatio = 0.8f, stiffness = 500f), label = "ring",
    )
    val choose by rememberUpdatedState(onChoose)
    Canvas(
        Modifier.fillMaxWidth().height(with(LocalDensity.current) { (shape.row * shape.rows).toDp() })
            .semantics { contentDescription = "${shape.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}, ${written(days.size)}" }
            .pointerInput(shape) { detectTapGestures { shape.dayAt(it.x, it.y)?.let(choose) } },
    ) {
        if (YearMonth.from(today) == shape.month) {
            val at = Offset(shape.centerX(today), shape.centerY(today))
            drawCircle(Brush.radialGradient(0f to Ink.copy(alpha = 0.16f), 1f to Color.Transparent, center = at, radius = shape.row * 0.75f), shape.row * 0.75f, at)
        }
        drawn?.let { drawImage(it.asImageBitmap()) }
        if (here) {
            val box = Size(minOf(shape.column, shape.row * 1.2f) - 3.dp.toPx(), shape.row - 2.dp.toPx())
            drawRoundRect(Ink, ring - Offset(box.width / 2, box.height / 2), box, CornerRadius(14.dp.toPx()), Stroke(1.5.dp.toPx()))
        }
    }
}

/** The chosen day, small. A tap lets it grow into the whole day. */
@Composable
private fun DayCard(day: Day, today: LocalDate, onOpen: (LocalDate, Rect?, Boolean) -> Unit, modifier: Modifier = Modifier) {
    val still = LocalStill.current
    val place = remember { arrayOfNulls<Rect>(1) }
    val open = day.date <= today || !day.isEmpty // The clock may have been set back.
    Box(
        modifier.fillMaxWidth().onGloballyPositioned { place[0] = it.boundsInRoot() }
            .clip(RoundedCornerShape(24.dp)).background(Panel)
            .clickable(open, role = Role.Button, onClickLabel = "Open") { onOpen(day.date, place[0], false) },
    ) {
        AnimatedContent(
            day, transitionSpec = {
                fadeIn(tween(if (still) 0 else 240, delayMillis = if (still) 0 else 60)) togetherWith fadeOut(tween(if (still) 0 else 120)) using
                    SizeTransform(clip = false) { _, _ -> if (still) snap() else spring(stiffness = 500f) }
            },
            contentKey = { it.date }, label = "card",
        ) { DaySummary(it, today, write = { onOpen(it.date, place[0], true) }) }
    }
}

@Composable
private fun DaySummary(day: Day, today: LocalDate, write: (() -> Unit)?, hint: String? = null) {
    val lit = remember(day) { Glyph.lit(Glyph.words(day.text), day.photos.size, day.moodX != null) }
    val color = Color(Glyph.color(day.moodX))
    val photo = day.photos.firstOrNull()
    val glow = Modifier.fillMaxWidth().heightIn(min = 148.dp).drawBehind {
        if (photo == null && lit > 0) {
            val at = Offset(74.dp.toPx(), minOf(size.height / 2, 88.dp.toPx()))
            val reach = 210.dp.toPx()
            drawRect(Brush.radialGradient(0f to color.copy(alpha = 0.26f), 0.5f to color.copy(alpha = 0.08f), 1f to Color.Transparent, center = at, radius = reach))
        }
    }.padding(14.dp)
    // Large text gets the whole width, below the picture.
    if (LocalDensity.current.fontScale > 1.4f) Column(glow) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { CardPicture(day, photo, lit) }
        CardWords(day, today, null, lit, write, hint, Modifier.padding(top = 12.dp))
    } else Row(glow, verticalAlignment = Alignment.CenterVertically) {
        CardPicture(day, photo, lit)
        CardWords(day, today, photo, lit, write, hint, Modifier.padding(start = 16.dp).weight(1f))
    }
}

@Composable
private fun CardPicture(day: Day, photo: String?, lit: Int) {
    if (photo != null) Box(Modifier.size(120.dp).clip(RoundedCornerShape(20.dp)).background(Black), contentAlignment = Alignment.Center) {
        PhotoFill(photo, PhotoStore.THUMB_SIDE)
    } else Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) { StillGlyph(day.date, lit, day.moodX, Modifier.size(92.dp)) }
}

@Composable
private fun CardWords(day: Day, today: LocalDate, photo: String?, lit: Int, write: (() -> Unit)?, hint: String?, modifier: Modifier) = Column(modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(day.date.plain(), style = Type.title)
            val detail = when {
                day.date > today && day.isEmpty -> "Still to come"
                day.isEmpty -> hint ?: "Nothing written"
                else -> listOfNotNull(moodWord(day.moodX), photoCount(day.photos.size)).joinToString(", ").sentence()
            }
            if (detail.isNotEmpty()) BasicText(detail, Modifier.padding(top = 2.dp), style = Type.small)
        }
        if (photo != null) StillGlyph(day.date, lit, day.moodX, Modifier.padding(start = 8.dp).size(36.dp))
    }
    if (day.text.isNotBlank()) BasicText(
        remember(day.text) { day.text.take(600).trim().take(200) }, Modifier.padding(top = 8.dp), style = Type.label.copy(fontWeight = null),
        maxLines = 3, overflow = TextOverflow.Ellipsis,
    )
    if (day.isEmpty && day.date <= today && write != null) PillButton("Write", write, Modifier.padding(top = 10.dp))
}

@Composable
private fun BoardView(
    days: List<Day>, year: Int, photos: Boolean, today: LocalDate, onOpen: (LocalDate, Rect?, Boolean) -> Unit,
    startTouching: LocalDate?, modifier: Modifier,
) {
    val store = LocalPhotos.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Read while drawing and by the preview alone, so that a finger on the move redraws little.
    val touch = remember { mutableStateOf(startTouching) }
    val shape = BoardShape(year, size.width, size.height)
    val key = BoardKey(shape, photos, today, days)
    var drawn by remember(shape) { mutableStateOf(Board.peek(key)) }
    LaunchedEffect(key) {
        if (shape.width > 0 && shape.height > 0) drawn = withContext(Dispatchers.Default) {
            Board.draw(key, store) { part ->
                ensureActive() // Something else may have been asked for since.
                drawn = part
            }
        }
    }
    val preview = remember { arrayOfNulls<Rect>(1) }
    val open by rememberUpdatedState(onOpen)
    val now by rememberUpdatedState(today)
    val opens by rememberUpdatedState(remember(days) { days.mapTo(HashSet()) { it.date } })
    Box(modifier) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged { size = it }
                .semantics { contentDescription = "The year $year, ${written(days.size)}" }
                .pointerInput(shape) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        touch.value = shape.dayAt(down.position.x, down.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                touch.value?.takeIf { (it <= now || it in opens) && !change.isConsumed }?.let { open(it, preview[0], false) }
                                break
                            }
                            // Sliding off the board lets go without opening anything.
                            touch.value = shape.dayAt(change.position.x, change.position.y)
                            change.consume()
                        }
                        touch.value = null
                    }
                },
        ) {
            drawn?.let { drawImage(it.asImageBitmap()) }
        }
        BoardPreview(shape, remember(days) { days.associateBy { it.date } }, today, { touch.value }) { preview[0] = it }
    }
}

/** What the finger is on: a mark around the day, and the day itself in the half of the board the finger is not in. */
@Composable
private fun BoxScope.BoardPreview(shape: BoardShape, days: Map<LocalDate, Day>, today: LocalDate, touch: () -> LocalDate?, onPlaced: (Rect) -> Unit) {
    val still = LocalStill.current
    val touched = touch()
    val mark = animateOffsetAsState(
        touched?.let { Offset(shape.centerX(it), shape.centerY(it)) } ?: Offset.Zero,
        if (still || touched == null) snap() else spring(dampingRatio = 0.9f, stiffness = 1400f), label = "mark",
    )
    if (touched != null) Canvas(Modifier.matchParentSize()) {
        val cell = Size(shape.column, shape.row + 4.dp.toPx())
        drawRoundRect(Ink, mark.value - Offset(cell.width / 2, cell.height / 2), cell, CornerRadius(6.dp.toPx()), Stroke(1.5.dp.toPx()))
    }
    // The preview glides to the half the finger is not in.
    val last = remember { arrayOfNulls<LocalDate>(1) }
    touched?.let { last[0] = it }
    AnimatedVisibility(
        touched != null, Modifier.matchParentSize(), enter = fadeIn(tween(if (still) 0 else 120)), exit = fadeOut(tween(if (still) 0 else 160)),
    ) {
        val date = last[0] ?: return@AnimatedVisibility
        val bias by animateFloatAsState(if (date.dayOfMonth > 15) -1f else 1f, if (still) snap() else spring(dampingRatio = 0.85f, stiffness = 300f), label = "side")
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.align { inner, space, _ -> IntOffset(0, ((space.height - inner.height) * (1 + bias) / 2).roundToInt()) }
                    .onGloballyPositioned { onPlaced(it.boundsInRoot()) }
                    .fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Panel),
            ) { DaySummary(days[date] ?: Day(date), today, null, hint = if (date == today) "Lift to write" else null) }
        }
    }
}

/** For TalkBack: the same days as a list, newest first. Only the visible rows exist. */
@Composable
private fun DayList(days: List<Day>, year: Int, today: LocalDate, room: Dp, onOpen: (LocalDate) -> Unit) {
    val written = remember(days) { days.associateBy { it.date } }
    val dates = remember(year, today) { BoardShape(year, 1, 1).days().filter { it <= today }.toList().asReversed() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = room)) {
        items(dates, key = { it.toEpochDay() }) { date ->
            val day = written[date] ?: Day(date)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(date) }.heightIn(min = 56.dp)
                    .clearAndSetSemantics { contentDescription = day.spoken() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StillGlyph(
                    date, Glyph.lit(Glyph.words(day.text), day.photos.size, day.moodX != null), day.moodX,
                    Modifier.size(32.dp),
                )
                BasicText(day.spoken(), Modifier.padding(start = 16.dp), style = Type.label)
            }
        }
    }
}

/** Cuts at the top and, unless [below], at the bottom, but lets what is drawn reach the edges of the screen. */
private fun Modifier.toTheSides(below: Boolean = false) = drawWithContent {
    clipRect(-Margin.toPx(), 0f, size.width + Margin.toPx(), if (below) Float.MAX_VALUE else size.height) { this@drawWithContent.drawContent() }
}
