package com.autoarchery.app.ui.live

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import com.autoarchery.app.ui.*
import com.autoarchery.app.ui.model.ShotStatus
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autoarchery.app.R
import com.autoarchery.app.domain.TargetScoringBandId
import com.autoarchery.app.domain.normalizationHalfExtentMm
import com.autoarchery.app.domain.targetFaceSpec
import com.autoarchery.app.domain.targetSpotCenters
import com.autoarchery.app.domain.targetScoringBands
import com.autoarchery.app.domain.visibleSpotRadiusMm
import com.autoarchery.app.domain.targetFaceSpecs as supportedTargetFaceSpecs
import com.autoarchery.app.ui.model.CalibrationState
import com.autoarchery.app.ui.model.LiveSessionUiState
import com.autoarchery.app.ui.model.ReviewFilter
import com.autoarchery.app.ui.model.SessionSetupUi
import com.autoarchery.app.ui.model.ShotAdjustmentUi
import com.autoarchery.app.ui.model.ShotMarkerUi
import com.autoarchery.app.ui.model.ShotRowUi
import java.util.Locale

@Composable
fun LiveSessionRoute(
    sessionId: String,
    onOpenMetrics: (String) -> Unit,
    onOpenProfile: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LiveSessionViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val localeTag = androidx.compose.ui.platform.LocalConfiguration.current.locales.toLanguageTags()
    androidx.compose.runtime.LaunchedEffect(localeTag) { viewModel.refreshLanguage() }


    LaunchedEffect(sessionId) {
        viewModel.bindSession(sessionId)
    }

    val deletedShot by viewModel.deletedShot.collectAsStateWithLifecycle()
    val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    val deletedMessage = stringResource(R.string.arrow_deleted)
    val undoLabel = stringResource(R.string.undo_action)
    LaunchedEffect(deletedShot) {
        val id = deletedShot ?: return@LaunchedEffect
        if (snackbar.showSnackbar(deletedMessage, undoLabel, withDismissAction = true,
                duration = androidx.compose.material3.SnackbarDuration.Long) == androidx.compose.material3.SnackbarResult.ActionPerformed) {
            viewModel.undoDelete(id)
        }
        if (viewModel.deletedShot.value == id) viewModel.deletedShot.value = null
    }
    LiveSessionScreen(
        snackbar = snackbar,
        uiState = uiState,
        onOpenMetrics = onOpenMetrics,
        onOpenProfile = {
            onOpenProfile(if (uiState.isSessionSetupVisible) uiState.sessionSetup.selectedAthleteId else uiState.athleteId)
        },
        onOpenSettings = onOpenSettings,
        onSelectShot = viewModel::selectShot,
        onAdjustSelected = viewModel::openAdjustSheet,
        onDismissAdjustSheet = viewModel::closeAdjustSheet,
        onSaveAdjustments = viewModel::saveAdjustments,
        onUpdateAdjustmentPosition = viewModel::updateAdjustmentPosition,
        onConfirmSelected = viewModel::confirmSelectedShot,
        onReplaySelected = viewModel::replaySelectedShot,
        onTogglePaused = viewModel::togglePaused,
        onApplyFilter = viewModel::setReviewFilter,
        onManualAdd = viewModel::manualAddShot,
        onDeleteLast = viewModel::deleteLastShot,
        onReanalyze = viewModel::reanalyzeSelectedShot,
        onRejectSelected = viewModel::rejectSelected,
        onConfirmEnd = viewModel::confirmCurrentEnd,
        onArmRecognition = viewModel::armRecognition,
        onResetCalibration = viewModel::resetCalibration,
        onIncreaseDigitalZoom = viewModel::increaseDigitalZoom,
        onDecreaseDigitalZoom = viewModel::decreaseDigitalZoom,
        onClearCurrentEnd = viewModel::clearCurrentEndShots,
        onZoomRatioApplied = viewModel::onZoomRatioApplied,
        onCameraReadyChanged = viewModel::onCameraReadyChanged,
        onCameraProfileResolved = viewModel::onCameraProfileResolved,
        onCalibrationDetected = viewModel::onCalibrationDetected,
        onShotDetected = viewModel::onShotDetected,
        onOpenSessionSetup = viewModel::openSessionSetup,
        onDismissSessionSetup = viewModel::closeSessionSetup,
        onSetupAthleteChanged = viewModel::updateSetupAthlete,
        onSetupDistanceChanged = viewModel::updateSetupDistance,
        onSetupArrowsPerEndChanged = viewModel::updateSetupArrowsPerEnd,
        onSetupTargetFaceChanged = viewModel::updateSetupTargetFace,
        onTrainingGoalChanged = viewModel::updateTrainingGoal,
        onMetadata = viewModel::updateMetadata,
        onFinish = { viewModel.finish(onOpenMetrics) },
        onCreateSession = viewModel::createSession,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LiveSessionScreen(
    snackbar: androidx.compose.material3.SnackbarHostState,
    uiState: LiveSessionUiState,
    onOpenMetrics: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectShot: (String) -> Unit,
    onAdjustSelected: () -> Unit,
    onDismissAdjustSheet: () -> Unit,
    onSaveAdjustments: () -> Unit,
    onUpdateAdjustmentPosition: (Float, Float) -> Unit,
    onConfirmSelected: () -> Unit,
    onReplaySelected: () -> Unit,
    onTogglePaused: () -> Unit,
    onApplyFilter: (ReviewFilter) -> Unit,
    onManualAdd: () -> Unit,
    onDeleteLast: () -> Unit,
    onReanalyze: () -> Unit,
    onRejectSelected: () -> Unit,
    onConfirmEnd: () -> Unit,
    onArmRecognition: () -> Unit,
    onResetCalibration: () -> Unit,
    onIncreaseDigitalZoom: () -> Unit,
    onDecreaseDigitalZoom: () -> Unit,
    onClearCurrentEnd: () -> Unit,
    onZoomRatioApplied: (Float) -> Unit,
    onCameraReadyChanged: (Boolean) -> Unit,
    onCameraProfileResolved: (com.autoarchery.app.vision.ResolvedCameraProfile) -> Unit,
    onCalibrationDetected: (com.autoarchery.app.vision.TargetCalibrationResult) -> Unit,
    onShotDetected: (com.autoarchery.app.vision.DetectedShotResult) -> Unit,
    onFinish: () -> Unit,
    onOpenSessionSetup: () -> Unit,
    onDismissSessionSetup: () -> Unit,
    onSetupAthleteChanged: (String) -> Unit,
    onSetupDistanceChanged: (Int) -> Unit,
    onSetupArrowsPerEndChanged: (Int) -> Unit,
    onSetupTargetFaceChanged: (String) -> Unit,
    onTrainingGoalChanged: (String) -> Unit,
    onMetadata: (SessionSetupUi) -> Unit,
    onCreateSession: () -> Unit,
) {
    var discardAdjustment by rememberSaveable { mutableStateOf(false) }
    val dismissAdjustment: () -> Unit = {
        if (uiState.adjustmentDraft?.isDirty == true) discardAdjustment = true else onDismissAdjustSheet()
    }
    if (discardAdjustment) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { discardAdjustment = false },
            title = { Text(stringResource(R.string.discard_title)) },
            text = { Text(stringResource(R.string.discard_message)) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { discardAdjustment = false; onDismissAdjustSheet() }) { Text(stringResource(R.string.discard_action)) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { discardAdjustment = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    val configuration = LocalConfiguration.current
    val useDialogForSessionSetup = configuration.screenWidthDp > configuration.screenHeightDp

    var finish by rememberSaveable(uiState.sessionId) { mutableStateOf(false) }
    if (finish) androidx.compose.material3.AlertDialog(
        onDismissRequest = { finish = false },
        title = { Text(stringResource(R.string.end_session)) },
        text = { Text(stringResource(R.string.finish_message)) },
        confirmButton = { Button(onClick = { finish = false; onFinish() }) { Text(stringResource(R.string.end_session)) } },
        dismissButton = { OutlinedButton(onClick = {finish = false}) { Text(stringResource(R.string.cancel)) } },
    )
    var earlyClose by rememberSaveable(uiState.endId) { mutableStateOf(false) }
    val closeEnd: () -> Unit = {
        if (uiState.shots.size in (1 until uiState.arrowsPerEnd) && uiState.pendingCount == 0) earlyClose = true
        else onConfirmEnd()
    }
    if (earlyClose) androidx.compose.material3.AlertDialog(
        onDismissRequest = { earlyClose = false }, title = { Text(stringResource(R.string.early_close)) },
        confirmButton = { Button(onClick = { earlyClose = false; onConfirmEnd() }) { Text(stringResource(R.string.confirm_end)) } },
        dismissButton = { OutlinedButton(onClick = { earlyClose = false }) { Text(stringResource(R.string.cancel)) } },
    )
    var destructiveAction by rememberSaveable(uiState.sessionId) { mutableStateOf<String?>(null) }
    if (destructiveAction != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { destructiveAction = null },
            title = { Text(stringResource(if (destructiveAction == "clear") R.string.confirm_clear_title else R.string.confirm_delete_title)) },
            text = { Text(stringResource(R.string.confirm_delete_message)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val action = destructiveAction
                    destructiveAction = null
                    if (action == "clear") onClearCurrentEnd() else onDeleteLast()
                }) { Text(stringResource(R.string.confirm_remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { destructiveAction = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
        bottomBar = {
            if (uiState.sessionId != null && !uiState.finished) {
                LiveActions(uiState, onManualAdd, onConfirmSelected, closeEnd, onAdjustSelected) { id ->
                    onApplyFilter(ReviewFilter.All)
                    onSelectShot(id)
                }
            }
        },
        topBar = {
            Column {
            CompactSessionHeader(
                hasSession = uiState.sessionId != null,
                onOpenSessionSetup = onOpenSessionSetup,
                onOpenMetrics = { uiState.sessionId?.let(onOpenMetrics) },
                onOpenProfile = onOpenProfile,
                onOpenSettings = onOpenSettings,
            )
            uiState.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            val hint = when {
                uiState.finished -> R.string.complete_score
                uiState.isPaused -> R.string.step_paused
                uiState.pendingCount > 0 -> R.string.step_review
                uiState.shots.size >= uiState.arrowsPerEnd -> R.string.round_full
                uiState.sessionId == null -> R.string.step_create
                uiState.calibrationState == CalibrationState.NotReady -> R.string.step_camera
                uiState.targetFaceCode.endsWith("TRIPLE") -> R.string.manual_mode
                uiState.calibrationState == CalibrationState.NeedsCalibration -> R.string.step_calibrate
                !uiState.isRecognitionArmed -> R.string.step_arm
                else -> R.string.step_wait
            }
            if (hint != R.string.step_camera && !uiState.finished)
                Text(stringResource(hint), modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 16.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
            }

        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            val wideLayout = maxWidth >= 840.dp && configuration.fontScale <= 1.3f

            if (uiState.finished) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.review_finished),style=MaterialTheme.typography.titleLarge)
                    Button(onClick={uiState.sessionId?.let(onOpenMetrics)}) { Text(stringResource(R.string.open_metrics)) }
                    OutlinedButton(onClick=onOpenSessionSetup) { Text(stringResource(R.string.new_session)) }
                }
            } else if (wideLayout) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CameraPanel(
                        uiState = uiState,
                        onTogglePaused = onTogglePaused,
                        onArmRecognition = onArmRecognition,
                        onResetCalibration = onResetCalibration,
                        onIncreaseDigitalZoom = onIncreaseDigitalZoom,
                        onDecreaseDigitalZoom = onDecreaseDigitalZoom,
                        onZoomRatioApplied = onZoomRatioApplied,
                        onCameraReadyChanged = onCameraReadyChanged,
                        onCameraProfileResolved = onCameraProfileResolved,
                        onCalibrationDetected = onCalibrationDetected,
                        onShotDetected = onShotDetected,
                        isWideLayout = true,
                        modifier = Modifier.weight(2f).fillMaxHeight(),
                    )
                    TargetReviewPanel(
                        uiState = uiState,
                        onSelectShot = onSelectShot,
                        onAdjustSelected = onAdjustSelected,
                        onReplaySelected = onReplaySelected,
                        onApplyFilter = onApplyFilter,
                        onDeleteLast = { destructiveAction = "last" },
                        onClearCurrentEnd = { destructiveAction = "clear" },
                        onReanalyze = onReanalyze,
                        onFinish = { finish = true },
                        onRejectSelected = onRejectSelected,
                        isWideLayout = true,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CameraPanel(
                        uiState = uiState,
                        onTogglePaused = onTogglePaused,
                        onArmRecognition = onArmRecognition,
                        onResetCalibration = onResetCalibration,
                        onIncreaseDigitalZoom = onIncreaseDigitalZoom,
                        onDecreaseDigitalZoom = onDecreaseDigitalZoom,
                        onZoomRatioApplied = onZoomRatioApplied,
                        onCameraReadyChanged = onCameraReadyChanged,
                        onCameraProfileResolved = onCameraProfileResolved,
                        onCalibrationDetected = onCalibrationDetected,
                        onShotDetected = onShotDetected,
                        isWideLayout = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TargetReviewPanel(
                        uiState = uiState,
                        onSelectShot = onSelectShot,
                        onAdjustSelected = onAdjustSelected,
                        onReplaySelected = onReplaySelected,
                        onApplyFilter = onApplyFilter,
                        onDeleteLast = { destructiveAction = "last" },
                        onClearCurrentEnd = { destructiveAction = "clear" },
                        onReanalyze = onReanalyze,
                        onFinish = { finish = true },
                        onRejectSelected = onRejectSelected,
                        isWideLayout = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (uiState.isLoading && uiState.sessionId == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    if (uiState.isAdjustSheetVisible && uiState.selectedShot != null && uiState.adjustmentDraft != null) {
        ModalBottomSheet(onDismissRequest = dismissAdjustment,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                val useSplitLayout = maxWidth >= 560.dp

                if (useSplitLayout) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(stringResource(if (uiState.adjustmentDraft.id.startsWith("draft-")) R.string.new_entry else R.string.adjust), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("${uiState.selectedShot.label}: ${uiState.selectedShot.scoreLabel}")
                            Text(uiState.selectedShot.detailLabel)
                            Text(stringResource(R.string.manual_instruction))
                            Text(
                                stringResource(
                                    R.string.adjust_coordinates,
                                    formatMm(uiState.adjustmentDraft.xMm),
                                    formatMm(uiState.adjustmentDraft.yMm),
                                ),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = dismissAdjustment) { Text(stringResource(R.string.close)) }
                                Button(
                                    onClick = onSaveAdjustments,
                                    enabled = uiState.adjustmentDraft.isDirty,
                                ) {
                                    Text(stringResource(R.string.save))
                                }
                            }
                        }
                        DigitalTargetCard(
                            markers = uiState.markers,
                            selectedShotId = uiState.selectedShot.id,
                            targetFaceCode = uiState.targetFaceCode,
                            modifier = Modifier
                                .weight(1f)
                                .height(320.dp),
                            adjustmentDraft = uiState.adjustmentDraft,
                            onUpdateAdjustmentPosition = onUpdateAdjustmentPosition,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(stringResource(if (uiState.adjustmentDraft.id.startsWith("draft-")) R.string.new_entry else R.string.adjust), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("${uiState.selectedShot.label}: ${uiState.selectedShot.scoreLabel}")
                        Text(uiState.selectedShot.detailLabel)
                        Text(stringResource(R.string.manual_instruction))
                        Text(
                            stringResource(
                                R.string.adjust_coordinates,
                                formatMm(uiState.adjustmentDraft.xMm),
                                formatMm(uiState.adjustmentDraft.yMm),
                            ),
                        )
                        DigitalTargetCard(
                            markers = uiState.markers,
                            selectedShotId = uiState.selectedShot.id,
                            targetFaceCode = uiState.targetFaceCode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(230.dp),
                            adjustmentDraft = uiState.adjustmentDraft,
                            onUpdateAdjustmentPosition = onUpdateAdjustmentPosition,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = dismissAdjustment) { Text(stringResource(R.string.close)) }
                            Button(
                                onClick = onSaveAdjustments,
                                enabled = uiState.adjustmentDraft.isDirty,
                            ) {
                                Text(stringResource(R.string.save))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (uiState.isSessionSetupVisible) {
        if (useDialogForSessionSetup) {
            Dialog(onDismissRequest = onDismissSessionSetup) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .fillMaxHeight(0.92f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    SessionSetupSheet(
                        onSettings = { onDismissSessionSetup(); onOpenSettings() },
                        onProfile = { onDismissSessionSetup(); onOpenProfile() },
                        setup = uiState.sessionSetup.copy(canCreate = !uiState.isLoading && uiState.sessionSetup.canCreate),
                        onAthleteSelected = onSetupAthleteChanged,
                        onDistanceSelected = onSetupDistanceChanged,
                        onArrowsPerEndSelected = onSetupArrowsPerEndChanged,
                        onTargetFaceSelected = onSetupTargetFaceChanged,
                        onTrainingGoalChanged = onTrainingGoalChanged,
                        onMetadata = onMetadata,
                        onCreateSession = onCreateSession,
                    )
                }
            }
        } else {
            ModalBottomSheet(
                onDismissRequest = onDismissSessionSetup,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                SessionSetupSheet(
                    onSettings = { onDismissSessionSetup(); onOpenSettings() },
                    onProfile = { onDismissSessionSetup(); onOpenProfile() },
                    setup = uiState.sessionSetup.copy(canCreate = !uiState.isLoading && uiState.sessionSetup.canCreate),
                    onAthleteSelected = onSetupAthleteChanged,
                    onDistanceSelected = onSetupDistanceChanged,
                    onArrowsPerEndSelected = onSetupArrowsPerEndChanged,
                    onTargetFaceSelected = onSetupTargetFaceChanged,
                    onTrainingGoalChanged = onTrainingGoalChanged,
                    onMetadata = onMetadata,
                    onCreateSession = onCreateSession,
                )
            }
        }
    }
}

@Composable
private fun CompactSessionHeader(
    hasSession: Boolean,
    onOpenSessionSetup: () -> Unit,
    onOpenMetrics: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
            val links = buildList {
                add(Triple(R.string.new_session, Icons.Rounded.AddCircleOutline, onOpenSessionSetup))
                if (hasSession) add(Triple(R.string.open_metrics, Icons.Rounded.BarChart, onOpenMetrics))
                add(Triple(R.string.profile, Icons.Rounded.AccountCircle, onOpenProfile))
                add(Triple(R.string.open_settings, Icons.Rounded.Settings, onOpenSettings))
            }
            for ((label, image, action) in links) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = action)
                    .heightIn(min = 50.dp).padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(image, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun LiveActions(
    state: LiveSessionUiState, add: () -> Unit, confirm: () -> Unit, close: () -> Unit,
    adjust: () -> Unit, select: (String) -> Unit,
) {
    val pending = state.shots.filter { it.status == ShotStatus.Pending || it.status == ShotStatus.LowConfidence }
    val current = pending.find { it.id == state.selectedShotId }
    val canAdd = state.shots.size < state.arrowsPerEnd
    val enabled = !state.isLoading && !state.isAdjustSheetVisible && !state.isSessionSetupVisible
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (current != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(current.label + "   ·   " + current.scoreLabel + "   ·   " + current.clockLabel,
                    Modifier.weight(1f), fontWeight = FontWeight.Bold)
                TextButton(onClick = adjust, enabled = enabled) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.adjust))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val slot = Modifier.weight(1f).heightIn(min = 52.dp)
                if (canAdd && state.shots.isEmpty()) {
                    Button(onClick = add, modifier = slot, enabled = enabled) {
                        Icon(Icons.Rounded.Add, null)
                        Text(stringResource(R.string.manual_add))
                    }
                } else {
                    if (canAdd) OutlinedButton(onClick = add, modifier = slot, enabled = enabled) {
                        Text(stringResource(R.string.manual_add))
                    }
                    when {
                        current != null -> Button(onClick = confirm, modifier = slot, enabled = enabled) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(20.dp))
                            Text(stringResource(R.string.confirm_selected_shot))
                        }
                        pending.isNotEmpty() -> Button(onClick = { select(pending.first().id) }, modifier = slot, enabled = enabled) {
                            Text(stringResource(R.string.next_review))
                        }
                        else -> Button(onClick = close, modifier = slot, enabled = enabled && state.shots.isNotEmpty()) {
                            Text(stringResource(R.string.confirm_end))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPanel(
    uiState: LiveSessionUiState,
    onTogglePaused: () -> Unit,
    onArmRecognition: () -> Unit,
    onResetCalibration: () -> Unit,
    onIncreaseDigitalZoom: () -> Unit,
    onDecreaseDigitalZoom: () -> Unit,
    onZoomRatioApplied: (Float) -> Unit,
    onCameraReadyChanged: (Boolean) -> Unit,
    onCameraProfileResolved: (com.autoarchery.app.vision.ResolvedCameraProfile) -> Unit,
    onCalibrationDetected: (com.autoarchery.app.vision.TargetCalibrationResult) -> Unit,
    onShotDetected: (com.autoarchery.app.vision.DetectedShotResult) -> Unit,
    isWideLayout: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = (if (isWideLayout) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ScoreBoard(uiState)
            val ready = uiState.calibrationState != CalibrationState.NotReady
            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = true)
                            .fillMaxHeight(),
                    ) {
                        CameraPreviewSurface(
                            modifier = Modifier.fillMaxSize(),
                            sessionId = uiState.sessionId,
                            targetFaceCode = uiState.targetFaceCode,
                            knownShotCount = uiState.shots.size,
                            isPaused = uiState.blockInput || uiState.sessionId == null || !uiState.isRecognitionArmed,
                            zoomRatio = uiState.zoomRatio,
                            analysisResetToken = uiState.analysisResetToken,
                            onCameraReadyChanged = onCameraReadyChanged,
                            onZoomRatioApplied = onZoomRatioApplied,
                            onCameraProfileResolved = onCameraProfileResolved,
                            onCalibrationDetected = onCalibrationDetected,
                            onShotDetected = onShotDetected,
                        )
                        if (ready) TargetFrameOverlay()
                    }
                    CameraControlColumn(
                        uiState = uiState,
                        onTogglePaused = onTogglePaused,
                        onArmRecognition = onArmRecognition,
                        onResetCalibration = onResetCalibration,
                        onIncreaseDigitalZoom = onIncreaseDigitalZoom,
                        onDecreaseDigitalZoom = onDecreaseDigitalZoom,
                        isWideLayout = true,
                        modifier = Modifier
                            .width(208.dp)
                            .fillMaxHeight(),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (ready) Modifier.height(304.dp) else Modifier.heightIn(min = 64.dp)),
                ) {
                    CameraPreviewSurface(
                        modifier = if (ready) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        sessionId = uiState.sessionId,
                        targetFaceCode = uiState.targetFaceCode,
                        knownShotCount = uiState.shots.size,
                        isPaused = uiState.blockInput || uiState.sessionId == null || !uiState.isRecognitionArmed,
                        zoomRatio = uiState.zoomRatio,
                        analysisResetToken = uiState.analysisResetToken,
                        onCameraReadyChanged = onCameraReadyChanged,
                        onZoomRatioApplied = onZoomRatioApplied,
                        onCameraProfileResolved = onCameraProfileResolved,
                        onCalibrationDetected = onCalibrationDetected,
                        onShotDetected = onShotDetected,
                    )
                    if (ready) TargetFrameOverlay()
                }
                CameraControlColumn(
                    uiState = uiState,
                    onTogglePaused = onTogglePaused,
                    onArmRecognition = onArmRecognition,
                    onResetCalibration = onResetCalibration,
                    onIncreaseDigitalZoom = onIncreaseDigitalZoom,
                    onDecreaseDigitalZoom = onDecreaseDigitalZoom,
                    isWideLayout = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CameraControlColumn(
    uiState: LiveSessionUiState,
    onTogglePaused: () -> Unit,
    onArmRecognition: () -> Unit,
    onResetCalibration: () -> Unit,
    onIncreaseDigitalZoom: () -> Unit,
    onDecreaseDigitalZoom: () -> Unit,
    isWideLayout: Boolean,
    modifier: Modifier = Modifier,
) {
    val ready = uiState.calibrationState == CalibrationState.Calibrated
    val manual = uiState.targetFaceCode.endsWith("TRIPLE")
    val full = uiState.shots.size >= uiState.arrowsPerEnd
    val active = uiState.isRecognitionArmed
    Column(
        modifier = if (isWideLayout) modifier.verticalScroll(rememberScrollState()) else modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (manual || uiState.calibrationState != CalibrationState.NotReady) Text(if (manual) stringResource(R.string.manual_mode) else if (uiState.calibrationState == CalibrationState.NotReady) stringResource(R.string.camera_not_ready) else
            listOf(uiState.zoomLabel, uiState.calibrationLabel,
                when {
                    uiState.isPaused -> stringResource(R.string.hold_label)
                    full -> stringResource(R.string.round_full)
                    else -> uiState.recognitionLabel
                }).joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!manual && uiState.calibrationState != CalibrationState.NotReady) {
                Button(onClick = if (active) onTogglePaused else onArmRecognition,
                    enabled = uiState.sessionId != null && ready && !full && !uiState.finished) {
                    Text(stringResource(when {
                        !active -> R.string.set_detection
                        uiState.isPaused -> R.string.resume_auto
                        else -> R.string.pause_auto
                    }))
                }
                OutlinedButton(onClick = onResetCalibration, enabled = uiState.sessionId != null) {
                    Text(stringResource(R.string.reset_view))
                }
            }
        }
        if (!manual && uiState.calibrationState != CalibrationState.NotReady) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDecreaseDigitalZoom) { Text(stringResource(R.string.zoom_out_quarter)) }
                OutlinedButton(onClick = onIncreaseDigitalZoom) { Text(stringResource(R.string.zoom_in_quarter)) }
            }
        }
    }
}

@Composable
private fun ScoreBoard(state: LiveSessionUiState) {
    val approved = state.shots.filter { it.status == com.autoarchery.app.ui.model.ShotStatus.Confirmed ||
        it.status == com.autoarchery.app.ui.model.ShotStatus.Edited }
    SummaryPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.sessionTitle, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.new_round, state.currentEndIndex) + "  ·  " +
                state.shots.size + " / " + state.arrowsPerEnd, style = MaterialTheme.typography.labelLarge)
        }
        StatStrip(R.string.live_score to approved.sumOf { it.scoreValue }.toString(),
            R.string.review_total to state.pendingCount.toString(),
            R.string.review_score to state.shots.sumOf { it.scoreValue }.toString())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(state.arrowsPerEnd) { i ->
                val shot = state.shots.getOrNull(i)
                val tint = when {
                    shot == null -> Color.White.copy(alpha = .24f)
                    shot in approved -> Mint
                    else -> Color(0xFFFFC777)
                }
                Spacer(Modifier.weight(1f).height(6.dp).background(tint, RoundedCornerShape(3.dp)))
            }
        }
    }
}

@Composable
private fun TargetFrameOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val side = minOf(size.width, size.height) * 0.8f
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f
        drawRect(
            color = Color.White.copy(alpha = 0.75f),
            topLeft = Offset(left, top),
            size = androidx.compose.ui.geometry.Size(side, side),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f),
        )
        drawLine(
            color = Color.White.copy(alpha = 0.6f),
            start = Offset(size.width / 2f, top),
            end = Offset(size.width / 2f, top + side),
            strokeWidth = 2f,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.6f),
            start = Offset(left, size.height / 2f),
            end = Offset(left + side, size.height / 2f),
            strokeWidth = 2f,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetReviewPanel(
    onFinish: () -> Unit,
    onClearCurrentEnd: () -> Unit,
    uiState: LiveSessionUiState,
    onSelectShot: (String) -> Unit,
    onAdjustSelected: () -> Unit,
    onReplaySelected: () -> Unit,
    onApplyFilter: (ReviewFilter) -> Unit,
    onDeleteLast: () -> Unit,
    onReanalyze: () -> Unit,
    onRejectSelected: () -> Unit,
    isWideLayout: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = if (isWideLayout) modifier.fillMaxHeight().verticalScroll(rememberScrollState()) else modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(
                modifier = Modifier.padding(if (isWideLayout) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Heading(stringResource(R.string.profile_map), Icons.Rounded.GpsFixed)
                    Spacer(Modifier.weight(1f))
                    if (uiState.confirmedTotal > 0 && uiState.pendingCount == 0) {
                        TextButton(onClick = onFinish, enabled = !uiState.isLoading) {
                            Text(stringResource(R.string.end_session))
                        }
                    }
                }
                DigitalTargetCard(
                    markers = uiState.filteredMarkers,
                    onMarker = onSelectShot,
                    selectedShotId = uiState.selectedShot?.id,
                    targetFaceCode = uiState.targetFaceCode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isWideLayout) 192.dp else 224.dp),
                    scoreLine = currentEndScoreLine(
                        shots = uiState.shots,
                        arrowsPerEnd = uiState.arrowsPerEnd,
                    ),
                    scoreValues = currentEndScoreValues(
                        shots = uiState.shots,
                        arrowsPerEnd = uiState.arrowsPerEnd,
                    ),
                )
                if (uiState.shots.isNotEmpty()) {
                    val filters = listOf(ReviewFilter.All, ReviewFilter.PendingOnly, ReviewFilter.LowConfidenceOnly)
                    PageTabs(listOf(R.string.filter_all, R.string.filter_pending, R.string.filter_low_conf),
                        filters.indexOf(uiState.reviewFilter)) { onApplyFilter(filters[it]) }
                }
                if (uiState.pendingCount > 0) {
                    Text(
                        text = stringResource(R.string.review_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.shot_list), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (uiState.filteredShots.isEmpty()) {
                    Text(stringResource(when {
                        uiState.isLoading -> R.string.loading
                        uiState.shots.isEmpty() -> R.string.no_entries
                        else -> R.string.no_match
                    }))
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        uiState.filteredShots.forEach { shot ->
                            ShotRow(
                                shot = shot,
                                isSelected = uiState.selectedShot?.id == shot.id,
                                onClick = { onSelectShot(shot.id) },
                            )
                        }
                    }
                }
            }
        }

        uiState.selectedShot?.takeUnless { uiState.isAdjustSheetVisible }?.let { selectedShot ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(selectedShot.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(selectedShot.scoreLabel)
                    Text(selectedShot.detailLabel)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onReplaySelected) { Text(stringResource(R.string.replay_tts)) }
                        OutlinedButton(onClick = onAdjustSelected) { Text(stringResource(R.string.adjust)) }

                    }
                }
            }
        }

        if (uiState.shots.isNotEmpty() && !uiState.finished) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uiState.selectedShot != null) {
                    androidx.compose.material3.TextButton(onClick = onRejectSelected) {
                        Text(stringResource(R.string.reject_entry), color = MaterialTheme.colorScheme.error)
                    }
                    androidx.compose.material3.TextButton(onClick = onReanalyze) { Text(stringResource(R.string.reanalyze_selected)) }
                }
                TextButton(onClick = onDeleteLast) { Text(stringResource(R.string.delete_last)) }
                TextButton(onClick = onClearCurrentEnd) {
                    Text(stringResource(R.string.clear_current_end), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        uiState.endSummary?.takeIf { uiState.shots.isNotEmpty() }?.let { endSummary ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.end_summary), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(endSummary.summaryLine)
                    Text(endSummary.detailLine)
                    if (uiState.pendingCount > 0) Text(stringResource(R.string.review_warning))
                }
            }
        }
    }
}

