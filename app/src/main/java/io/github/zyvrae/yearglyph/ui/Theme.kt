package io.github.zyvrae.yearglyph.ui

import android.animation.ValueAnimator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.zyvrae.yearglyph.R

val Black = Color(0xFF000000)
val Ink = Color(0xFFF4F4F2)
val Quiet = Color(0xFF9A9CA3)
val Panel = Color(0xFF17181B)

/** The sliding pill on a panel. */
val Raised = Color(0xFF2B2D33)

val Onest = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal),
    Font(R.font.onest_medium, FontWeight.Medium),
    Font(R.font.onest_semibold, FontWeight.SemiBold),
)

/** For the big date, the month, the year and the mood question only. Capitals, 36 sp or more. */
val Doto = FontFamily(Font(R.font.doto_black, FontWeight.Black))

object Type {
    val body = TextStyle(fontFamily = Onest, fontSize = 19.sp, lineHeight = 30.sp, color = Ink)
    val label = TextStyle(fontFamily = Onest, fontSize = 15.sp, lineHeight = 20.sp, color = Ink, fontWeight = FontWeight.Medium)
    val quiet = TextStyle(fontFamily = Onest, fontSize = 15.sp, lineHeight = 20.sp, color = Quiet)
    val small = TextStyle(fontFamily = Onest, fontSize = 13.sp, lineHeight = 18.sp, color = Quiet)
    val title = TextStyle(fontFamily = Onest, fontSize = 20.sp, lineHeight = 26.sp, color = Ink, fontWeight = FontWeight.SemiBold)
}

/** True when the phone is set to "remove animations". */
val LocalStill = compositionLocalOf { false }

@Composable
fun YearglyphTheme(content: @Composable () -> Unit) {
    val still = remember { !ValueAnimator.areAnimatorsEnabled() }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ink, onPrimary = Black, background = Black, onBackground = Ink,
            surface = Panel, onSurface = Ink, onSurfaceVariant = Quiet,
            surfaceContainerHigh = Panel, secondaryContainer = Panel,
        ),
    ) { CompositionLocalProvider(LocalStill provides still, content = content) }
}
