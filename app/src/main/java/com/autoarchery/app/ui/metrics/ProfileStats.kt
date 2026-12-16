package com.autoarchery.app.ui.metrics

import com.autoarchery.app.data.local.entity.TrainingSessionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class Conditions(val distance: Int, val face: String)

internal fun completedFor(history: List<TrainingSessionEntity>, athlete: String) =
    history.filter { it.athleteId == athlete && it.endedAt != null && it.totalArrows > 0 }
        .sortedByDescending { it.startedAt }

internal fun List<TrainingSessionEntity>.byConditions() =
    groupBy { Conditions(it.distanceM, it.targetFaceCode) }

internal data class Segment(val count: Int, val average: Double)

internal fun List<TrainingSessionEntity>.segment(): Segment? {
    val count = sumOf { it.totalArrows }
    return if (count == 0) null else Segment(count, sumOf { it.totalScore }.toDouble() / count)
}

internal data class Habits(
    val days: Int,
    val sessions: Int,
    val entries: Int,
    val weekly: List<Int>,
    val periods: List<Int>,
    val daily: List<Int>,
    val first: LocalDate,
)

internal fun habits(
    completed: List<TrainingSessionEntity>,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
): Habits {
    val first = today.minusDays(27)
    val days = mutableSetOf<LocalDate>()
    val weekly = MutableList(4) { 0 }
    val periods = MutableList(4) { 0 }
    val daily = MutableList(28) { 0 }
    var entries = 0
    for (session in completed) {
        val time = Instant.ofEpochMilli(session.startedAt).atZone(zone)
        val date = time.toLocalDate()
        if (date < first || date > today) continue
        days += date
        val index = (date.toEpochDay() - first.toEpochDay()).toInt()
        weekly[index / 7]++
        daily[index]++
        periods[time.hour / 6]++
        entries += session.totalArrows
    }
    return Habits(days.size, weekly.sum(), entries, weekly, periods, daily, first)
}
