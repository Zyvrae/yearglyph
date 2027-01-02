package io.github.zyvrae.yearglyph.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints

/**
 * Draws the lines of [text] that touch [from]..[to], and no others. Compose always draws all of them, and Android
 * before version 12 copies the whole text for each one.
 *
 * The lines are laid out again, one paragraph at a time: a line that starts where it started before breaks where
 * it broke before. `LongTextTest` compares the two.
 */
fun DrawScope.drawLines(text: TextLayoutResult, measurer: TextMeasurer, from: Float, to: Float) {
    val words = text.layoutInput.text
    if (words.isEmpty() || to <= 0f || from >= text.size.height) return
    var line = text.getLineForVerticalPosition(from.coerceAtLeast(0f))
    val last = text.getLineForVerticalPosition(to)
    while (line <= last) {
        val first = line
        val start = text.getLineStart(first)
        while (line < last && words[text.getLineEnd(line) - 1] != '\n') line++
        val end = text.getLineEnd(line).let { if (it > start && words[it - 1] == '\n') it - 1 else it }
        line++
        if (end <= start) continue
        val direction = if (text.getParagraphDirection(start) == ResolvedTextDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr
        val part = measurer.measure(
            words.subSequence(start, end), text.layoutInput.style.copy(textDirection = direction),
            constraints = Constraints.fixedWidth(text.size.width),
        )
        drawText(part, topLeft = Offset(0f, text.getLineBaseline(first) - part.getLineBaseline(0)))
    }
}
