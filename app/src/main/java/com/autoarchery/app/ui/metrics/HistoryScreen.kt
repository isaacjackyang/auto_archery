package com.autoarchery.app.ui.metrics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.autoarchery.app.AutoArcheryApplication
import com.autoarchery.app.R
import com.autoarchery.app.data.local.entity.TrainingSessionEntity
import com.autoarchery.app.domain.targetFaceLabel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    initial: String, manage: () -> Unit, back: () -> Unit,
    detail: (String) -> Unit, resume: (String) -> Unit,
) {
    val db = (LocalContext.current.applicationContext as AutoArcheryApplication).database
    val sessions by remember(db) { db.trainingSessionDao().observeHistory() }.collectAsState(initial = null)
    val people by remember(db) { db.athleteDao().observeAll() }.collectAsState(initial = null)
    val settings by remember(db) { db.appPreferenceDao().observePreference() }.collectAsState(initial = null)
    var choice by rememberSaveable { mutableStateOf(initial) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val person = when (choice) {
        "default" -> people?.find { it.id == settings?.defaultAthleteId } ?: people?.firstOrNull()
        else -> people?.find { it.id == choice }
    }
    val history = remember(sessions, person) {
        sessions.orEmpty().filter { person == null || it.athleteId == person.id }
    }
    val finished = remember(history, person) { completedFor(history, person?.id.orEmpty()) }
    val tabs = listOf(R.string.profile_history, R.string.profile_map, R.string.profile_habits, R.string.profile_rating)
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.profile)) },
            navigationIcon = { TextButton(onClick = back) { Text(stringResource(R.string.back)) } },
            actions = { TextButton(onClick = manage) { Text(stringResource(R.string.player_manage)) } })
    }) { pad ->
        if (people == null || sessions == null) {
            LinearProgressIndicator(Modifier.padding(pad).fillMaxWidth())
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            var expanded by remember { mutableStateOf(false) }
            Box {
                FilledTonalButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text((person?.displayName ?: stringResource(R.string.all_people)) + "   ▾",
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.all_people)) },
                        onClick = { choice = "all"; tab = 0; expanded = false })
                    people.orEmpty().forEach { p ->
                        DropdownMenuItem(text = {
                            Text(p.displayName + if (p.id == settings?.defaultAthleteId)
                                " · " + stringResource(R.string.default_badge) else "")
                        }, onClick = { choice = p.id; expanded = false })
                    }
                }
            }
            if (person != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEachIndexed { index, label ->
                        FilterChip(tab == index, { tab = index }, label = { Text(stringResource(label)) })
                    }
                }
            } else Text(stringResource(R.string.choose_for_analysis), style = MaterialTheme.typography.bodySmall)
            key(person?.id, tab) {
                if (person == null || tab == 0) {
                    Records(history, person?.notes, person?.displayName, detail, resume)
                } else ProfileInsights(tab, finished, db, detail)
            }
        }
    }
}

@Composable
private fun Records(
    history: List<TrainingSessionEntity>, notes: String?, name: String?,
    detail: (String) -> Unit, resume: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var finished by rememberSaveable { mutableStateOf(false) }
    val date = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val rows = remember(history, query, finished, name) {
        val terms = query.trim().split(" ")
        history.filter { s ->
            val key = listOf(name, s.title, s.athleteName, s.locationName, s.trainingGoal, s.drillTagsJson,
                "${s.distanceM}m", targetFaceLabel(s.targetFaceCode), date.format(Date(s.startedAt)))
                .filterNotNull().joinToString(" ")
            (!finished || s.endedAt != null) && terms.all { key.contains(it, true) }
        }
    }
    val scroll = rememberLazyListState()
    LazyColumn(state = scroll, verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            if (!notes.isNullOrBlank()) Text(notes, style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.search_history)) },
                trailingIcon = if (query.isBlank()) null else {
                    { TextButton(onClick = { query = "" }) { Text(stringResource(R.string.reset_search)) } }
                })
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                FilterChip(finished, { finished = !finished }, label = { Text(stringResource(R.string.closed_only)) })
                Text(stringResource(R.string.profile_count, rows.size), Modifier.padding(start = 12.dp))
            }
            if (rows.isEmpty()) Text(stringResource(if (history.isEmpty()) R.string.no_training_records else R.string.no_match))
        }
        items(rows, key = { it.id }) { item ->
            Card(onClick = { detail(item.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(date.format(Date(item.startedAt)) + "  ·  " + stringResource(
                        if (item.endedAt == null) R.string.in_progress else R.string.complete_score),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    Text(listOfNotNull("${item.distanceM} m", targetFaceLabel(item.targetFaceCode), item.locationName)
                        .joinToString("  ·  "))
                    Text(stringResource(R.string.record_summary, item.totalScore, item.totalArrows))
                    Row {
                        TextButton(onClick = { detail(item.id) }) { Text(stringResource(R.string.open_metrics)) }
                        if (item.endedAt == null) TextButton(onClick = { resume(item.id) }) { Text(stringResource(R.string.resume_session)) }
                    }
                }
            }
        }
    }
}
