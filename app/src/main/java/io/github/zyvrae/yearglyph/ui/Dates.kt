package io.github.zyvrae.yearglyph.ui

import io.github.zyvrae.yearglyph.data.Day
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val big = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
private val plain = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

fun LocalDate.big(): String = format(big).uppercase(Locale.ENGLISH)
fun LocalDate.plain(): String = format(plain)
fun LocalDate.dayLine() = "${format(weekday)}, day $dayOfYear of ${lengthOfYear()}"
fun LocalDate.withWeekday() = "${format(weekday)} ${plain()}"

fun savedLine(editedAt: Long, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    val at = Instant.ofEpochMilli(editedAt).atZone(zone)
    val clock = at.format(time)
    return if (at.toLocalDate() == today) "Saved $clock" else "Saved ${at.toLocalDate().plain()}, $clock"
}

fun moodWord(x: Double?): String? = when {
    x == null -> null
    x < 0.35 -> "rough day"
    x > 0.65 -> "good day"
    else -> "middling day"
}

fun photoCount(n: Int): String? = when (n) { 0 -> null; 1 -> "1 photo"; else -> "$n photos" }

/** What TalkBack says: "3 March, good day, 2 photos". */
fun Day.spoken(): String =
    if (isEmpty) "${date.plain()}, nothing written"
    else listOfNotNull(date.plain(), moodWord(moodX) ?: "written", photoCount(photos.size)).joinToString(", ")
