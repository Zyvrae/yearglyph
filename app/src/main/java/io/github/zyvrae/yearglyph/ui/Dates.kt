package io.github.zyvrae.yearglyph.ui

import io.github.zyvrae.yearglyph.data.Day
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val big = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val shortMonth = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
private val plain = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

fun LocalDate.big(): String = format(big).uppercase(Locale.ENGLISH)
/** "JAN", for the big dotted letters. */
fun LocalDate.month(): String = format(shortMonth).uppercase(Locale.ENGLISH)
fun LocalDate.plain(): String = format(plain)
fun LocalDate.dayLine() = "${format(weekday)}, day $dayOfYear of ${lengthOfYear()}"
fun LocalDate.withWeekday() = "${format(weekday)} ${plain()}"

fun savedLine(editedAt: Long, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    val at = Instant.ofEpochMilli(editedAt).atZone(zone)
    val clock = at.format(time)
    return if (at.toLocalDate() == today) "Saved $clock" else "Saved ${at.toLocalDate().plain()}, $clock"
}

private fun Double.third() = if (this < 0.35) 0 else if (this > 0.65) 2 else 1

/** 0 bad, 1 okay, 2 good. */
fun moodLevel(x: Double): Int = x.third()

fun moodWord(x: Double?): String? = x?.let { listOf("bad day", "okay day", "good day")[it.third()] }

fun energyWord(y: Double): String = listOf("tired", "in between", "energetic")[y.third()]

/** The whole mood in words: "Good and energetic", or "Good day" when neither tired nor energetic. */
fun moodLine(x: Double, y: Double): String =
    if (y.third() == 1) moodWord(x)!!.sentence() else "${listOf("Bad", "Okay", "Good")[x.third()]} and ${energyWord(y)}"

fun String.sentence() = replaceFirstChar(Char::uppercase)

fun photoCount(n: Int): String? = when (n) { 0 -> null; 1 -> "1 photo"; else -> "$n photos" }

/** What TalkBack says: "3 March, good day, 2 photos". */
fun Day.spoken(): String =
    if (isEmpty) "${date.plain()}, nothing written"
    else listOfNotNull(date.plain(), moodWord(moodX) ?: "written", photoCount(photos.size)).joinToString(", ")
