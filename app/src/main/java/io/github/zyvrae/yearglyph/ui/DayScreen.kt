package io.github.zyvrae.yearglyph.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.github.zyvrae.yearglyph.data.Day
import io.github.zyvrae.yearglyph.data.MAX_PHOTOS
import io.github.zyvrae.yearglyph.data.PhotoStore
import io.github.zyvrae.yearglyph.glyph.Glyph
import java.time.LocalDate
import kotlin.math.roundToInt

/** Photos on their way to [date]. Places up to [places] belong to them, counting the photos already there. */
data class Copying(val date: LocalDate, val places: Int)

class DayUi(
    val day: Day,
    val today: LocalDate,
    val field: TextFieldValue,
    val ready: Boolean = true,
    val failed: Boolean = false,
    val copying: Copying? = null,
    val canAdd: Boolean = true,
    val yesterday: LocalDate? = null,
    val back: String? = null,
    val message: String? = null,
)

class DayActions(
    val onText: (TextFieldValue) -> Unit = {},
    val onMood: (() -> Unit)? = null,
    val onAddPhoto: () -> Unit = {},
    val onPhoto: (String) -> Unit = {},
    val onYesterday: () -> Unit = {},
    val onBack: () -> Unit = {},
)

private val Margin = 20.dp
private val BigGlyph = 148.dp
private val SmallGlyph = 40.dp
private val TopBar = 60.dp

/**
 * One day. With the keyboard open ([writing]) the big date folds away and the glyph shrinks into a
 * narrow bar at the top, which leaves the rest of the screen to the text.
 */
@Composable
fun DayScreen(ui: DayUi, actions: DayActions, writing: Boolean, modifier: Modifier = Modifier, room: Dp = 0.dp) {
    val date = ui.day.date
    val still = LocalStill.current
    val fold by animateFloatAsState(
        if (writing) 1f else 0f, tween(if (still) 0 else 240, easing = FastOutSlowInEasing), label = "fold",
    )
    val scroll = rememberScrollState()
    var width by remember { mutableIntStateOf(0) }
    var headerHeight by remember { mutableIntStateOf(0) }
    val lit by remember(ui.field.text, ui.day) {
        derivedStateOf { Glyph.lit(Glyph.words(ui.field.text), ui.day.photos.size, ui.day.moodX != null) }
    }
    val saved = when {
        ui.failed -> "Not saved yet. Trying again."
        ui.day.isEmpty -> null
        else -> savedLine(ui.day.editedAt, ui.today)
    }
    val moodLabel = moodWord(ui.day.moodX)?.replaceFirstChar(Char::uppercase) ?: "Add a mood"
    val glyphSpoken = "Glyph with $lit of ${Glyph.CELLS} dots. " + (moodWord(ui.day.moodX) ?: "No mood yet")

    Box(modifier.fillMaxSize().clipToBounds().onSizeChanged { width = it.width }) {
        Column(Modifier.fillMaxSize()) {
            // The narrow bar, open only while writing.
            Box(Modifier.fillMaxWidth().clipToBounds().height(TopBar * fold)) {
                if (fold > 0.5f) Row(
                    Modifier.fillMaxWidth().height(TopBar).graphicsLayer { alpha = fold * 2 - 1 }.padding(horizontal = Margin),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp).clickable(actions.onMood != null, "Set mood", Role.Button) { actions.onMood?.invoke() }
                            .semantics { contentDescription = glyphSpoken },
                    )
                    BasicText(
                        date.withWeekday(), Modifier.weight(1f).padding(start = 8.dp),
                        style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (saved != null) BasicText(saved, Modifier.padding(start = 12.dp), style = Type.small, maxLines = 1)
                }
            }

            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = Margin)) {
                Column(
                    Modifier.fillMaxWidth().clipToBounds().graphicsLayer { alpha = 1 - fold }.layout { measurable, constraints ->
                        val placed = measurable.measure(constraints)
                        headerHeight = placed.height
                        layout(placed.width, (placed.height * (1 - fold)).roundToInt()) {
                            placed.place(0, -(placed.height * fold).roundToInt())
                        }
                    },
                ) {
                    if (ui.back != null) Row(
                        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = actions.onBack).padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BackArrow()
                        BasicText(ui.back, Modifier.padding(start = 6.dp), style = Type.label)
                    } else Spacer(Modifier.height(20.dp))
                    BasicText(
                        dotted(date.big()), Modifier.fillMaxWidth().semantics { heading(); contentDescription = date.plain() },
                        style = Type.body.copy(fontFamily = Doto, lineHeight = 80.sp),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 36.sp, maxFontSize = 84.sp, stepSize = 2.sp),
                    )
                    BasicText(date.dayLine(), Modifier.padding(top = 4.dp), style = Type.quiet)
                    if (ui.yesterday != null) Box(
                        Modifier.padding(top = 16.dp).clip(RoundedCornerShape(16.dp)).background(Panel)
                            .clickable(role = Role.Button, onClick = actions.onYesterday)
                            .fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { BasicText("Still writing about yesterday?", style = Type.label) }
                    Spacer(Modifier.height(16.dp))
                    // The glyph itself is drawn above, so that it can travel. This is its place and its touch target.
                    Column(
                        Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(24.dp))
                            .clickable(
                                remember { MutableInteractionSource() }, null,
                                actions.onMood != null, "Set mood", Role.Button, onClick = { actions.onMood?.invoke() },
                            )
                            .clearAndSetSemantics { contentDescription = glyphSpoken },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.size(BigGlyph))
                        Box(Modifier.height(labelSpace()), contentAlignment = Alignment.Center) {
                            if (actions.onMood != null) BasicText(moodLabel, Modifier.padding(horizontal = 12.dp), style = Type.small, maxLines = 1)
                        }
                    }
                }

                BasicTextField(
                    ui.field, actions.onText,
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    readOnly = !ui.ready,
                    textStyle = Type.body,
                    cursorBrush = SolidColor(Ink),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                ) { inner ->
                    // Plenty to tap while empty. Once something is written, no more than it needs, unless the
                    // keyboard is open: there the photos must not jump at the first letter.
                    val least = if (ui.field.text.isEmpty()) 132.dp else lerp(48.dp, 132.dp, fold)
                    Box(Modifier.fillMaxWidth().heightIn(min = least)) {
                        if (ui.ready && ui.field.text.isEmpty()) {
                            BasicText(if (date == ui.today) "Write about today" else "Write about this day", style = Type.body.copy(color = Quiet))
                        }
                        inner()
                    }
                }

                PhotoRow(ui.day.photos, ui.copying?.takeIf { it.date == date }?.places ?: 0, ui.canAdd, actions, Modifier.padding(top = 20.dp))
                if (ui.message != null) BasicText(ui.message, Modifier.padding(top = 14.dp), style = Type.label)
                if (saved != null && !writing) BasicText(saved, Modifier.padding(top = 14.dp), style = Type.small)
                Spacer(Modifier.height(if (writing) 20.dp else room))
            }
        }

        if (headerHeight > 0) GlyphView(
            date, lit, ui.day.moodX,
            labelSpace().let { label ->
                val density = LocalDensity.current
                Modifier.size(BigGlyph).graphicsLayer {
                    val big = with(density) { BigGlyph.toPx() }
                    val small = with(density) { SmallGlyph.toPx() }
                    val restX = (width - big) / 2
                    val restY = headerHeight - with(density) { label.toPx() } - big - scroll.value
                    val barX = with(density) { (Margin + 4.dp).toPx() }
                    val barY = with(density) { (TopBar - SmallGlyph).toPx() / 2 }
                    transformOrigin = TransformOrigin(0f, 0f)
                    val scale = lerp(1f, small / big, fold)
                    scaleX = scale
                    scaleY = scale
                    translationX = lerp(restX, barX, fold)
                    translationY = lerp(restY, barY, fold)
                }
            },
        )
    }
}

