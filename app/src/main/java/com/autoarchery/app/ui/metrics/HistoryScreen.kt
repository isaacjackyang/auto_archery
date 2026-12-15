package com.autoarchery.app.ui.metrics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.autoarchery.app.AutoArcheryApplication
import com.autoarchery.app.R
import com.autoarchery.app.domain.targetFaceLabel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(back: () -> Unit, detail: (String) -> Unit, resume: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as AutoArcheryApplication
    val history = remember(app) { app.database.trainingSessionDao().observeHistory() }
    val sessions by history.collectAsState(initial = null)
    var query by rememberSaveable { mutableStateOf("") }
    var finished by rememberSaveable { mutableStateOf(false) }
    val date = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val rows = remember(sessions,query,finished) {
        sessions.orEmpty().filter { s ->
            val key = listOf(s.title,s.athleteName,s.locationName,s.trainingGoal,s.drillTagsJson,
                "${s.distanceM}m",targetFaceLabel(s.targetFaceCode),date.format(Date(s.startedAt))).filterNotNull().joinToString(" ")
            (!finished || s.endedAt != null) && query.trim().split(" ").all { key.contains(it,true) }
        }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.training_records)) },
            navigationIcon = { TextButton(onClick = back) { Text(stringResource(R.string.back)) } })
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            OutlinedTextField(query, { query=it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.search_history)) })
            FilterChip(finished,{finished=!finished},label={Text(stringResource(R.string.closed_only))})
            if (rows.isEmpty()) Text(stringResource(if (sessions==null) R.string.loading else R.string.no_match))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding=PaddingValues(bottom=24.dp)) {
                items(rows,key={it.id}) { item ->
                    Card(onClick = { detail(item.id) }, modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text(date.format(Date(item.startedAt))+"  ·  "+stringResource(
                                if (item.endedAt == null) R.string.in_progress else R.string.complete_score),
                                style=MaterialTheme.typography.labelLarge, color=MaterialTheme.colorScheme.primary)
                            Text(item.title+"  ·  "+targetFaceLabel(item.targetFaceCode),style=MaterialTheme.typography.titleMedium)
                            item.locationName?.let { Text(it) }
                            Text(stringResource(R.string.record_summary,item.totalScore,item.totalArrows))
                            Row {
                                TextButton(onClick={detail(item.id)}) { Text(stringResource(R.string.open_metrics)) }
                                if (item.endedAt == null) TextButton(onClick={resume(item.id)}) { Text(stringResource(R.string.resume_session)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
