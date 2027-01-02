package io.github.zyvrae.yearglyph.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val FadeHeight = 40.dp
private val BarGap = 12.dp

/** The system's own bars. The keyboard is left out: only the writing page cares about it. */
val screenInsets: WindowInsets @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/**
 * The pages with the floating bar over them, in the app and in the screenshots alike. Pages fill the whole
 * screen; [content] is told how much room the bar, its fade and the system take at the bottom, so that the
 * end of a page can scroll clear of them.
 */
@Composable
fun AppFrame(
    tab: Tab,
    onTab: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    bar: Boolean = true,
    position: () -> Float = { tab.ordinal.toFloat() },
    insets: WindowInsets = screenInsets,
    content: @Composable (room: Dp) -> Unit,
) {
    val density = LocalDensity.current
    val still = LocalStill.current
    var barHeight by remember { mutableStateOf(60.dp) }
    val system = insets.asPaddingValues()
    Box(modifier.fillMaxSize().background(Black)) {
        content(FadeHeight / 2 + barHeight + BarGap + system.calculateBottomPadding())
        AnimatedVisibility(
            bar, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(if (still) 0 else 180)), exit = fadeOut(tween(if (still) 0 else 90)),
        ) {
            Box(
                Modifier.fillMaxWidth()
                    .background(with(density) { Brush.verticalGradient(0f to Color.Transparent, 1f to Black, endY = FadeHeight.toPx()) })
                    .padding(top = FadeHeight)
                    .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(bottom = BarGap),
                contentAlignment = Alignment.Center,
            ) {
                BottomBar(tab, position, onTab, Modifier.onSizeChanged { barHeight = with(density) { it.height.toDp() } })
            }
        }
    }
}