/** Doto is monospaced, so a full space tears the date apart. */
private fun dotted(text: String) = buildAnnotatedString {
    text.forEach { if (it == ' ') withStyle(SpanStyle(letterSpacing = (-0.25).em)) { append(it) } else append(it) }
}

/** Room for one line under the glyph at any text size. */
@Composable
private fun labelSpace() = with(LocalDensity.current) { 18.sp.toDp() } + 14.dp

@Composable
private fun PhotoRow(photos: List<String>, places: Int, canAdd: Boolean, actions: DayActions, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(MAX_PHOTOS) { i ->
            val place = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Panel)
            val id = photos.getOrNull(i)
            when {
                id != null -> Box(
                    place.clickable(role = Role.Button, onClickLabel = "Open") { actions.onPhoto(id) }
                        .semantics { contentDescription = "Photo ${i + 1} of ${photos.size}" },
                    contentAlignment = Alignment.Center,
                ) {
                    when (val picture = picture(id, PhotoStore.THUMB_SIDE)) {
                        is Picture.Ready -> Image(
                            picture.bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        )
                        Picture.Missing -> BasicText("Not on this phone", Modifier.padding(8.dp), style = Type.small.copy(textAlign = TextAlign.Center))
                        Picture.Loading -> Unit
                    }
                }
                i < places -> Box(place, contentAlignment = Alignment.Center) {
                    BasicText("Adding", style = Type.small)
                }
                else -> Box(
                    place.clickable(canAdd, role = Role.Button, onClick = actions.onAddPhoto)
                        .semantics { contentDescription = "Add a photo" },
                    contentAlignment = Alignment.Center,
                ) { Cross() }
            }
        }
    }
}
