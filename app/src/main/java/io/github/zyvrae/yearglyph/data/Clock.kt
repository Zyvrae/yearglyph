package io.github.zyvrae.yearglyph.data

import java.time.LocalDate
import java.time.LocalDateTime

/** Between midnight and 3:00 the day before is still offered. */
fun lateNightYesterday(now: LocalDateTime): LocalDate? =
    if (now.hour < 3) now.toLocalDate().minusDays(1) else null
