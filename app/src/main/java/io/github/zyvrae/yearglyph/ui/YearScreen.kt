package io.github.zyvrae.yearglyph.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.glyph.Glyph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun YearScreen(
    days: List<Day>,
    today: LocalDate,
    onOpen: (LocalDate) -> Unit,
    asList: Boolean = exploringByTouch(),
    startWithPhotos: Boolean = false,
    startTouching: LocalDate? = null,
) {
    var year by rememberSaveable { mutableIntStateOf(today.year) }
    var photos by rememberSaveable { mutableStateOf(startWithPhotos) }
    val years = remember(days, today) { (days.map { it.date.year } + today.year).distinct() }
    val inYear = remember(days, year) { days.filter { it.date.year == year } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 92.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                "$year", Modifier.semantics { heading() }.weight(1f),
                style = TextStyle(fontFamily = Doto, fontSize = 52.sp, color = Ink), maxLines = 1,
            )
            // Only once there is another year to go to.
            years.filter { it < year }.maxOrNull()?.let { PillButton("$it", { year = it }, filled = false) }
            years.filter { it > year }.minOrNull()?.let { PillButton("$it", { year = it }, filled = false) }
        }
        FlowRow(Modifier.fillMaxWidth().padding(start = 4.dp), Arrangement.SpaceBetween) {
            BasicText(
                if (inYear.size == 1) "1 day written" else "${inYear.size} days written",
                Modifier.align(Alignment.CenterVertically), style = Type.quiet,
            )
            if (!asList) Choice(listOf("Glyphs", "Photos"), if (photos) 1 else 0, { photos = it == 1 })
        }
        if (asList) DayList(inYear, year, today, onOpen)
        else {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp).clearAndSetSemantics { }) {
                "JFMAMJJASOND".forEach {
                    BasicText("$it", Modifier.weight(1f), style = Type.small.copy(textAlign = TextAlign.Center), maxLines = 1)
                }
            }
            BoardView(inYear, year, photos, today, onOpen, startTouching, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun BoardView(
    days: List<Day>, year: Int, photos: Boolean, today: LocalDate, onOpen: (LocalDate) -> Unit,
    startTouching: LocalDate?, modifier: Modifier,
) {
    val store = LocalPhotos.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    var touched by remember { mutableStateOf(startTouching) }
    val shape = BoardShape(year, size.width, size.height)
    val key = BoardKey(shape, photos, today, days)
    val drawn by produceState(Board.peek(key), key) {
        if (key.shape.width > 0 && key.shape.height > 0) value = withContext(Dispatchers.Default) { Board.draw(key, store) }
    }
    val open by rememberUpdatedState(onOpen)
    val now by rememberUpdatedState(today)

    Box(modifier) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged { size = it }
                .semantics { contentDescription = "The year $year, ${days.size} days written" }
                .pointerInput(shape) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        touched = shape.dayAt(down.position.x, down.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                touched?.takeIf { it <= now && !change.isConsumed }?.let(open)
                                break
                            }
                            // Sliding off the board lets go without opening anything.
                            touched = shape.dayAt(change.position.x, change.position.y)
                            change.consume()
                        }
                        touched = null
                    }
                },
        ) {
            drawn?.let { drawImage(it.asImageBitmap()) }
            touched?.let { date ->
                val cell = Size(shape.column, shape.row + 4.dp.toPx())
                drawRoundRect(
                    Ink, Offset(shape.centerX(date) - cell.width / 2, shape.centerY(date) - cell.height / 2), cell,
                    CornerRadius(6.dp.toPx()), Stroke(1.5.dp.toPx()),
                )
            }
        }
        // The preview sits in the half the finger is not in.
        touched?.let { date -> Preview(days.find { it.date == date } ?: Day(date), today, photos, date.dayOfMonth > 15) }
    }
}

@Composable
private fun BoxScope.Preview(day: Day, today: LocalDate, photos: Boolean, top: Boolean) {
    val lit = Glyph.lit(Glyph.words(day.text), day.photos.size, day.moodX != null)
    Row(
        Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).fillMaxWidth()
            .clip(RoundedCornerShape(24.dp)).background(Panel).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val first = day.photos.firstOrNull()
        val picture = if (photos && first != null) picture(first, PhotoStore.THUMB_SIDE) else null
        if (picture is Picture.Ready) Image(
            picture.bitmap.asImageBitmap(), null, Modifier.size(128.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop,
        ) else GlyphView(day.date, lit, day.moodX, Modifier.size(128.dp).padding(8.dp), glow = false)
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            BasicText(day.date.plain(), style = Type.title)
            val detail = when {
                day.date > today -> "Still to come"
                day.isEmpty -> if (day.date == today) "Lift to write" else "Nothing written"
                else -> listOfNotNull(moodWord(day.moodX), photoCount(day.photos.size)).joinToString(", ").replaceFirstChar(Char::uppercase)
            }
            if (detail.isNotEmpty()) BasicText(detail, Modifier.padding(top = 2.dp), style = Type.small)
            if (day.text.isNotBlank()) BasicText(
                day.text.trim(), Modifier.padding(top = 8.dp), style = Type.label.copy(fontWeight = null),
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** For TalkBack: the same days as a list, newest first. Only the visible rows exist. */
@Composable
private fun DayList(days: List<Day>, year: Int, today: LocalDate, onOpen: (LocalDate) -> Unit) {
    val written = remember(days) { days.associateBy { it.date } }
    val dates = remember(year, today) { BoardShape(year, 1, 1).days().filter { it <= today }.toList().asReversed() }
    LazyColumn(Modifier.fillMaxSize()) {
        items(dates, key = { it.toEpochDay() }) { date ->
            val day = written[date] ?: Day(date)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(date) }.heightIn(min = 56.dp)
                    .clearAndSetSemantics { contentDescription = day.spoken() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphView(
                    date, Glyph.lit(Glyph.words(day.text), day.photos.size, day.moodX != null), day.moodX,
                    Modifier.size(32.dp), glow = false,
                )
                BasicText(day.spoken(), Modifier.padding(start = 16.dp), style = Type.label)
            }
        }
    }
}
