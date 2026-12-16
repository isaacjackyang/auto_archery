package com.autoarchery.app.ui.metrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autoarchery.app.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import com.autoarchery.app.ui.*
import com.autoarchery.app.domain.targetFaceLabel

@Composable
fun MetricsRoute(
    sessionId: String,
    onBackToLive: () -> Unit,
    viewModel: MetricsViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val localeTag = androidx.compose.ui.platform.LocalConfiguration.current.locales.toLanguageTags()
    androidx.compose.runtime.LaunchedEffect(localeTag) { viewModel.refreshLanguage() }


    LaunchedEffect(sessionId) {
        viewModel.bindSession(sessionId)
    }

    MetricsScreen(uiState = uiState, onBackToLive = onBackToLive, addNote = viewModel::addNote)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetricsScreen(
    addNote: (String?,String?,String) -> Unit,
    uiState: MetricsUiState,
    onBackToLive: () -> Unit,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val holder = rememberSaveableStateHolder()
    val chart = rememberSaveable { mutableIntStateOf(0) }
    val selectedEnd = rememberSaveable { mutableIntStateOf(0) }
    val note = rememberSaveable { mutableStateOf("") }
    val scope = rememberSaveable { mutableIntStateOf(0) }
    Scaffold(topBar = {
        androidx.compose.foundation.layout.Column {
            TopAppBar(title = {
                Text(uiState.athleteName.ifBlank { stringResource(R.string.metrics_title) },
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }, navigationIcon = {
                TextButton(onClick = onBackToLive) { Text(stringResource(R.string.back)) }
            }, actions = { if (uiState.athleteName.isNotBlank()) Text(stringResource(R.string.metrics_title),
                modifier = Modifier.padding(end = 16.dp), style = MaterialTheme.typography.labelLarge) })
            androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp)) {
                PageTabs(listOf(R.string.results_tab, R.string.more_stats, R.string.table_tab, R.string.notes_tab), page) { page = it }
            }
        }
    }) { innerPadding ->
        holder.SaveableStateProvider(page) {
            LazyColumn(Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                uiState.errorMessage?.let { message ->
                    item { Text(message, color = MaterialTheme.colorScheme.error) }
                }
                val data = uiState.snapshot
                if (data == null) {
                    if (uiState.isLoading) item { Text(stringResource(R.string.loading)) }
                } else when (page) {
                    0 -> {
                        item {
                            val s = data.session
                            SummaryPanel {
                                Text(listOfNotNull("${s.distanceM} m", targetFaceLabel(s.targetFaceCode), s.locationName)
                                    .joinToString("   ·   "), style = MaterialTheme.typography.labelLarge)
                                StatStrip(R.string.total_label to s.totalScore.toString(), R.string.avg_label to
                                    if (s.totalArrows > 0) "%.2f".format(s.totalScore.toDouble()/s.totalArrows) else "—",
                                    R.string.entries_label to s.totalArrows.toString())
                            }
                        }
                        item { ScoreCharts(data, chart, selectedEnd) }
                        item { SheetPanel { ReportActions(data) } }
                    }
                    1 -> {
                        item {
                            SheetPanel {
                                Heading(uiState.sessionTitle, Icons.Rounded.Event)
                                data.session.locationName?.let { Text(stringResource(R.string.location_label, it)) }
                                data.session.environmentNote?.let { Text(it) }
                                if (uiState.trainingGoal.isNotBlank()) Text(stringResource(R.string.training_goal) + "  " + uiState.trainingGoal)
                                if (uiState.tags.isNotEmpty()) Text(stringResource(R.string.tags) + "  " + uiState.tags.joinToString())
                                Text(uiState.sessionSummary)
                                if (uiState.coachSummary.isNotBlank()) Text(uiState.coachSummary)
                            }
                        }
                        item {
                            SheetPanel {
                                Heading(stringResource(R.string.comparison), Icons.AutoMirrored.Rounded.CompareArrows)
                                Text(uiState.comparisonHeadline)
                                data.comparisonSession?.let { Text(stringResource(R.string.compare_counts, data.session.totalArrows, it.totalArrows)) }
                                Text(uiState.comparisonDetails)
                            }
                        }
                        item { Heading(stringResource(R.string.session_summary), Icons.Rounded.BarChart) }
                        if (uiState.endSummaries.isEmpty()) item { Text(stringResource(R.string.no_arrows_yet)) }
                        items(uiState.endSummaries.size) { i -> SheetPanel { Text(uiState.endSummaries[i]) } }
                    }
                    2 -> {
                        item { Heading(stringResource(R.string.arrow_table), Icons.AutoMirrored.Rounded.List) }
                        if (uiState.arrowRows.isEmpty()) item { Text(stringResource(R.string.no_arrows_yet)) }
                        items(uiState.arrowRows.size) { i ->
                            val row = uiState.arrowRows[i]
                            SheetPanel {
                                Text(row.left, fontWeight = FontWeight.Bold)
                                Text(row.right, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    else -> {
                        item { SheetPanel {
                            Heading(stringResource(R.string.coach_notes), Icons.Rounded.EditNote)
                            NoteEditor(data, note, scope, addNote)
                        } }
                        items(uiState.notes.size) { i -> SheetPanel { Text(uiState.notes[i]) } }
                    }
                }
            }
        }
    }
}
