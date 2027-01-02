package io.github.zyvrae.yearglyph.data

import java.time.LocalDate

const val MAX_PHOTOS = 3

data class Day(
    val date: LocalDate,
    val text: String = "",
    val moodX: Double? = null,
    val moodY: Double? = null,
    val photos: List<String> = emptyList(),
    val createdAt: Long = 0,
    val editedAt: Long = 0,
) {
    val isEmpty get() = text.isBlank() && moodX == null && photos.isEmpty()
}
