package io.github.zyvrae.yearglyph

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import io.github.zyvrae.yearglyph.ui.Type
import io.github.zyvrae.yearglyph.ui.drawLines
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A very long day draws only the lines on the screen. They must look exactly as if all had been drawn. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LongTextTest {
    private val density = Density(2f)
    private val measurer = TextMeasurer(createFontFamilyResolver(ApplicationProvider.getApplicationContext()), density, LayoutDirection.Ltr, 64)
    private val width = 600
    private val height = 900

    private fun picture(top: Float, draw: DrawScope.() -> Unit) = ImageBitmap(width, height).also { bitmap ->
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
            clipRect { translate(top = -top) { draw() } }
        }
    }.asAndroidBitmap()

    private fun same(words: AnnotatedString) {
        val all = measurer.measure(words, Type.body, constraints = Constraints.fixedWidth(width))
        assertTrue(all.size.height > 3 * height)
        for (top in listOf(0f, 333f, all.size.height / 2f, all.size.height - height.toFloat(), all.size.height - 100f)) {
            val expected = picture(top) { drawText(all) }
            val actual = picture(top) { drawLines(all, measurer, top, top + height) }
            assertTrue("Different at $top", expected.sameAs(actual))
        }
    }

    @Test fun oneEndlessParagraph() = same(AnnotatedString("The sea was quiet and somebody sang slowly by the window. ".repeat(80)))

    @Test fun manyParagraphsAndScripts() = same(
        AnnotatedString(
            ("Home again.\n\n\nಇಂದು ಮಳೆ ಬಂತು, ನಾವು ಮನೆಯಲ್ಲಿ ಇದ್ದೆವು ಮತ್ತು ಚಹಾ ಕುಡಿದೆವು.\nஇன்று மழை பெய்தது, நாங்கள் வீட்டில் இருந்தோம்.\n" +
                "היום ירד גשם ונשארנו בבית, 3 cups of tea, עד הערב ואחר כך הלכנו לישון מוקדם.\n👩‍👩‍👧‍👦 and 🌧️ all day long, a\tb\n").repeat(12),
        ),
    )

    @Test fun theWordBeingTypedIsUnderlined() {
        val words = "The sea was quiet and somebody sang slowly by the window. ".repeat(80)
        same(AnnotatedString(words, listOf(AnnotatedString.Range(SpanStyle(textDecoration = TextDecoration.Underline), 4, 30))))
    }
}
