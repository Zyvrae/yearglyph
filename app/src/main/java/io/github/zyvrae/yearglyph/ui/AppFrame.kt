package io.github.zyvrae.yearglyph.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
private val BarGap = 16.dp

/**
 * A page with the floating bar over it, in the app and in the screenshots alike. [content] is told how much
 * room the bar and its fade take, so that the end of a page can scroll clear of both.
 *
 * With [fade], the page sinks into black before it reaches the bar.
 */
@Composable
fun AppFrame(
    tab: Tab,
    onTab: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    bar: Boolean = true,
    fade: Boolean = true,
    insets: WindowInsets = WindowInsets.safeDrawing,
    content: @Composable (room: Dp) -> Unit,
) {
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(60.dp) }
    Box(modifier.fillMaxSize().background(Black)) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(insets)) { content(FadeHeight + barHeight + BarGap) }
        if (bar) Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .then(
                    if (fade) Modifier.background(
                        with(density) { Brush.verticalGradient(0f to Color.Transparent, 1f to Black, endY = FadeHeight.toPx()) },
                    ) else Modifier,
                )
                .padding(top = FadeHeight)
                .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(bottom = BarGap),
            contentAlignment = Alignment.Center,
        ) {
            BottomBar(tab, onTab, Modifier.onSizeChanged { barHeight = with(density) { it.height.toDp() } })
        }
    }
}
