package com.autoarchery.app.ui.live

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.autoarchery.app.AutoArcheryApplication
import com.autoarchery.app.R
import com.autoarchery.app.data.local.entity.ArrowShotEntity
import com.autoarchery.app.data.repository.SessionCalibrationInput
import com.autoarchery.app.data.repository.SessionSetupInput
import com.autoarchery.app.domain.clockHour
import com.autoarchery.app.domain.clockLabel
import com.autoarchery.app.domain.mmToNormalized
import com.autoarchery.app.domain.scoreLabel
import com.autoarchery.app.ui.model.AthleteChoiceUi
import com.autoarchery.app.ui.model.CalibrationState
import com.autoarchery.app.ui.model.EndSummaryUi
import com.autoarchery.app.ui.model.LiveSessionUiState
import com.autoarchery.app.ui.model.ReviewFilter
import com.autoarchery.app.ui.model.SelectedShotUi
import com.autoarchery.app.ui.model.SessionSetupUi
import com.autoarchery.app.ui.model.ShotAdjustmentUi
import com.autoarchery.app.ui.model.ShotMarkerUi
import com.autoarchery.app.ui.model.ShotRowUi
import com.autoarchery.app.ui.model.ShotStatus
import com.autoarchery.app.vision.DetectedShotResult
import com.autoarchery.app.vision.ResolvedCameraProfile
import com.autoarchery.app.vision.TargetCalibrationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class LiveSessionViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val appContainer = (application as AutoArcheryApplication).appContainer
    private val athleteRepository = appContainer.athleteRepository
    private val preferenceRepository = appContainer.preferenceRepository
    private val sessionRepository = appContainer.sessionRepository
    private val speechCoordinator = appContainer.speechCoordinator

    private val _uiState = MutableStateFlow(defaultState())
    val uiState: StateFlow<LiveSessionUiState> = _uiState.asStateFlow()

    private var requestNumber = 0
    private var boundRouteSessionId: String = ACTIVE_SESSION_ROUTE
    private var isCameraReady: Boolean = false
    private var isRecordingDetection: Boolean = false
    private var resolvedCameraProfile: ResolvedCameraProfile? = null

    private fun launchAction(action: suspend () -> Unit) {
        viewModelScope.launch {
            try { action() }
            catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (failure: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, isPaused = true,
                    errorMessage = getApplication<Application>().getString(R.string.detection_record_failed))
            }
        }
    }

    fun bindSession(sessionId: String) {
        if (boundRouteSessionId == sessionId && (_uiState.value.sessionId != null || _uiState.value.isSessionSetupVisible)) {
            return
        }
        boundRouteSessionId = sessionId
        disarmRecognition(
            nextCalibrationState = if (isCameraReady) CalibrationState.NeedsCalibration else CalibrationState.NotReady,
            clearCalibrationLabel = true,
        )
        refresh()
    }

    fun selectShot(shotId: String) {
        _uiState.value = _uiState.value.copy(selectedShotId = shotId).recalculate()
    }

    fun openAdjustSheet() {
        val selectedShot = _uiState.value.selectedShot ?: return
        _uiState.value = _uiState.value.copy(
            isAdjustSheetVisible = true,
            adjustmentDraft = selectedShot.toAdjustmentDraft(),
        ).recalculate()
    }

    fun closeAdjustSheet() {
        _uiState.value = _uiState.value.copy(
            isAdjustSheetVisible = false,
            adjustmentDraft = null,
        ).recalculate()
    }

    fun saveAdjustments() {
        val adjustmentDraft = _uiState.value.adjustmentDraft ?: return
        val state = _uiState.value
        val sessionId = state.sessionId ?: return
        val endId = state.endId ?: return
        if (!adjustmentDraft.isDirty) return
        launchAction {
            if (adjustmentDraft.id.startsWith("draft-")) {
                if (sessionRepository.recordDetectedShot(sessionId, adjustmentDraft.xNormalized,
                    adjustmentDraft.yNormalized, 0f, endId, adjustmentDraft.id.removePrefix("draft-"), true) == null) {
                    _uiState.value = _uiState.value.copy(errorMessage = getApplication<Application>().getString(R.string.detection_record_failed))
                    return@launchAction
                }
            } else sessionRepository.applyShotCorrection(
                shotId = adjustmentDraft.id,
                correctedXMm = adjustmentDraft.xMm,
                correctedYMm = adjustmentDraft.yMm,
            )
            _uiState.value = _uiState.value.copy(
                isAdjustSheetVisible = false,
                adjustmentDraft = null,
            )
            refresh(preselectedShotId = adjustmentDraft.id.removePrefix("draft-"))
        }
    }

    fun updateAdjustmentPosition(xNormalized: Float, yNormalized: Float) {
        val adjustmentDraft = _uiState.value.adjustmentDraft ?: return
        val correctedXMm = sessionRepository.normalizedToMm(xNormalized.coerceIn(-1f, 1f), _uiState.value.targetFaceCode)
        val correctedYMm = sessionRepository.normalizedToMm(yNormalized.coerceIn(-1f, 1f), _uiState.value.targetFaceCode)
        val correction = sessionRepository.calculateShotCorrection(
            xMm = correctedXMm,
            yMm = correctedYMm,
            targetFaceCode = _uiState.value.targetFaceCode,
            arrowDiameterMm = _uiState.value.arrowDiameterMm,
        )
        _uiState.value = _uiState.value.copy(
            adjustmentDraft = adjustmentDraft.copy(
                xNormalized = sessionRepository.mmToNormalized(correctedXMm, _uiState.value.targetFaceCode),
                yNormalized = sessionRepository.mmToNormalized(correctedYMm, _uiState.value.targetFaceCode),
                xMm = correctedXMm,
                yMm = correctedYMm,
                previewScoreValue = correction.scoreValue,
                previewScoreLabel = scoreLabel(correction.scoreValue, correction.isX),
                previewClockLabel = getApplication<Application>().getString(R.string.clock_direction, clockHour(correctedXMm, correctedYMm, _uiState.value.targetFaceCode)),
                isDirty = true,
            ),
        ).recalculate()
    }

    fun confirmSelectedShot() {
        val selectedShotId = _uiState.value.selectedShotId ?: return
        launchAction {
            sessionRepository.updateShotStatus(selectedShotId, status = "CONFIRMED")
            refresh(preselectedShotId = selectedShotId)
        }
    }

    fun replaySelectedShot() {
        val selectedShot = _uiState.value.selectedShot ?: return
        launchAction {
            speakShot(
                scoreValue = selectedShot.scoreValue,
                isX = selectedShot.isX,
                clockHour = clockHour(selectedShot.xMm, selectedShot.yMm, _uiState.value.targetFaceCode),
            )
        }
    }

    fun onCameraReadyChanged(isReady: Boolean) {
        val readinessChanged = isCameraReady != isReady
        isCameraReady = isReady
        val nextState = when {
            !isReady -> CalibrationState.NotReady
            readinessChanged -> CalibrationState.NeedsCalibration
            _uiState.value.calibrationState == CalibrationState.Calibrated -> CalibrationState.Calibrated
            else -> CalibrationState.NeedsCalibration
        }
        _uiState.value = _uiState.value.copy(
            calibrationState = nextState,
            calibrationLabel = calibrationLabel(nextState, null),
            isRecognitionArmed = false,
            recognitionLabel = recognitionLabel(
                isCameraReady = isReady,
                isArmed = false,
                calibrationState = nextState,
            ),
            analysisResetToken = if (readinessChanged) _uiState.value.analysisResetToken + 1 else _uiState.value.analysisResetToken,
        )
    }

    fun onCameraProfileResolved(profile: ResolvedCameraProfile) {
        resolvedCameraProfile = profile
        val currentState = _uiState.value
        val nextZoomRatio = if (currentState.zoomLabel == getApplication<Application>().getString(R.string.camera_not_ready)) {
            profile.zoomRatio
        } else {
            currentState.zoomRatio.coerceAtLeast(profile.zoomRatio)
        }
        _uiState.value = currentState.copy(
            zoomRatio = nextZoomRatio,
            zoomLabel = formatZoomLabel(profile, nextZoomRatio),
        )
        val sessionId = _uiState.value.sessionId ?: return
        launchAction {
            sessionRepository.updateCameraProfile(
                sessionId = sessionId,
                cameraMode = profile.cameraMode,
                cameraLensId = profile.cameraLensId,
            )
        }
    }

    fun onCalibrationDetected(result: TargetCalibrationResult) {
        val sessionId = _uiState.value.sessionId ?: return
        _uiState.value = _uiState.value.copy(
            calibrationState = CalibrationState.Calibrated,
            calibrationLabel = calibrationLabel(CalibrationState.Calibrated, result.confidence),
            recognitionLabel = recognitionLabel(
                isCameraReady = isCameraReady,
                isArmed = _uiState.value.isRecognitionArmed,
                calibrationState = CalibrationState.Calibrated,
            ),
        )
        launchAction {
            sessionRepository.updateCalibration(
                sessionId = sessionId,
                calibration = SessionCalibrationInput(
                    centerXPx = result.centerXPx,
                    centerYPx = result.centerYPx,
                    radiusXPx = result.radiusXPx,
                    radiusYPx = result.radiusYPx,
                    rotationDeg = result.rotationDeg,
                    confidence = result.confidence,
                ),
            )
        }
    }

    fun onShotDetected(result: DetectedShotResult) {
        val source = _uiState.value
        launchAction {
            val sessionId = _uiState.value.sessionId
            if (source.endId == null || source.endId != _uiState.value.endId || source.blockInput || sessionId == null || sessionId != result.sourceSessionId || !result.isCurrent() ||
                _uiState.value.blockInput || !_uiState.value.isRecognitionArmed || isRecordingDetection) {
                result.acknowledge(false)
                return@launchAction
            }
            isRecordingDetection = true
            var committed = false
            try {
                val recorded = sessionRepository.recordDetectedShot(sessionId, result.xNormalized, result.yNormalized, result.confidence, source.endId, result.eventId)
                if (recorded != null) {
                    committed = true
                    refresh(preselectedShotId = recorded.shotId)
                    val pref = preferenceRepository.getPreference()
                    speechCoordinator.speak(getApplication<Application>().getString(R.string.provisional, recorded.scoreValue),
                        if (pref.ttsFollowDisplayLanguage) pref.displayLanguage else DEFAULT_TTS_LANGUAGE)
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
            } finally {
                result.acknowledge(committed)
                isRecordingDetection = false
                if (!committed && _uiState.value.sessionId == sessionId) {
                    _uiState.value = _uiState.value.copy(isPaused = true,
                        errorMessage = getApplication<Application>().getString(R.string.detection_record_failed))
                }
            }
        }
    }

    fun togglePaused() {
        val state = _uiState.value
        _uiState.value = state.copy(isPaused = !state.isPaused, errorMessage = null)
    }

    fun increaseDigitalZoom() {
        if (!isCameraReady || _uiState.value.sessionId == null) return
        val nextZoomRatio = (_uiState.value.zoomRatio + DIGITAL_ZOOM_STEP).coerceAtMost(MAX_REQUESTED_ZOOM_RATIO)
        val nextCalibrationState = CalibrationState.NeedsCalibration
        _uiState.value = _uiState.value.copy(
            zoomRatio = nextZoomRatio,
            zoomLabel = formatZoomLabel(resolvedCameraProfile, nextZoomRatio),
            calibrationState = nextCalibrationState,
            calibrationLabel = calibrationLabel(nextCalibrationState, null),
            isRecognitionArmed = false,
            recognitionLabel = recognitionLabel(
                isCameraReady = isCameraReady,
                isArmed = false,
                calibrationState = nextCalibrationState,
            ),
            analysisResetToken = _uiState.value.analysisResetToken + 1,
        )
    }

    fun decreaseDigitalZoom() {
        if (!isCameraReady || _uiState.value.sessionId == null) return
        val minimumZoomRatio = resolvedCameraProfile?.zoomRatio ?: 1f
        val nextZoomRatio = (_uiState.value.zoomRatio - DIGITAL_ZOOM_STEP).coerceAtLeast(minimumZoomRatio)
        if (abs(nextZoomRatio - _uiState.value.zoomRatio) < 0.01f) return
        val nextCalibrationState = CalibrationState.NeedsCalibration
        _uiState.value = _uiState.value.copy(
            zoomRatio = nextZoomRatio,
            zoomLabel = formatZoomLabel(resolvedCameraProfile, nextZoomRatio),
            calibrationState = nextCalibrationState,
            calibrationLabel = calibrationLabel(nextCalibrationState, null),
            isRecognitionArmed = false,
            recognitionLabel = recognitionLabel(
                isCameraReady = isCameraReady,
                isArmed = false,
                calibrationState = nextCalibrationState,
            ),
            analysisResetToken = _uiState.value.analysisResetToken + 1,
        )
    }

    fun onZoomRatioApplied(appliedZoomRatio: Float) {
        val currentState = _uiState.value
        if (abs(currentState.zoomRatio - appliedZoomRatio) < 0.01f) {
            val formattedLabel = formatZoomLabel(resolvedCameraProfile, appliedZoomRatio)
            if (currentState.zoomLabel == formattedLabel) return
            _uiState.value = currentState.copy(zoomLabel = formattedLabel)
            return
        }
        _uiState.value = currentState.copy(
            zoomRatio = appliedZoomRatio,
            zoomLabel = formatZoomLabel(resolvedCameraProfile, appliedZoomRatio),
        )
    }

    fun setReviewFilter(filter: ReviewFilter) {
        _uiState.value = _uiState.value.copy(reviewFilter = filter).recalculate()
    }

    fun manualAddShot() {
        val state = _uiState.value
        if (state.sessionId == null || state.finished || state.shots.size >= state.arrowsPerEnd) return
        val id = "draft-" + java.util.UUID.randomUUID()
        val draft = ShotAdjustmentUi(id, getApplication<Application>().getString(R.string.manual_add),
            0f,0f,0f,0f,0,"—","—",ShotStatus.Pending,false)
        _uiState.value = state.copy(isAdjustSheetVisible = true, adjustmentDraft = draft).recalculate()
    }

    fun rejectSelected() {
        val state = _uiState.value
        val id = state.selectedShotId ?: return
        val session = state.sessionId ?: return
        launchAction {
            deletedShot.value = sessionRepository.deleteLastShot(session, id)
            refresh()
        }
    }

    val deletedShot = MutableStateFlow<String?>(null)

    fun undoDelete(shotId: String) {
        val sessionId = _uiState.value.sessionId ?: return
        launchAction {
            val restored = sessionRepository.restoreDeletedShot(sessionId, shotId)
            deletedShot.value = null
            refresh()
            if (!restored) _uiState.value = _uiState.value.copy(errorMessage = getApplication<Application>().getString(R.string.undo_unavailable))
        }
    }

    fun deleteLastShot() {
        val sessionId = _uiState.value.sessionId ?: return
        launchAction {
            deletedShot.value = sessionRepository.deleteLastShot(sessionId)
            refresh()
        }
    }

    fun clearCurrentEndShots() {
        val sessionId = _uiState.value.sessionId ?: return
        launchAction {
            sessionRepository.clearCurrentEndShots(sessionId)
            refresh()
        }
    }

    fun reanalyzeSelectedShot() {
        val selectedShotId = _uiState.value.selectedShotId ?: return
        launchAction {
            sessionRepository.updateShotStatus(selectedShotId, status = "REVIEW_REQUIRED")
            refresh(preselectedShotId = selectedShotId)
        }
    }

    fun confirmCurrentEnd() {
        val state = _uiState.value
        val sessionId = state.sessionId ?: return
        val end = state.endId ?: return
        launchAction {
            if (!sessionRepository.confirmCurrentEnd(sessionId, end, early = state.shots.size < state.arrowsPerEnd)) {
                _uiState.value = _uiState.value.copy(errorMessage = getApplication<Application>().getString(R.string.round_blocked))
                return@launchAction
            }
            _uiState.value = _uiState.value.copy(isPaused = false)
            val nextState = if (isCameraReady) CalibrationState.NeedsCalibration else CalibrationState.NotReady
            _uiState.value = _uiState.value.copy(
                calibrationState = nextState,
                calibrationLabel = calibrationLabel(nextState, null),
                isRecognitionArmed = false,
                recognitionLabel = recognitionLabel(
                    isCameraReady = isCameraReady,
                    isArmed = false,
                    calibrationState = nextState,
                ),
                analysisResetToken = _uiState.value.analysisResetToken + 1,
            )
            refresh()
        }
    }

    fun armRecognition() {
        if (!isCameraReady || _uiState.value.sessionId == null || _uiState.value.calibrationState != CalibrationState.Calibrated) return
        _uiState.value = _uiState.value.copy(
            isRecognitionArmed = true,
            isPaused = false,
            errorMessage = null,
            recognitionLabel = recognitionLabel(true, true, CalibrationState.Calibrated),
        )
    }

    fun resetCalibration() {
        val nextState = if (isCameraReady) CalibrationState.NeedsCalibration else CalibrationState.NotReady
        disarmRecognition(nextCalibrationState = nextState, clearCalibrationLabel = true)
    }

    fun openSessionSetup() {
        _uiState.value = _uiState.value.copy(isSessionSetupVisible = true)
        refresh()
    }

    fun closeSessionSetup() {
        _uiState.value = _uiState.value.copy(isSessionSetupVisible = false)
    }

    fun updateSetupAthlete(athleteId: String) {
        _uiState.value = _uiState.value.copy(
            sessionSetup = _uiState.value.sessionSetup.copy(
                selectedAthleteId = athleteId,
                canCreate = true,
            ),
        )
    }

    fun updateSetupDistance(distanceM: Int) {
        _uiState.value = _uiState.value.copy(
            sessionSetup = _uiState.value.sessionSetup.copy(selectedDistanceM = distanceM),
        )
    }

    fun updateSetupArrowsPerEnd(arrowsPerEnd: Int) {
        _uiState.value = _uiState.value.copy(
            sessionSetup = _uiState.value.sessionSetup.copy(selectedArrowsPerEnd = arrowsPerEnd),
        )
    }

    fun updateSetupTargetFace(targetFace: String) {
        _uiState.value = _uiState.value.copy(
            sessionSetup = _uiState.value.sessionSetup.copy(selectedTargetFace = targetFace),
        )
    }

    fun updateTrainingGoal(trainingGoal: String) {
        _uiState.value = _uiState.value.copy(
            sessionSetup = _uiState.value.sessionSetup.copy(trainingGoal = trainingGoal),
        )
    }

    fun updateMetadata(setup: SessionSetupUi) {
        _uiState.value = _uiState.value.copy(sessionSetup = setup)
    }

    fun finish(onFinished: (String) -> Unit) {
        val state = _uiState.value
        val id = state.sessionId ?: return
        val endId = state.endId ?: return
        if (state.isLoading || state.finished) return
        _uiState.value = state.copy(isPaused = true, isLoading = true)
        launchAction {
            if (sessionRepository.finish(id, endId)) {
                _uiState.value = _uiState.value.copy(finished = true, isLoading = false, isRecognitionArmed = false)
                onFinished(id)
            } else {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = getApplication<Application>().getString(R.string.round_blocked))
            }
        }
    }

    fun createSession() {
        if (_uiState.value.isLoading) return
        val setup = _uiState.value.sessionSetup
        val athleteId = setup.selectedAthleteId ?: return
        _uiState.value = _uiState.value.copy(isLoading = true)
        launchAction {
            val athlete = requireNotNull(athleteRepository.getById(athleteId))
            val sessionId = sessionRepository.createSession(
                SessionSetupInput(
                    athleteId = athlete.id,
                    athleteName = athlete.displayName,
                    distanceM = setup.selectedDistanceM,
                    arrowsPerEnd = setup.selectedArrowsPerEnd,
                    targetFaceCode = setup.selectedTargetFace,
                    trainingGoal = setup.trainingGoal,
                    location = setup.location, tags = setup.tags, conditions = setup.conditions,
                ),
            )
            boundRouteSessionId = sessionId
            val calibrationState = if (isCameraReady) CalibrationState.NeedsCalibration else CalibrationState.NotReady
            _uiState.value = _uiState.value.copy(
                isSessionSetupVisible = false,
                isPaused = false,
                reviewFilter = ReviewFilter.All,
                isRecognitionArmed = false,
                recognitionLabel = recognitionLabel(
                    isCameraReady = isCameraReady,
                    isArmed = false,
                    calibrationState = calibrationState,
                ),
                analysisResetToken = _uiState.value.analysisResetToken + 1,
                calibrationState = calibrationState,
                calibrationLabel = calibrationLabel(calibrationState, null),
            )
            refresh()
        }
    }

    fun refreshLanguage() { if (_uiState.value.sessionId != null || _uiState.value.isSessionSetupVisible) refresh() }

    private fun refresh(preselectedShotId: String? = _uiState.value.selectedShotId) {
        val ticket = ++requestNumber
        launchAction {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching {
                ensureSeedData()

                val preference = preferenceRepository.getPreference()
                val athletes = athleteRepository.getAll().filter { it.status == "ACTIVE" }
                val selectedAthleteId = _uiState.value.sessionSetup.selectedAthleteId?.takeIf { choice ->
                    _uiState.value.isSessionSetupVisible && athletes.any { it.id == choice }
                } ?: preference.defaultAthleteId?.takeIf { choice -> athletes.any { it.id == choice } } ?: athletes.firstOrNull()?.id
                val session = if (boundRouteSessionId == ACTIVE_SESSION_ROUTE) {
                    sessionRepository.getLatestSession()
                } else {
                    sessionRepository.getSession(boundRouteSessionId)
                }

                if (ticket != requestNumber) return@launchAction
                if (session == null) {
                    val calibrationState = if (isCameraReady) CalibrationState.NeedsCalibration else CalibrationState.NotReady
                    val currentState = _uiState.value
                    _uiState.value = defaultState().copy(
                        isLoading = false,
                        isSessionSetupVisible = true,
                        zoomRatio = currentState.zoomRatio,
                        zoomLabel = currentState.zoomLabel,
                        isRecognitionArmed = false,
                        recognitionLabel = recognitionLabel(
                            isCameraReady = isCameraReady,
                            isArmed = false,
                            calibrationState = calibrationState,
                        ),
                        analysisResetToken = currentState.analysisResetToken,
                        calibrationState = calibrationState,
                        calibrationLabel = calibrationLabel(calibrationState, null),
                        sessionSetup = _uiState.value.sessionSetup.copy(
                            athleteOptions = athletes.map { athlete ->
                                AthleteChoiceUi(
                                    id = athlete.id,
                                    name = athlete.displayName,
                                    isDefault = athlete.id == preference.defaultAthleteId,
                                )
                            },
                            selectedAthleteId = selectedAthleteId,
                            canCreate = selectedAthleteId != null,
                        ),
                    )
                    return@launchAction
                }

                val bundle = sessionRepository.getBundle(session.id) ?: error("Missing round")
                if (ticket != requestNumber) return@launchAction
                val mappedShots = bundle.arrows.map { shot ->
                    val status = mapShotStatus(shot.resultStatus, shot.confidence, shot.isManuallyCorrected)
                    val effectiveXMm = shot.effectiveXMm
                    val effectiveYMm = shot.effectiveYMm
                    val effectiveScoreValue = shot.effectiveScoreValue
                    val effectiveIsX = shot.effectiveIsX
                    ShotRowUi(
                        id = shot.id,
                        label = getApplication<Application>().getString(R.string.arrow_number, shot.arrowIndex),
                        scoreValue = effectiveScoreValue,
                        isX = effectiveIsX,
                        scoreLabel = scoreLabel(effectiveScoreValue, effectiveIsX),
                        clockHour = clockHour(effectiveXMm, effectiveYMm, session.targetFaceCode),
                        clockLabel = getApplication<Application>().getString(R.string.clock_direction, clockHour(effectiveXMm, effectiveYMm, session.targetFaceCode)),
                        xMm = effectiveXMm,
                        yMm = effectiveYMm,
                        xNormalized = mmToNormalized(effectiveXMm, session.targetFaceCode),
                        yNormalized = mmToNormalized(effectiveYMm, session.targetFaceCode),
                        status = status,
                        isEdited = shot.isManuallyCorrected,
                        isManual = shot.inputMethod == "MANUAL_ADD",
                    )
                }
                val mappedMarkers = bundle.arrows.map { shot ->
                    val status = mapShotStatus(shot.resultStatus, shot.confidence, shot.isManuallyCorrected)
                    ShotMarkerUi(
                        id = shot.id,
                        xNormalized = mmToNormalized(shot.effectiveXMm, session.targetFaceCode),
                        yNormalized = mmToNormalized(shot.effectiveYMm, session.targetFaceCode),
                        status = status,
                    )
                }

                val activeAthlete = athletes.firstOrNull { it.id == session.athleteId }
                val endsCount = max(bundle.ends.size, 1)
                val calibrationState = when {
                    !isCameraReady -> CalibrationState.NotReady
                    _uiState.value.calibrationState == CalibrationState.NeedsCalibration && _uiState.value.sessionId == session.id -> CalibrationState.NeedsCalibration
                    session.calibrationUpdatedAt != null -> CalibrationState.Calibrated
                    else -> CalibrationState.NeedsCalibration
                }
                val selectedShotId = preselectedShotId?.takeIf { selectedId -> mappedShots.any { it.id == selectedId } }
                    ?: mappedShots.lastOrNull()?.id

                val currentState = _uiState.value
                _uiState.value = currentState.copy(
                    sessionId = session.id,
                    athleteId = session.athleteId,
                    sessionTitle = session.title,
                    athleteName = activeAthlete?.displayName ?: session.athleteName.orEmpty(),
                    targetFaceCode = session.targetFaceCode,
                    arrowDiameterMm = session.arrowDiameterMm,
                    currentEndIndex = bundle.currentEnd.endIndex,
                    endId = bundle.currentEnd.id,
                    finished = session.endedAt != null,
                    confirmedTotal = bundle.session.totalArrows,
                    totalEnds = endsCount,
                    currentArrowIndex = bundle.arrows.size + 1,
                    arrowsPerEnd = bundle.currentEnd.expectedArrowCount,
                    zoomLabel = if (resolvedCameraProfile == null) {
                        currentState.zoomLabel
                    } else {
                        formatZoomLabel(resolvedCameraProfile, currentState.zoomRatio)
                    },
                    shots = mappedShots,
                    markers = mappedMarkers,
                    selectedShotId = selectedShotId,
                    endSummary = EndSummaryUi(
                        summaryLine = getApplication<Application>().getString(R.string.score_summary, bundle.currentEnd.subtotalScore, bundle.currentEnd.xCount, bundle.currentEnd.tenCount),
                        detailLine = getApplication<Application>().getString(R.string.group_summary, bundle.currentEnd.groupCtcMm?.toString() ?: "—", bundle.currentEnd.accuracyOffsetMm?.toString() ?: "—"),
                    ),
                    calibrationState = calibrationState,
                    calibrationLabel = calibrationLabel(calibrationState, session.calibrationConfidence),
                    recognitionLabel = recognitionLabel(
                        isCameraReady = isCameraReady,
                        isArmed = currentState.isRecognitionArmed,
                        calibrationState = calibrationState,
                    ),
                    isLoading = false,
                    isSessionSetupVisible = currentState.isSessionSetupVisible,
                    sessionSetup = currentState.sessionSetup.copy(
                        athleteOptions = athletes.map { athlete ->
                            AthleteChoiceUi(
                                id = athlete.id,
                                name = athlete.displayName,
                                isDefault = athlete.id == preference.defaultAthleteId,
                            )
                        },
                        selectedAthleteId = selectedAthleteId,
                        canCreate = selectedAthleteId != null,
                    ),
                ).recalculate()
            }.onFailure { throwable ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = throwable.message ?: "Unknown error",
                )
            }
        }
    }

    private suspend fun speakShot(
        scoreValue: Int,
        isX: Boolean,
        clockHour: Int,
    ) {
        val preference = preferenceRepository.getPreference()
        val languageCode = if (preference.ttsFollowDisplayLanguage) preference.displayLanguage else DEFAULT_TTS_LANGUAGE
        val announcement = when {
            languageCode.startsWith("zh", ignoreCase = true) && isX -> "${clockHour} 點鐘方向，X，10 分"
            languageCode.startsWith("zh", ignoreCase = true) -> "${clockHour} 點鐘方向，${scoreValue} 分"
            isX -> "$clockHour o'clock, X, 10 points"
            else -> "$clockHour o'clock, $scoreValue points"
        }
        speechCoordinator.speak(announcement, languageCode)
    }

    private suspend fun ensureSeedData() {
        val preference = preferenceRepository.getPreference()
        val seedAthlete = athleteRepository.ensureSeedAthlete()
        if (preference.defaultAthleteId == null) {
            preferenceRepository.setDefaultAthlete(seedAthlete.id)
        }
    }

    private fun mapShotStatus(resultStatus: String, confidence: Float, isEdited: Boolean): ShotStatus =
        when {
            resultStatus == "CORRECTED" || (isEdited && resultStatus == "CONFIRMED") -> ShotStatus.Edited
            resultStatus == "CONFIRMED" -> ShotStatus.Confirmed
            confidence < 0.7f -> ShotStatus.LowConfidence
            else -> ShotStatus.Pending
        }

    private fun LiveSessionUiState.recalculate(): LiveSessionUiState {
        val pending = shots.count { it.status == ShotStatus.Pending || it.status == ShotStatus.LowConfidence }
        val lowConfidence = shots.count { it.status == ShotStatus.LowConfidence }
        val filteredShots = shots.filterBy(reviewFilter)
        val filteredMarkers = markers
            .filterMarkers(reviewFilter)
            .withDraftPreview(adjustmentDraft)
        val selectedShot = filteredShots.firstOrNull { it.id == selectedShotId } ?: filteredShots.lastOrNull()
        val previewDraft = adjustmentDraft?.takeIf { it.id == selectedShotId }

        return copy(
            selectedShotId = selectedShot?.id,
            pendingCount = pending,
            lowConfidenceCount = lowConfidence,
            filteredShots = filteredShots,
            filteredMarkers = filteredMarkers,
            selectedShot = if (adjustmentDraft != null && adjustmentDraft.id.startsWith("draft-")) {
                val d = adjustmentDraft
                SelectedShotUi(d.id,d.label,d.previewScoreValue,d.previewScoreLabel.contains("X"),
                    d.previewScoreLabel,d.previewClockLabel,d.previewClockLabel,d.xMm,d.yMm,d.xNormalized,d.yNormalized)
            } else selectedShot?.let { shot ->
                if (previewDraft != null) {
                    SelectedShotUi(
                        id = shot.id,
                        label = shot.label,
                        scoreValue = previewDraft.previewScoreValue,
                        isX = previewDraft.previewScoreLabel.contains("X"),
                        scoreLabel = previewDraft.previewScoreLabel,
                        clockLabel = previewDraft.previewClockLabel,
                        detailLabel = "${previewDraft.previewClockLabel} • ${localizedStatus(shot.status)}",
                        xMm = previewDraft.xMm,
                        yMm = previewDraft.yMm,
                        xNormalized = previewDraft.xNormalized,
                        yNormalized = previewDraft.yNormalized,
                    )
                } else {
                    SelectedShotUi(
                        id = shot.id,
                        label = shot.label,
                        scoreValue = shot.scoreValue,
                        isX = shot.isX,
                        scoreLabel = shot.scoreLabel,
                        clockLabel = shot.clockLabel,
                        detailLabel = "${shot.clockLabel} • ${localizedStatus(shot.status)}",
                        xMm = shot.xMm,
                        yMm = shot.yMm,
                        xNormalized = shot.xNormalized,
                        yNormalized = shot.yNormalized,
                    )
                }
            },
            currentArrowIndex = max(1, shots.size + 1),
        )
    }

    private fun List<ShotRowUi>.filterBy(filter: ReviewFilter): List<ShotRowUi> =
        when (filter) {
            ReviewFilter.All -> this
            ReviewFilter.PendingOnly -> filter { it.status == ShotStatus.Pending || it.status == ShotStatus.LowConfidence }
            ReviewFilter.LowConfidenceOnly -> filter { it.status == ShotStatus.LowConfidence }
        }

    private fun List<ShotMarkerUi>.filterMarkers(filter: ReviewFilter): List<ShotMarkerUi> =
        when (filter) {
            ReviewFilter.All -> this
            ReviewFilter.PendingOnly -> filter { it.status == ShotStatus.Pending || it.status == ShotStatus.LowConfidence }
            ReviewFilter.LowConfidenceOnly -> filter { it.status == ShotStatus.LowConfidence }
        }

    private fun List<ShotMarkerUi>.withDraftPreview(draft: ShotAdjustmentUi?): List<ShotMarkerUi> {
        if (draft == null) return this
        return map { marker ->
            if (marker.id == draft.id) {
                marker.copy(
                    xNormalized = draft.xNormalized,
                    yNormalized = draft.yNormalized,
                )
            } else {
                marker
            }
        }
    }

    private fun defaultState(): LiveSessionUiState =
        LiveSessionUiState(
            sessionId = null,
            sessionTitle = getApplication<Application>().getString(R.string.new_session),
            athleteName = "",
            targetFaceCode = "FACE_122CM",
            arrowDiameterMm = 5.5f,
            currentEndIndex = 1,
            totalEnds = 1,
            currentArrowIndex = 1,
            arrowsPerEnd = 6,
            isPaused = false,
            zoomRatio = 1f,
            zoomLabel = getApplication<Application>().getString(R.string.camera_not_ready),
            isRecognitionArmed = false,
            recognitionLabel = recognitionLabel(
                isCameraReady = false,
                isArmed = false,
                calibrationState = CalibrationState.NotReady,
            ),
            analysisResetToken = 0,
            reviewFilter = ReviewFilter.All,
            pendingCount = 0,
            lowConfidenceCount = 0,
            selectedShotId = null,
            selectedShot = null,
            shots = emptyList(),
            filteredShots = emptyList(),
            markers = emptyList(),
            filteredMarkers = emptyList(),
            endSummary = null,
            isAdjustSheetVisible = false,
            adjustmentDraft = null,
            calibrationState = CalibrationState.NotReady,
            calibrationLabel = calibrationLabel(CalibrationState.NotReady, null),
            isLoading = false,
            isSessionSetupVisible = false,
            sessionSetup = SessionSetupUi(
                athleteOptions = emptyList(),
                selectedAthleteId = null,
                selectedDistanceM = 70,
                selectedArrowsPerEnd = 6,
                selectedTargetFace = "FACE_122CM",
                trainingGoal = "",
                canCreate = false,
            ),
            errorMessage = null,
        )

    companion object {
        private const val ACTIVE_SESSION_ROUTE = "active"
        private const val DEFAULT_TTS_LANGUAGE = "zh-TW"
        private const val DIGITAL_ZOOM_STEP = 0.25f
        private const val MAX_REQUESTED_ZOOM_RATIO = 8f

    }

    private fun localizedStatus(status: ShotStatus): String = getApplication<Application>().getString(when (status) {
        ShotStatus.Pending -> R.string.status_pending
        ShotStatus.Confirmed -> R.string.status_confirmed
        ShotStatus.Edited -> R.string.shot_edited
        ShotStatus.LowConfidence -> R.string.status_low
    })

    private fun calibrationLabel(state: CalibrationState, confidence: Float?): String =
        when (state) {
            CalibrationState.NotReady -> getApplication<Application>().getString(com.autoarchery.app.R.string.camera_not_ready)
            CalibrationState.NeedsCalibration -> getApplication<Application>().getString(com.autoarchery.app.R.string.needs_calibration)
            CalibrationState.Calibrated -> {
                if (confidence != null) {
                    getApplication<Application>().getString(R.string.calibrated) + " ${(confidence * 100f).roundToInt()}%"
                } else {
                    getApplication<Application>().getString(com.autoarchery.app.R.string.calibrated)
                }
            }
        }

    private fun recognitionLabel(
        isCameraReady: Boolean,
        isArmed: Boolean,
        calibrationState: CalibrationState,
    ): String =
        when {
            !isCameraReady -> getApplication<Application>().getString(R.string.recognition_camera_not_ready)
            isArmed -> getApplication<Application>().getString(R.string.recognition_active)
            calibrationState != CalibrationState.Calibrated -> getApplication<Application>().getString(R.string.recognition_waiting_calibration)
            else -> getApplication<Application>().getString(R.string.recognition_waiting_set)
        }

    private fun disarmRecognition(
        nextCalibrationState: CalibrationState,
        clearCalibrationLabel: Boolean,
    ) {
        _uiState.value = _uiState.value.copy(
            calibrationState = nextCalibrationState,
            calibrationLabel = if (clearCalibrationLabel) calibrationLabel(nextCalibrationState, null) else _uiState.value.calibrationLabel,
            isRecognitionArmed = false,
            recognitionLabel = recognitionLabel(
                isCameraReady = isCameraReady,
                isArmed = false,
                calibrationState = nextCalibrationState,
            ),
            analysisResetToken = _uiState.value.analysisResetToken + 1,
        )
    }

    private fun formatZoomLabel(
        profile: ResolvedCameraProfile?,
        zoomRatio: Float,
    ): String {
        val zoomText = zoomRatio.displayZoomRatio()
        return when (profile?.cameraMode) {
            "TELEPHOTO" -> getApplication<Application>().getString(R.string.zoom_telephoto, zoomText)
            "MAIN_ZOOM" -> getApplication<Application>().getString(R.string.zoom_main, zoomText)
            else -> getApplication<Application>().getString(R.string.zoom_generic, zoomText)
        }
    }

    private fun Float.displayZoomRatio(): String =
        buildString {
            append(roundToIntQuarter(this@displayZoomRatio))
            append('x')
        }

    private fun roundToIntQuarter(value: Float): String {
        val quarterSteps = (value * 4f).roundToInt()
        val wholePart = quarterSteps / 4
        val remainder = quarterSteps % 4
        return when (remainder) {
            0 -> wholePart.toString()
            1 -> "$wholePart.25"
            2 -> "$wholePart.5"
            3 -> "$wholePart.75"
            else -> value.toString()
        }
    }

    private fun SelectedShotUi.toAdjustmentDraft(): ShotAdjustmentUi =
        ShotAdjustmentUi(
            id = id,
            label = label,
            xNormalized = xNormalized,
            yNormalized = yNormalized,
            xMm = xMm,
            yMm = yMm,
            previewScoreValue = scoreValue,
            previewScoreLabel = scoreLabel,
            previewClockLabel = clockLabel,
            status = ShotStatus.Edited,
            isDirty = false,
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
