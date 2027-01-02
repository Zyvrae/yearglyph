package io.github.zyvrae.yearglyph.ui

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.zyvrae.yearglyph.glyph.Glyph
import kotlin.math.exp
import kotlinx.coroutines.flow.drop

/** True while TalkBack or a similar service explores by touch. */
@Composable
fun exploringByTouch(): Boolean {
    val manager = LocalContext.current.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    var on by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
}

/** Mood is x (0 bad, 1 good) and y (0 tired, 1 energetic). */
@Composable
fun MoodPad(
    question: String,
    initial: Pair<Double, Double>?,
    onSet: (Pair<Double, Double>) -> Unit,
    onSkip: () -> Unit,
    onRemove: () -> Unit,
    sliders: Boolean = exploringByTouch(),
) {
    var x by rememberSaveable { mutableStateOf(initial?.first ?: 0.5) }
    var y by rememberSaveable { mutableStateOf(initial?.second ?: 0.5) }
    var field by remember { mutableStateOf(Rect.Zero) }

    val view = LocalView.current
    LaunchedEffect(Unit) { snapshotFlow { moodLevel(x) }.drop(1).collect { view.tick() } }

    // The empty pointer input keeps touches from falling through to the page below.
    Box(Modifier.fillMaxSize().background(Black).pointerInput(Unit) { }) {
        // Everything that moves is read while drawing, so dragging never rebuilds the layout.
        if (!sliders) Canvas(Modifier.fillMaxSize()) { if (!field.isEmpty) halftone(field, x.toFloat(), y.toFloat()) }

        Column(Modifier.fillMaxSize()) {
            BasicText(
                question,
                Modifier.safeDrawingTop().fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp).semantics { heading() },
                style = TextStyle(fontFamily = Doto, color = Ink, lineHeight = 1.em),
                autoSize = TextAutoSize.StepBased(36.sp, 48.sp, 2.sp),
                maxLines = 3,
            )
            if (sliders) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.Center) {
                    MoodSlider("Bad", "Good", "From bad to good", x, moodWord(x)!!) { x = it }
                    MoodSlider("Tired", "Energetic", "From tired to energetic", y, energyWord(y)) { y = it }
                }
            } else {
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp)
                        .onGloballyPositioned { field = it.boundsInParent() }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                fun move(at: Offset) {
                                    x = (at.x / size.width).coerceIn(0f, 1f).toDouble()
                                    y = 1 - (at.y / size.height).coerceIn(0f, 1f).toDouble()
                                }
                                val down = awaitFirstDown()
                                down.consume()
                                move(down.position)
                                drag(down.id) { it.consume(); move(it.position) }
                            }
                        }
                        .semantics { contentDescription = "Mood field. Left is bad, right is good, up is energetic, down is tired." },
                ) {
                    BasicText("Energetic", Modifier.align(Alignment.TopCenter).tag(), style = Type.label)
                    BasicText("Tired", Modifier.align(Alignment.BottomCenter).tag(), style = Type.label)
                    BasicText("Bad", Modifier.align(Alignment.CenterStart).tag(), style = Type.label)
                    BasicText("Good", Modifier.align(Alignment.CenterEnd).tag(), style = Type.label)
                }
            }
            val line by remember { derivedStateOf { moodLine(x, y) } }
            BasicText(line, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), style = Type.title.copy(textAlign = TextAlign.Center))
            Row(
                Modifier.fillMaxWidth().background(Black).safeDrawingBottom().padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                if (initial == null) PillButton("Skip", onSkip, filled = false) else PillButton("Remove mood", onRemove, filled = false)
                PillButton("Set mood", { onSet(x to y) })
            }
        }
    }
}

private fun Modifier.tag() = background(Black).padding(horizontal = 6.dp, vertical = 2.dp)

private fun DrawScope.halftone(field: Rect, x: Float, y: Float) {
    val point = Offset(field.left + field.width * x, field.bottom - field.height * y)
    val step = 15.dp.toPx()
    val reach = (78 + 62 * y).dp.toPx() // An energetic day spreads further.
    val line = Color(0xFF2A2C31)
    drawLine(line, Offset(field.left, field.center.y), Offset(field.right, field.center.y), 1.dp.toPx())
    drawLine(line, Offset(field.center.x, field.top), Offset(field.center.x, field.bottom), 1.dp.toPx())

    val columns = (size.width / step).toInt() + 1
    val rows = (field.bottom / step).toInt() + 1
    val left = (size.width - (columns - 1) * step) / 2
    val far = ArrayList<Offset>(rows)
    for (c in 0 until columns) {
        val cx = left + c * step
        val color = Color(Glyph.color(((cx - field.left) / field.width).toDouble()))
        far.clear()
        for (r in 0 until rows) {
            val at = Offset(cx, field.bottom - r * step)
            if (at.y < field.top - step) break
            val d = (at - point).getDistance() / reach
            val near = exp(-d * d)
            // Most dots are far from the finger and all alike, so each column draws those in one go.
            if (near < 0.01f) far += at
            else drawCircle(
                lerp(color, Color.White, near * near * near * 0.85f).copy(alpha = 0.22f + 0.78f * near),
                step * (0.07f + 0.53f * near), at,
            )
        }
        drawPoints(far, PointMode.Points, color.copy(alpha = 0.22f), step * 0.14f, StrokeCap.Round)
    }
    val glow = 64.dp.toPx()
    drawCircle(
        Brush.radialGradient(
            0f to Color.White, 0.28f to Color.White.copy(alpha = 0.75f), 0.55f to Color.White.copy(alpha = 0.22f), 1f to Color.Transparent,
            center = point, radius = glow,
        ),
        glow, point,
    )
    drawCircle(Color.White, 17.dp.toPx(), point)
}

@Composable
private fun MoodSlider(low: String, high: String, name: String, value: Double, state: String, onChange: (Double) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            BasicText(low, style = Type.label)
            BasicText(high, style = Type.label)
        }
        Slider(
            value.toFloat(), { onChange(it.toDouble()) },
            Modifier.fillMaxWidth().semantics { contentDescription = name; stateDescription = state },
            steps = 9,
            colors = SliderDefaults.colors(
                thumbColor = Ink, activeTrackColor = Ink, inactiveTrackColor = Panel, activeTickColor = Black, inactiveTickColor = Quiet,
            ),
        )
    }
}
