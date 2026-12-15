package com.autoarchery.app

import com.autoarchery.app.data.local.entity.TrainingSessionEntity
import com.autoarchery.app.ui.metrics.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class ProfileStatsTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private val today = LocalDate.of(2026, 1, 1)
    private fun row(daysAgo: Long, hour: Int = 8, count: Int = 1, score: Int = 8): TrainingSessionEntity {
        val epoch = today.minusDays(daysAgo).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        return TrainingSessionEntity(
            id = epoch.toString(), athleteId = "A", title = "Session", startedAt = epoch, endedAt = epoch + 1,
            distanceM = 18, targetFaceCode = "FACE_122CM", arrowsPerEnd = 6, arrowDiameterMm = 5f,
            deviceModel = "test", cameraMode = "", createdAt = epoch, updatedAt = epoch,
            totalScore = score, totalArrows = count,
        )
    }

    @Test fun reviewSeparatesPeopleConditionsAndPendingSessions() {
        val rows = completedFor(listOf(row(3), row(2).copy(athleteId = "B"), row(5).copy(endedAt = null),
            row(1, count = 0), row(0, count = 3, score = 20), row(4).copy(distanceM = 30),
            row(6).copy(targetFaceCode = "other")), "A")
        assertEquals(4, rows.size)
        assertEquals(3, rows.byConditions().size)
        val group = rows.byConditions().values.first()
        assertEquals(row(0).id, group.first().id)
        assertEquals(7.0, group.segment()!!.average, 0.001)
        assertNull(emptyList<TrainingSessionEntity>().segment())
    }

    @Test fun timeWindowsCountDistinctLocalDaysAcrossNewYear() {
        val summary = habits(listOf(row(28), row(27, 0), row(20, 6), row(0, 12), row(0, 23), row(-1)), zone, today)
        assertEquals(today.minusDays(27), summary.first)
        assertEquals(28, summary.daily.size)
        assertEquals(2, summary.daily.last())
        assertEquals(1, summary.daily.first())
        assertEquals(summary.sessions, summary.daily.sum())
        assertEquals(3, summary.days)
        assertEquals(4, summary.sessions)
        assertEquals(listOf(1, 1, 0, 2), summary.weekly)
        assertEquals(listOf(1, 1, 1, 1), summary.periods)
    }
}
