@file:OptIn(ExperimentalTime::class)

package dev.joaosnet.omniflash.core.domain.time

import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Fuso de Belém (UTC−3, sem horário de verão). O CSV do Gran grava a hora em UTC. */
object Belem {
    val zone: TimeZone = FixedOffsetTimeZone(UtcOffset(hours = -3))

    fun fromUtc(date: LocalDate, time: LocalTime): LocalDateTime =
        LocalDateTime(date, time).toInstant(TimeZone.UTC).toLocalDateTime(zone)

    fun today(clock: Clock = Clock.System): LocalDate = clock.todayIn(zone)

    fun timeNow(clock: Clock = Clock.System): LocalTime = clock.now().toLocalDateTime(zone).time
}
