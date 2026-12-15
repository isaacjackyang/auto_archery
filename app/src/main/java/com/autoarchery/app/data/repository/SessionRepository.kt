package com.autoarchery.app.data.repository

import android.os.Build
import androidx.room.withTransaction
import com.autoarchery.app.data.local.AutoArcheryDatabase
import com.autoarchery.app.domain.SessionCore
import com.autoarchery.app.data.local.dao.ArrowShotDao
import com.autoarchery.app.data.local.dao.CoachNoteDao
import com.autoarchery.app.data.local.dao.OperationLogDao
import com.autoarchery.app.data.local.dao.SessionExportDao
import com.autoarchery.app.data.local.dao.TrainingEndDao
import com.autoarchery.app.data.local.dao.TrainingSessionDao
import com.autoarchery.app.data.local.entity.ArrowShotEntity
import com.autoarchery.app.data.local.entity.CoachNoteEntity
import com.autoarchery.app.data.local.entity.OperationLogEntity
import com.autoarchery.app.data.local.entity.TrainingEndEntity
import com.autoarchery.app.data.local.entity.TrainingSessionEntity
import com.autoarchery.app.domain.ShotScoreResult
import com.autoarchery.app.domain.calculateShotScore
import com.autoarchery.app.domain.clockHour
import com.autoarchery.app.domain.distance
import com.autoarchery.app.domain.mmToNormalized as domainMmToNormalized
import com.autoarchery.app.domain.normalizedToMm as domainNormalizedToMm
import com.autoarchery.app.domain.relativeToSpotCenter
import com.autoarchery.app.domain.visibleSpotRadiusMm as domainVisibleSpotRadiusMm
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.sqrt
import java.util.UUID

data class SessionSetupInput(
    val athleteId: String,
    val athleteName: String,
    val distanceM: Int,
    val arrowsPerEnd: Int,
    val targetFaceCode: String,
    val trainingGoal: String,
    val location: String = "",
    val tags: String = "",
    val conditions: String = "",
)

data class SessionBundle(
    val session: TrainingSessionEntity,
    val ends: List<TrainingEndEntity>,
    val currentEnd: TrainingEndEntity,
    val arrows: List<ArrowShotEntity>,
)

data class SessionDetailBundle(
    val session: TrainingSessionEntity,
    val ends: List<TrainingEndEntity>,
    val arrowsByEnd: Map<String, List<ArrowShotEntity>>,
    val notes: List<CoachNoteEntity>,
    val comparisonSession: TrainingSessionEntity?,
)

data class SessionCalibrationInput(
    val centerXPx: Float,
    val centerYPx: Float,
    val radiusXPx: Float,
    val radiusYPx: Float,
    val rotationDeg: Float,
    val confidence: Float,
)

data class RecordedShotResult(
    val shotId: String,
    val scoreValue: Int,
    val isX: Boolean,
    val clockHour: Int,
    val xMm: Float,
    val yMm: Float,
    val confidence: Float,
)