@Composable
internal fun DigitalTargetCard(
    markers: List<ShotMarkerUi>,
    selectedShotId: String?,
    targetFaceCode: String,
    modifier: Modifier = Modifier,
    scoreLine: String? = null,
    scoreValues: List<String> = emptyList(),
    onMarker: ((String) -> Unit)? = null,
    adjustmentDraft: ShotAdjustmentUi? = null,
    onUpdateAdjustmentPosition: ((Float, Float) -> Unit)? = null,
) {
    var isScoreExpanded by rememberSaveable(scoreLine) { mutableStateOf(true) }
    val latestDraft by rememberUpdatedState(adjustmentDraft)
    val canvasModifier = if (adjustmentDraft != null && onUpdateAdjustmentPosition != null) {
        Modifier
            .fillMaxSize()
            .pointerInput(adjustmentDraft.id) {
                detectTapGestures { pos ->
                    val layout = targetLayout(size.width.toFloat(),size.height.toFloat())
                    onUpdateAdjustmentPosition((pos.x-layout.center.x)/layout.scoringRadiusPx,
                        (pos.y-layout.center.y)/layout.scoringRadiusPx)
                }
            }
            .pointerInput(adjustmentDraft.id) {
                var currentX = adjustmentDraft.xNormalized
                var currentY = adjustmentDraft.yNormalized
                detectDragGestures(
                    onDragStart = {
                        currentX = latestDraft?.xNormalized ?: currentX
                        currentY = latestDraft?.yNormalized ?: currentY
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val normalizedDelta = dragAmount.toNormalizedDelta(
                            scoringRadiusPx = targetLayout(size.width.toFloat(), size.height.toFloat()).scoringRadiusPx,
                        )
                        currentX = (currentX + normalizedDelta.x).coerceIn(-1f, 1f)
                        currentY = (currentY + normalizedDelta.y).coerceIn(-1f, 1f)
                        onUpdateAdjustmentPosition(currentX, currentY)
                    },
                )
            }
    } else if (onMarker != null) {
        Modifier.fillMaxSize().pointerInput(markers) {
            detectTapGestures { pos ->
                val layout = targetLayout(size.width.toFloat(),size.height.toFloat())
                fun distance(m: ShotMarkerUi) = (pos - layout.center - Offset(m.xNormalized, m.yNormalized) * layout.scoringRadiusPx).getDistance()
                markers.minByOrNull(::distance)?.takeIf { distance(it) <= 24.dp.toPx() }?.let { onMarker(it.id) }
            }
        }
    } else {
        Modifier.fillMaxSize()
    }

    Surface(modifier = modifier, tonalElevation = 2.dp) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawTargetFace(
                    targetFaceCode = targetFaceCode,
                    layout = targetLayout(size.width, size.height),
                )
            }
            Canvas(modifier = canvasModifier.testTag(if (adjustmentDraft == null) "review_map" else "draft_map")) {
                val targetLayout = targetLayout(size.width, size.height)
                val draftMarker = adjustmentDraft?.takeIf { it.id.startsWith("draft-") }?.let {
                    com.autoarchery.app.ui.model.ShotMarkerUi(it.id,it.xNormalized,it.yNormalized,it.status)
                }
                val displayedMarkers = (markers + listOfNotNull(draftMarker)).map { marker ->
                    if (adjustmentDraft != null && marker.id == adjustmentDraft.id) {
                        marker.copy(
                            xNormalized = adjustmentDraft.xNormalized,
                            yNormalized = adjustmentDraft.yNormalized,
                        )
                    } else {
                        marker
                    }
                }

                displayedMarkers.forEach { marker ->
                    val point = Offset(
                        x = targetLayout.center.x + (marker.xNormalized * targetLayout.scoringRadiusPx),
                        y = targetLayout.center.y + (marker.yNormalized * targetLayout.scoringRadiusPx),
                    )
                    val isSelected = marker.id == selectedShotId
                    val backgroundColor = targetFaceBackgroundColor(
                        targetFaceCode = targetFaceCode,
                        xNormalized = marker.xNormalized,
                        yNormalized = marker.yNormalized,
                    )
                    val contrastColor = contrastColorFor(backgroundColor)
                    drawCircle(
                        color = contrastColor,
                        radius = if (isSelected) 16f else 12f,
                        center = point,
                    )
                    drawCircle(
                        color = if (isSelected) Color(0xFF0D47A1) else marker.status.color,
                        radius = if (isSelected) 11f else 8f,
                        center = point,
                    )
                    if (isSelected) {
                        drawCircle(
                            color = if (Color(0xFF0D47A1).luminance() < 0.45f) Color.White else Color.Black,
                            radius = 4f,
                            center = point,
                        )
                    }
                }
            }
            if (!scoreLine.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { isScoreExpanded = !isScoreExpanded },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                            .padding(
                                horizontal = if (isScoreExpanded) 10.dp else 12.dp,
                                vertical = if (isScoreExpanded) 6.dp else 4.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        if (isScoreExpanded) {
                            Text(
                                text = stringResource(R.string.current_end_scores_title),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                scoreValues.forEach { value ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        shape = MaterialTheme.shapes.small,
                                    ) {
                                        Text(
                                            text = value,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.current_end_scores_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class TargetLayout(
    val center: Offset,
    val scoringRadiusPx: Float,
)

private fun targetLayout(width: Float, height: Float): TargetLayout {
    val squareSize = minOf(width, height)
    return TargetLayout(
        center = Offset(width / 2f, height / 2f),
        scoringRadiusPx = squareSize * TARGET_OUTER_RADIUS_FRACTION,
    )
}

private const val TARGET_VIEWBOX_SIZE = 612f
private const val TARGET_OUTER_RADIUS = 280f
private const val TARGET_OUTER_RADIUS_FRACTION = TARGET_OUTER_RADIUS / TARGET_VIEWBOX_SIZE

private fun Offset.toNormalizedDelta(scoringRadiusPx: Float): Offset =
    Offset(
        x = x / scoringRadiusPx,
        y = y / scoringRadiusPx,
    )

private fun targetFaceBackgroundColor(
    targetFaceCode: String,
    xNormalized: Float,
    yNormalized: Float,
): Color {
    val halfExtentMm = normalizationHalfExtentMm(targetFaceCode)
    val xMm = xNormalized * halfExtentMm
    val yMm = yNormalized * halfExtentMm
    val nearestSpot = targetSpotCenters(targetFaceCode).minByOrNull { spot ->
        kotlin.math.sqrt(((xMm - spot.xMm) * (xMm - spot.xMm)) + ((yMm - spot.yMm) * (yMm - spot.yMm)))
    } ?: return TARGET_PAPER_COLOR
    val relativeX = xMm - nearestSpot.xMm
    val relativeY = yMm - nearestSpot.yMm
    val radius = kotlin.math.sqrt((relativeX * relativeX) + (relativeY * relativeY))
    val radiusInRings = radius / targetFaceSpec(targetFaceCode).ringWidthMm
    val band = targetScoringBands(targetFaceCode)
        .firstOrNull { scoringBand -> radiusInRings <= scoringBand.outerRadiusRings }
    return band?.let { targetBandColor(it.id) } ?: TARGET_PAPER_COLOR
}

private fun contrastColorFor(backgroundColor: Color): Color =
    if (backgroundColor.luminance() < 0.45f) Color.White else Color(0xFF101010)

private fun currentEndScoreLine(
    shots: List<ShotRowUi>,
    arrowsPerEnd: Int,
): String {
    return currentEndScoreValues(shots, arrowsPerEnd).joinToString(separator = "·")
}

private fun currentEndScoreValues(
    shots: List<ShotRowUi>,
    arrowsPerEnd: Int,
): List<String> {
    val values = shots.map(::compactScoreLabel).toMutableList()
    repeat((arrowsPerEnd - values.size).coerceAtLeast(0)) {
        values += "—"
    }
    return values
}

private fun compactScoreLabel(shot: ShotRowUi): String =
    when {
        shot.isX -> "X"
        shot.scoreValue <= 0 -> "M"
        else -> shot.scoreValue.toString()
    }

private fun targetBandColor(id: TargetScoringBandId): Color =
    when (id) {
        TargetScoringBandId.X,
        TargetScoringBandId.Score10,
        TargetScoringBandId.Score9,
        -> Color(0xFFF8CC3B)
        TargetScoringBandId.Score8,
        TargetScoringBandId.Score7,
        -> Color(0xFFF53A18)
        TargetScoringBandId.Score6,
        TargetScoringBandId.Score5,
        -> Color(0xFF44B6F3)
        TargetScoringBandId.Score4,
        TargetScoringBandId.Score3,
        -> Color(0xFF1F1F1F)
        TargetScoringBandId.Score2,
        TargetScoringBandId.Score1,
        -> Color(0xFFF4F4F1)
        TargetScoringBandId.Miss -> Color(0xFF9AA0A6)
    }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTargetFace(
    targetFaceCode: String,
    layout: TargetLayout,
) {
    val spec = targetFaceSpec(targetFaceCode)
    val halfExtentMm = normalizationHalfExtentMm(targetFaceCode)
    val visibleSpotRadiusMm = visibleSpotRadiusMm(targetFaceCode)
    drawRect(color = TARGET_PAPER_COLOR)
    targetSpotCenters(targetFaceCode).forEach { spotCenter ->
        val center = Offset(
            x = layout.center.x + ((spotCenter.xMm / halfExtentMm) * layout.scoringRadiusPx),
            y = layout.center.y + ((spotCenter.yMm / halfExtentMm) * layout.scoringRadiusPx),
        )
        drawCircle(
            color = TARGET_PAPER_COLOR,
            radius = layout.scoringRadiusPx * (visibleSpotRadiusMm / halfExtentMm),
            center = center,
        )
        targetScoringBands(targetFaceCode)
            .sortedByDescending { it.outerRadiusRings }
            .forEach { band ->
                val radiusPx = layout.scoringRadiusPx * ((band.outerRadiusRings * spec.ringWidthMm) / halfExtentMm)
                drawCircle(
                    color = targetBandColor(band.id),
                    radius = radiusPx,
                    center = center,
                )
            }
        for (ringIndex in spec.visibleRingCount downTo 1) {
            val radiusPx = layout.scoringRadiusPx * (((ringIndex.toFloat() * spec.ringWidthMm)) / halfExtentMm)
            drawCircle(
                color = TARGET_RING_STROKE_COLOR,
                radius = radiusPx,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4f),
            )
        }
        drawCircle(
            color = TARGET_RING_STROKE_COLOR,
            radius = layout.scoringRadiusPx * ((0.5f * spec.ringWidthMm) / halfExtentMm),
            center = center,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f),
        )
    }
}

@Composable
private fun ShotRow(
    shot: ShotRowUi,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface

    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = containerColor)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(shot.label, fontWeight = FontWeight.SemiBold)
                Text("${shot.scoreLabel} • ${shot.clockLabel}")
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(when (shot.status) { com.autoarchery.app.ui.model.ShotStatus.Pending -> R.string.status_pending; com.autoarchery.app.ui.model.ShotStatus.Confirmed -> R.string.status_confirmed; com.autoarchery.app.ui.model.ShotStatus.Edited -> R.string.shot_edited; com.autoarchery.app.ui.model.ShotStatus.LowConfidence -> R.string.status_low }))
                Text(stringResource(if (shot.isManual) R.string.manual_source else R.string.shot_auto))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionSetupSheet(
    onProfile: () -> Unit,
    onSettings: () -> Unit,
    setup: SessionSetupUi,
    onAthleteSelected: (String) -> Unit,
    onDistanceSelected: (Int) -> Unit,
    onArrowsPerEndSelected: (Int) -> Unit,
    onTargetFaceSelected: (String) -> Unit,
    onTrainingGoalChanged: (String) -> Unit,
    onMetadata: (SessionSetupUi) -> Unit,
    onCreateSession: () -> Unit,
) {
    val setupChipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
    )
    var more by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.session_setup_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.select_shooter), modifier = Modifier.padding(vertical = 12.dp), fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onProfile) {
                    Icon(Icons.Rounded.AccountCircle, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.profile))
                }
                TextButton(onClick = onSettings) { Text(stringResource(R.string.player_manage)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                setup.athleteOptions.forEach { athlete ->
                    FilterChip(
                        selected = setup.selectedAthleteId == athlete.id,
                        onClick = { onAthleteSelected(athlete.id) },
                        colors = setupChipColors,
                        label = { Text(athlete.name) },
                    )
                }
            }
            Text(stringResource(R.string.select_distance), fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(18, 30, 50, 70).forEach { distance ->
                    val chosen = setup.selectedDistanceM == distance
                    Surface(onClick = { onDistanceSelected(distance) }, modifier = Modifier.weight(1f),
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)) {
                        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                            Text("$distance m", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Text(stringResource(R.string.arrows_per_end), fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 6).forEach { count ->
                    val chosen = setup.selectedArrowsPerEnd == count
                    Surface(onClick = { onArrowsPerEndSelected(count) }, modifier = Modifier.weight(1f),
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)) {
                        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                            Text(count.toString(), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Text(stringResource(R.string.target_face), fontWeight = FontWeight.SemiBold)
            var faces by rememberSaveable { mutableStateOf(false) }
            Box {
                val options = targetFaceOptions()
                OutlinedButton(onClick = { faces = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(12.dp)) {
                    Text(options.firstOrNull { it.first == setup.selectedTargetFace }?.second ?: setup.selectedTargetFace,
                        Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore, null)
                }
                androidx.compose.material3.DropdownMenu(expanded = faces, onDismissRequest = { faces = false }) {
                    options.forEach { (value, label) ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(label) }, onClick = {
                            onTargetFaceSelected(value)
                            faces = false
                        })
                    }
                }
            }
            TextButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth()) {
                Icon(if (more) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                Text(stringResource(R.string.more_fields))
            }
            if (more) {
                OutlinedTextField(
                    value = setup.trainingGoal,
                    onValueChange = onTrainingGoalChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.training_goal_hint)) },
                )
                OutlinedTextField(setup.location, { onMetadata(setup.copy(location = it)) }, label = {Text(stringResource(R.string.location_name))}, modifier=Modifier.fillMaxWidth())
                OutlinedTextField(setup.tags, { onMetadata(setup.copy(tags = it)) }, label = {Text(stringResource(R.string.drill_tags))}, modifier=Modifier.fillMaxWidth())
                OutlinedTextField(setup.conditions, { onMetadata(setup.copy(conditions = it)) }, label = {Text(stringResource(R.string.conditions))}, modifier=Modifier.fillMaxWidth())
            }
        }
        Button(onClick = onCreateSession, enabled = setup.canCreate,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 52.dp)) {
            Text(stringResource(R.string.create_session))
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

private fun formatMm(value: Float): String = String.format(Locale.US, "%.1f", value)

@Composable
private fun targetFaceOptions(): List<Pair<String, String>> =
    supportedTargetFaceSpecs().map { spec ->
        spec.code to when (spec.code) {
            "FACE_122CM" -> stringResource(R.string.face_122cm)
            "FACE_80CM_10_RING" -> stringResource(R.string.face_80cm_10_ring)
            "FACE_80CM_5_RING" -> stringResource(R.string.face_80cm_inner_5)
            "FACE_60CM_6_RING" -> stringResource(R.string.face_60cm_inner_6)
            "FACE_40CM" -> stringResource(R.string.face_40cm)
            "FACE_40CM_6_RING" -> stringResource(R.string.face_40cm_inner_6)
            "FACE_20CM_5_RING" -> stringResource(R.string.face_20cm_inner_5)
            "FACE_20CM_5_RING_TRIPLE" -> stringResource(R.string.face_20cm_inner_5_triple)
            else -> spec.label
        }
    }

private val TARGET_PAPER_COLOR = Color(0xFFF7F3E8)
private val TARGET_RING_STROKE_COLOR = Color(0xFF2F2A24)
