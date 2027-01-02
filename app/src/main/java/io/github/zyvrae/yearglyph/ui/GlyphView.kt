package io.github.zyvrae.yearglyph.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.zyvrae.yearglyph.glyph.Glyph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private val Unlit = Color(0xFF3A3C42)

/** A day's glyph. Dots gained while it is on screen pop in one by one, in the glyph's own order. */
@Composable
fun GlyphView(date: LocalDate, lit: Int, moodX: Double?, modifier: Modifier = Modifier, unlit: Boolean = true, glow: Boolean = true) {
    key(date) {
        val order = remember { Glyph.order(date) }
        val still = LocalStill.current
        val grown = remember { List(Glyph.CELLS) { Animatable(if (it < lit) 1f else 0f) } }
        var shown by remember { mutableIntStateOf(lit) }
        LaunchedEffect(lit) {
            val from = shown
            shown = lit
            grown.forEachIndexed { rank, dot ->
                val target = if (rank < lit) 1f else 0f
                launch {
                    when {
                        still -> dot.snapTo(target)
                        target == 1f && dot.value < 1f -> {
                            delay(70L * (rank - from).coerceAtLeast(0))
                            dot.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
                        }
                        else -> dot.animateTo(target, tween(120))
                    }
                }
            }
        }
        val color by animateColorAsState(Color(Glyph.color(moodX)), tween(if (still) 0 else 220), label = "mood")
        Canvas(modifier) {
            val pitch = size.minDimension / Glyph.SIDE
            val radius = pitch * 0.4f
            if (glow && lit > 0) {
                val reach = size.minDimension * 0.95f
                drawCircle(
                    Brush.radialGradient(
                        0f to color.copy(alpha = 0.20f), 0.45f to color.copy(alpha = 0.08f), 1f to Color.Transparent,
                        center = center, radius = reach,
                    ),
                    reach,
                )
            }
            Glyph.forEachDot(order) { row, column, rank ->
                val at = Offset((column + 0.5f) * pitch, (row + 0.5f) * pitch)
                val grow = grown[rank].value
                if (unlit) drawCircle(Unlit, pitch * 0.09f, at)
                if (grow > 0f) drawCircle(lerp(Color.White, color, grow.coerceIn(0f, 1f)), radius * grow, at)
            }
        }
    }
}

/** A glyph that only changes as a whole, for cards and lists: nothing in it is animated or remembered per dot. */
@Composable
fun StillGlyph(date: LocalDate, lit: Int, moodX: Double?, modifier: Modifier = Modifier) {
    val order = remember(date) { Glyph.order(date) }
    Canvas(modifier) {
        val pitch = size.minDimension / Glyph.SIDE
        val color = Color(Glyph.color(moodX))
        Glyph.forEachDot(order) { row, column, rank ->
            val on = rank < lit
            drawCircle(if (on) color else Unlit, pitch * if (on) 0.4f else 0.09f, Offset((column + 0.5f) * pitch, (row + 0.5f) * pitch))
        }
    }
}