class SessionRepository(
    private val database: AutoArcheryDatabase,
    private val trainingSessionDao: TrainingSessionDao,
    private val trainingEndDao: TrainingEndDao,
    private val arrowShotDao: ArrowShotDao,
    private val coachNoteDao: CoachNoteDao,
    private val operationLogDao: OperationLogDao,
    private val sessionExportDao: SessionExportDao,
) {
    suspend fun getLatestSession(): TrainingSessionEntity? = trainingSessionDao.getLatest()

    suspend fun getSession(sessionId: String): TrainingSessionEntity? = trainingSessionDao.getById(sessionId)

    suspend fun getRecentSessions(limit: Int = 5): List<TrainingSessionEntity> =
        trainingSessionDao.getAll().take(limit)

    suspend fun getBundle(sessionId: String): SessionBundle? = database.withTransaction {
        val session = trainingSessionDao.getById(sessionId) ?: return@withTransaction null
        val ends = trainingEndDao.getForSession(sessionId)
        val currentEnd = ends.lastOrNull { it.status != "COMPLETED" } ?: ends.lastOrNull() ?: return@withTransaction null
        val arrows = arrowShotDao.getForEnd(currentEnd.id)
        return@withTransaction SessionBundle(
            session = session,
            ends = ends,
            currentEnd = currentEnd,
            arrows = arrows,
        )
    }

    suspend fun getSessionDetail(sessionId: String): SessionDetailBundle? = database.withTransaction {
        val session = trainingSessionDao.getById(sessionId) ?: return@withTransaction null
        val ends = trainingEndDao.getForSession(sessionId)
        val arrowsByEnd = ends.associate { trainingEnd ->
            trainingEnd.id to arrowShotDao.getForEnd(trainingEnd.id)
        }
        return@withTransaction SessionDetailBundle(
            session = session,
            ends = ends,
            arrowsByEnd = arrowsByEnd,
            notes = coachNoteDao.getForSession(sessionId),
            comparisonSession = trainingSessionDao.comparison(session.athleteId, session.distanceM, session.targetFaceCode, session.startedAt),
        )
    }

    suspend fun createSession(input: SessionSetupInput): String = database.withTransaction {
        val now = System.currentTimeMillis()
        val sessionId = UUID.randomUUID().toString()
        val previousSession = trainingSessionDao.comparison(input.athleteId, input.distanceM, input.targetFaceCode, now)
        val session = TrainingSessionEntity(
            id = sessionId,
            athleteId = input.athleteId,
            title = "${input.distanceM}m ${input.athleteName}",
            athleteName = input.athleteName,
            startedAt = now,
            distanceM = input.distanceM,
            targetFaceCode = input.targetFaceCode,
            arrowsPerEnd = input.arrowsPerEnd,
            arrowDiameterMm = 5.5f,
            trainingGoal = input.trainingGoal.trim().ifBlank { null },
            locationName = input.location.trim().ifBlank { null },
            drillTagsJson = input.tags.split(",", "，","|").map { it.trim() }.filter { it.isNotEmpty() }
                .distinct().joinToString("|").ifBlank { null },
            environmentNote = input.conditions.trim().ifBlank { null },
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            cameraMode = "PENDING",
            comparisonBaselineSessionId = previousSession?.id,
            createdAt = now,
            updatedAt = now,
        )
        val firstEnd = TrainingEndEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            endIndex = 1,
            startedAt = now,
            status = "ACTIVE",
            expectedArrowCount = input.arrowsPerEnd,
            detectedArrowCount = 0,
            subtotalScore = 0,
            xCount = 0,
            tenCount = 0,
            createdAt = now,
            updatedAt = now,
        )
        trainingSessionDao.upsert(session)
        trainingEndDao.upsert(firstEnd)
        return@withTransaction sessionId
    }

    suspend fun updateCameraProfile(
        sessionId: String,
        cameraMode: String,
        cameraLensId: String?,
    ) = database.withTransaction {
        val session = trainingSessionDao.getById(sessionId) ?: return@withTransaction
        if (session.endedAt != null) return@withTransaction
        if (session.cameraMode == cameraMode && session.cameraLensId == cameraLensId) return@withTransaction
        trainingSessionDao.upsert(
            session.copy(
                cameraMode = cameraMode,
                cameraLensId = cameraLensId,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun updateCalibration(
        sessionId: String,
        calibration: SessionCalibrationInput,
    ) = database.withTransaction {
        val session = trainingSessionDao.getById(sessionId) ?: return@withTransaction
        if (session.endedAt != null) return@withTransaction
        trainingSessionDao.upsert(
            session.copy(
                calibrationCenterXPx = calibration.centerXPx,
                calibrationCenterYPx = calibration.centerYPx,
                calibrationRadiusXPx = calibration.radiusXPx,
                calibrationRadiusYPx = calibration.radiusYPx,
                calibrationRotationDeg = calibration.rotationDeg,
                calibrationConfidence = calibration.confidence,
                calibrationUpdatedAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun recordDetectedShot(
        sessionId: String,
        xNormalized: Float,
        yNormalized: Float,
        confidence: Float,
        endId: String,
        eventId: String,
        manual: Boolean = false,
    ): RecordedShotResult? = database.withTransaction {
        val bundle = getBundle(sessionId) ?: return@withTransaction null
        if (bundle.currentEnd.id != endId || !bundle.can(SessionCore.APPEND)) return@withTransaction null
        if (arrowShotDao.getById(eventId) != null) return@withTransaction null
        require(xNormalized in -1f..1f && yNormalized in -1f..1f)

        val xMm = domainNormalizedToMm(xNormalized, bundle.session.targetFaceCode)
        val yMm = domainNormalizedToMm(yNormalized, bundle.session.targetFaceCode)

        val score = calculateShotScore(
            xMm = xMm,
            yMm = yMm,
            targetFaceCode = bundle.session.targetFaceCode,
            arrowDiameterMm = bundle.session.arrowDiameterMm,
        )
        val relativeToSpot = relativeToSpotCenter(xMm, yMm, bundle.session.targetFaceCode)
        val nextIndex = (1..bundle.currentEnd.expectedArrowCount).first { i -> bundle.arrows.none { it.arrowIndex == i } }
        val now = System.currentTimeMillis()
        val shotId = eventId
        val method = if (manual) "MANUAL_ADD" else "AUTO_DETECTED"
        val shot = ArrowShotEntity(
            id = shotId,
            endId = bundle.currentEnd.id,
            arrowIndex = nextIndex,
            detectedAt = now,
            scoreValue = score.scoreValue,
            isX = score.isX,
            clockHour = clockHour(xMm, yMm, bundle.session.targetFaceCode),
            angleDeg = angleDeg(relativeToSpot.xMm, relativeToSpot.yMm),
            radiusMm = distance(relativeToSpot.xMm, relativeToSpot.yMm),
            xMm = xMm,
            yMm = yMm,
            confidence = confidence,
            autoScoreValue = score.scoreValue,
            autoIsX = score.isX,
            autoXMm = xMm,
            autoYMm = yMm,
            resultStatus = "REVIEW_REQUIRED",
            inputMethod = method,
            announceText = "${clockHour(xMm, yMm, bundle.session.targetFaceCode)} o'clock, ${score.scoreValue}",
        )
        arrowShotDao.upsert(shot)
        operationLogDao.insert(
            OperationLogEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                endId = bundle.currentEnd.id,
                arrowShotId = shotId,
                operationType = method,
                createdAt = now,
            ),
        )
        refreshEndAndSessionStats(sessionId)
        return@withTransaction RecordedShotResult(
            shotId = shotId,
            scoreValue = score.scoreValue,
            isX = score.isX,
            clockHour = clockHour(xMm, yMm, bundle.session.targetFaceCode),
            xMm = xMm,
            yMm = yMm,
            confidence = confidence,
        )
    }

    suspend fun deleteLastShot(sessionId: String, selected: String? = null): String? = database.withTransaction {
        val bundle = getBundle(sessionId) ?: return@withTransaction null
        if (!bundle.open) return@withTransaction null
        val shot = bundle.arrows.lastOrNull { selected == null || it.id == selected } ?: return@withTransaction null
        val now = System.currentTimeMillis()
        arrowShotDao.upsert(
            shot.copy(
                isDeleted = true,
                deletedAt = now,
            ),
        )
        operationLogDao.insert(
            OperationLogEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                endId = bundle.currentEnd.id,
                arrowShotId = shot.id,
                operationType = if (selected == null) "DELETE_LAST" else "REJECT",
                createdAt = now,
            ),
        )
        refreshEndAndSessionStats(sessionId)
        return@withTransaction shot.id
    }

    suspend fun restoreDeletedShot(sessionId: String, shotId: String): Boolean = database.withTransaction {
        val bundle = getBundle(sessionId) ?: return@withTransaction false
        val shot = arrowShotDao.getById(shotId) ?: return@withTransaction false
        if (!bundle.open) return@withTransaction false
        val index = com.autoarchery.app.domain.restoredArrowIndex(
            shot.isDeleted, shot.endId == bundle.currentEnd.id, bundle.currentEnd.status == "COMPLETED",
            bundle.currentEnd.expectedArrowCount, bundle.arrows.map { it.arrowIndex }, shot.arrowIndex,
        ) ?: return@withTransaction false
        arrowShotDao.upsert(shot.copy(isDeleted = false, deletedAt = null, arrowIndex = index))
        operationLogDao.insert(OperationLogEntity(id = UUID.randomUUID().toString(), sessionId = sessionId,
            endId = shot.endId, arrowShotId = shot.id, operationType = "UNDO_DELETE", createdAt = System.currentTimeMillis()))
        refreshEndAndSessionStats(sessionId)
        return@withTransaction true
    }

    suspend fun clearCurrentEndShots(sessionId: String) = database.withTransaction {
        val bundle = getBundle(sessionId) ?: return@withTransaction
        if (!bundle.open || bundle.arrows.isEmpty()) return@withTransaction
        val now = System.currentTimeMillis()
        bundle.arrows.forEach { shot ->
            arrowShotDao.upsert(
                shot.copy(
                    isDeleted = true,
                    deletedAt = now,
                ),
            )
        }
        operationLogDao.insert(
            OperationLogEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                endId = bundle.currentEnd.id,
                operationType = "CLEAR_CURRENT_END",
                createdAt = now,
            ),
        )
        refreshEndAndSessionStats(sessionId)
    }

    suspend fun updateShotStatus(shotId: String, status: String, isEdited: Boolean = false) = database.withTransaction {
        val shot = arrowShotDao.getById(shotId) ?: return@withTransaction
        if (!editable(shot)) return@withTransaction
        arrowShotDao.upsert(
            shot.copy(
                resultStatus = status,
                isManuallyCorrected = shot.isManuallyCorrected || isEdited,
                confirmedAt = if (status == "CONFIRMED" || status == "CORRECTED") System.currentTimeMillis() else null,
            ),
        )
        val end = trainingEndDao.getById(shot.endId) ?: return@withTransaction
        refreshEndAndSessionStats(end.sessionId)
    }

    suspend fun applyShotCorrection(
        shotId: String,
        correctedXMm: Float,
        correctedYMm: Float,
    ) = database.withTransaction {
        val shot = arrowShotDao.getById(shotId) ?: return@withTransaction
        if (!editable(shot)) return@withTransaction
        val end = trainingEndDao.getById(shot.endId) ?: return@withTransaction
        val session = trainingSessionDao.getById(end.sessionId) ?: return@withTransaction
        val now = System.currentTimeMillis()
        val correctedResult = calculateShotCorrection(
            xMm = correctedXMm,
            yMm = correctedYMm,
            targetFaceCode = session.targetFaceCode,
            arrowDiameterMm = session.arrowDiameterMm,
        )
        val relativeToSpot = relativeToSpotCenter(correctedXMm, correctedYMm, session.targetFaceCode)
        arrowShotDao.upsert(
            shot.copy(
                correctedScoreValue = correctedResult.scoreValue,
                correctedIsX = correctedResult.isX,
                correctedXMm = correctedResult.xMm,
                correctedYMm = correctedResult.yMm,
                isManuallyCorrected = true,
                resultStatus = "CORRECTED",
                confirmedAt = now,
                clockHour = clockHour(correctedXMm, correctedYMm, session.targetFaceCode),
                angleDeg = angleDeg(relativeToSpot.xMm, relativeToSpot.yMm),
                radiusMm = distance(relativeToSpot.xMm, relativeToSpot.yMm),
                announceText = "${clockHour(correctedXMm, correctedYMm, session.targetFaceCode)} o'clock, ${correctedResult.scoreValue}",
            ),
        )
        operationLogDao.insert(
            OperationLogEntity(
                id = UUID.randomUUID().toString(),
                sessionId = session.id,
                endId = end.id,
                arrowShotId = shot.id,
                operationType = "ADJUST_POINT",
                createdAt = now,
            ),
        )
        refreshEndAndSessionStats(session.id)
    }

    private val SessionBundle.open: Boolean
        get() = session.endedAt == null && currentEnd.status == "ACTIVE"

    private val ArrowShotEntity.approved: Boolean
        get() = resultStatus == "CONFIRMED" || resultStatus == "CORRECTED"

    private fun SessionBundle.can(action: Int) = open && SessionCore.allowed(
        arrows.size, currentEnd.expectedArrowCount, arrows.count { !it.approved }, action)

    private suspend fun editable(shot: ArrowShotEntity): Boolean {
        if (shot.isDeleted) return false
        val end = trainingEndDao.getById(shot.endId) ?: return false
        val bundle = getBundle(end.sessionId) ?: return false
        return bundle.open && bundle.currentEnd.id == shot.endId
    }

    suspend fun confirmCurrentEnd(sessionId: String, endId: String, early: Boolean = false): Boolean = database.withTransaction {
        val bundle = getBundle(sessionId) ?: return@withTransaction false
        if (bundle.currentEnd.id != endId || !bundle.can(if (early) SessionCore.CLOSE_EARLY else SessionCore.CLOSE)) return@withTransaction false
        val now = System.currentTimeMillis()
        trainingEndDao.upsert(
            bundle.currentEnd.copy(
                status = "COMPLETED",
                completedAt = now,
                updatedAt = now,
            ),
        )
        trainingEndDao.upsert(
            TrainingEndEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                endIndex = bundle.currentEnd.endIndex + 1,
                startedAt = now,
                status = "ACTIVE",
                expectedArrowCount = bundle.session.arrowsPerEnd,
                detectedArrowCount = 0,
                subtotalScore = 0,
                xCount = 0,
                tenCount = 0,
                createdAt = now,
                updatedAt = now,
            ),
        )
        refreshEndAndSessionStats(sessionId)
        return@withTransaction true
    }

    suspend fun finish(id: String, endId: String): Boolean = database.withTransaction {
        val bundle = getBundle(id) ?: return@withTransaction false
        if (bundle.currentEnd.id != endId || !bundle.can(SessionCore.FINISH) || bundle.session.totalArrows == 0)
            return@withTransaction false
        val now = System.currentTimeMillis()
        val hasEntries = bundle.arrows.isNotEmpty()
        trainingEndDao.upsert(bundle.currentEnd.copy(
            status = if (hasEntries) "COMPLETED" else "CLOSED_EMPTY",
            completedAt = now, updatedAt = now))
        trainingSessionDao.upsert(bundle.session.copy(endedAt = now, updatedAt = now,
            totalEnds = bundle.ends.count { it.status == "COMPLETED" } + if (hasEntries) 1 else 0))
        operationLogDao.insert(OperationLogEntity(id=UUID.randomUUID().toString(),sessionId=id,
            operationType="FINISH",createdAt=now))
        true
    }

    suspend fun addNote(session: String, end: String?, row: String?, message: String) = database.withTransaction {
        require(message.isNotBlank() && trainingSessionDao.getById(session) != null)
        require(end == null || trainingEndDao.getById(end)?.sessionId == session)
        require(row == null || (end != null && arrowShotDao.getById(row)?.endId == end))
        val now = System.currentTimeMillis()
        coachNoteDao.upsert(CoachNoteEntity(UUID.randomUUID().toString(), session, end, row,
            if (row != null) "ENTRY" else if (end != null) "END" else "SESSION", message.trim(), now, now))
    }

    private suspend fun refreshEndAndSessionStats(sessionId: String) {
        val bundle = getBundle(sessionId) ?: return
        val confirmed = bundle.arrows.filter { it.approved }
        val packed = confirmed.fold(0L) { bits, row ->
            val flags = if (row.effectiveIsX) 48 else 32
            (bits shl 8) or (row.effectiveScoreValue or flags).toLong()
        }
        val totals = SessionCore.totals(packed)
        val endMetrics = computeEndMetrics(confirmed, bundle.session.targetFaceCode)
        val updatedEnd = bundle.currentEnd.copy(
            detectedArrowCount = confirmed.size,
            subtotalScore = totals and 255,
            tenCount = (totals ushr 16) and 255,
            xCount = (totals ushr 24) and 255,
            groupCtcMm = endMetrics.groupCtcMm,
            accuracyOffsetMm = endMetrics.accuracyOffsetMm,
            precisionMeanRadiusMm = endMetrics.precisionMeanRadiusMm,
            cpkX = endMetrics.cpkX,
            cpkY = endMetrics.cpkY,
            reviewRequired = bundle.arrows.any { it.resultStatus == "REVIEW_REQUIRED" },
            updatedAt = System.currentTimeMillis(),
        )
        trainingEndDao.upsert(updatedEnd)

        val session = bundle.session
        val allEnds = trainingEndDao.getForSession(sessionId)
        val totalScore = allEnds.sumOf { it.subtotalScore }
        val totalArrows = allEnds.sumOf { it.detectedArrowCount }
        val avgScore = if (totalArrows == 0) 0f else totalScore.toFloat() / totalArrows.toFloat()
        trainingSessionDao.upsert(
            session.copy(
                totalEnds = allEnds.count { it.status == "COMPLETED" },
                totalArrows = totalArrows,
                totalScore = totalScore,
                avgScore = avgScore,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    private fun computeEndMetrics(
        arrows: List<ArrowShotEntity>,
        targetFaceCode: String,
    ): ComputedEndMetrics {
        if (arrows.isEmpty()) {
            return ComputedEndMetrics()
        }

        val points = arrows.map { it.effectiveXMm to it.effectiveYMm }
        val centerX = points.map { it.first }.average().toFloat()
        val centerY = points.map { it.second }.average().toFloat()
        val meanRadius = points
            .map { (x, y) -> distance(x - centerX, y - centerY) }
            .average()
            .toFloat()
        val maxDistance = points
            .flatMapIndexed { index, start ->
                points.drop(index + 1).map { end -> distance(start.first - end.first, start.second - end.second) }
            }
            .maxOrNull()

        val xValues = points.map { it.first }
        val yValues = points.map { it.second }
        val specLimitMm = domainVisibleSpotRadiusMm(targetFaceCode) / 10f

        return ComputedEndMetrics(
            groupCtcMm = maxDistance,
            accuracyOffsetMm = distance(centerX, centerY),
            precisionMeanRadiusMm = meanRadius,
            cpkX = calculateCpk(xValues, specLimitMm),
            cpkY = calculateCpk(yValues, specLimitMm),
        )
    }

    private fun calculateCpk(values: List<Float>, specLimit: Float): Float? {
        if (values.size < 2) return null

        val mean = values.average().toFloat()
        val variance = values
            .map { (it - mean).pow(2) }
            .average()
            .toFloat()
        val standardDeviation = sqrt(variance)
        if (standardDeviation <= 0.0001f) {
            return if (abs(mean) <= specLimit) 2f else 0f
        }

        return ((specLimit - abs(mean)) / (3f * standardDeviation)).coerceAtLeast(0f)
    }

    fun calculateShotCorrection(
        xMm: Float,
        yMm: Float,
        targetFaceCode: String,
        arrowDiameterMm: Float,
    ): ShotScoreResult = calculateShotScore(
        xMm = xMm,
        yMm = yMm,
        targetFaceCode = targetFaceCode,
        arrowDiameterMm = arrowDiameterMm,
    )

    fun outerRadiusMm(targetFaceCode: String): Float = domainVisibleSpotRadiusMm(targetFaceCode)

    fun normalizedToMm(value: Float, targetFaceCode: String): Float = domainNormalizedToMm(value, targetFaceCode)

    fun mmToNormalized(value: Float, targetFaceCode: String): Float = domainMmToNormalized(value, targetFaceCode)

    private fun angleDeg(xMm: Float, yMm: Float): Float =
        Math.toDegrees(atan2(yMm.toDouble(), xMm.toDouble())).toFloat()

    private data class ComputedEndMetrics(
        val groupCtcMm: Float? = null,
        val accuracyOffsetMm: Float? = null,
        val precisionMeanRadiusMm: Float? = null,
        val cpkX: Float? = null,
        val cpkY: Float? = null,
    )

    private val ArrowShotEntity.effectiveScoreValue: Int
        get() = correctedScoreValue ?: scoreValue

    private val ArrowShotEntity.effectiveIsX: Boolean
        get() = correctedIsX ?: isX

    private val ArrowShotEntity.effectiveXMm: Float
        get() = correctedXMm ?: xMm

    private val ArrowShotEntity.effectiveYMm: Float
        get() = correctedYMm ?: yMm
}
