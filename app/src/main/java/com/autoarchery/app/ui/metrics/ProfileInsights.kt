package com.autoarchery.app.ui.metrics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.autoarchery.app.R
import com.autoarchery.app.data.local.AutoArcheryDatabase
import com.autoarchery.app.data.local.entity.ArrowShotEntity
import com.autoarchery.app.data.local.entity.TrainingSessionEntity
import com.autoarchery.app.domain.mmToNormalized
import com.autoarchery.app.domain.targetFaceLabel
import com.autoarchery.app.ui.live.DigitalTargetCard
import com.autoarchery.app.ui.model.ShotMarkerUi
import com.autoarchery.app.ui.model.ShotStatus
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.hypot

@Composable
internal fun ProfileInsights(
    tab: Int, completed: List<TrainingSessionEntity>, db: AutoArcheryDatabase, detail: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(when (tab) {
            1 -> R.string.placement_title
            2 -> R.string.habits_title
            else -> R.string.rating_title
        }), style = MaterialTheme.typography.titleLarge)
        if (completed.isEmpty()) {
            Text(stringResource(R.string.insights_empty))
            return@Column
        }
        if (tab == 2) {
            Schedule(habits(completed))
            return@Column
        }
        val groups = remember(completed) { completed.byConditions() }
        var index by rememberSaveable { mutableIntStateOf(0) }
        val condition = groups.keys.elementAtOrNull(index) ?: groups.keys.first()
        val matching = groups.getValue(condition)
        var expanded by remember { mutableStateOf(false) }
        fun label(key: Conditions) = "${key.distance} m  ·  ${targetFaceLabel(key.face)}"
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(label(condition) + "   ▾")
            }
            DropdownMenu(expanded, { expanded = false }) {
                groups.keys.forEachIndexed { i, key ->
                    DropdownMenuItem(text = { Text(label(key)) }, onClick = { index = i; expanded = false })
                }
            }
        }
        val recent = matching.take(if (tab == 1) 3 else 6)
        key(condition) {
            if (tab == 1) Placement(recent, db) else Rating(recent)
        }
        val date = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
        Text(stringResource(R.string.sources), style = MaterialTheme.typography.titleMedium)
        recent.forEach { session ->
            OutlinedCard(onClick = { detail(session.id) }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(date.format(Date(session.startedAt)))
                        Text(stringResource(R.string.record_summary, session.totalScore, session.totalArrows),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Text(stringResource(R.string.points_avg, session.totalScore.toDouble() / session.totalArrows) + "  ›",
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun Highlight(title: String, subtitle: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Rating(rows: List<TrainingSessionEntity>) {
    val recent = rows.take(3).segment() ?: return
    val prior = rows.drop(3).segment()
    Highlight(stringResource(R.string.points_avg, recent.average),
        stringResource(R.string.segment_count, minOf(3, rows.size), recent.count))
    if (prior == null || rows.size < 6) {
        Text(stringResource(R.string.need_history, 6 - rows.size))
    } else {
        val delta = recent.average - prior.average
        val direction = when {
            delta >= 0.005 -> R.string.increased
            delta <= -0.005 -> R.string.decreased
            else -> R.string.no_change
        }
        Text(stringResource(direction, kotlin.math.abs(delta)), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.previous_segment, prior.count, prior.average))
    }
    Text(stringResource(R.string.rating_help), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Schedule(stats: Habits) {
    Highlight(stringResource(R.string.active_days, stats.days, stats.sessions),
        stringResource(R.string.period_summary, stats.entries, stats.entries.toDouble() / maxOf(1, stats.sessions)))
    Text(stringResource(R.string.habits_help), style = MaterialTheme.typography.bodySmall)
    if (stats.sessions == 0) return
    Text(stringResource(R.string.weekly), style = MaterialTheme.typography.titleMedium)
    stats.weekly.forEachIndexed { i, n ->
        Bar(stringResource(R.string.days_ago, 27 - i * 7, 21 - i * 7), n, stats.weekly.max())
    }
    Text(stringResource(R.string.time_slots), style = MaterialTheme.typography.titleMedium)
    stats.periods.forEachIndexed { i, n ->
        Bar("%02d:00–%02d:59".format(i * 6, i * 6 + 5), n, stats.periods.max())
    }
}

@Composable
private fun Bar(label: String, n: Int, max: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(progress = { n.toFloat() / max.coerceAtLeast(1) }, modifier = Modifier.weight(1f))
        Text("  $n", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Placement(recent: List<TrainingSessionEntity>, db: AutoArcheryDatabase) {
    val ids = recent.map { it.id }
    val face = recent.first().targetFaceCode
    val points by produceState<List<ArrowShotEntity>?>(null, ids) {
        value = db.arrowShotDao().approvedForSessions(ids)
    }
    val data = points
    if (data == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    if (data.isEmpty()) {
        Text(stringResource(R.string.insights_empty))
        return
    }
    val xy = remember(data) { data.map { (it.correctedXMm ?: it.xMm) to (it.correctedYMm ?: it.yMm) } }
    val markers = remember(data, face) {
        xy.mapIndexed { i, p -> ShotMarkerUi(data[i].id, mmToNormalized(p.first, face),
            mmToNormalized(p.second, face), ShotStatus.Confirmed) }
    }
    Text(stringResource(R.string.segment_count, recent.size, data.size))
    DigitalTargetCard(markers = markers, selectedShotId = null, targetFaceCode = face,
        modifier = Modifier.fillMaxWidth().height(245.dp))
    if (xy.size >= 2) {
        val spread = remember(xy) {
            val x = xy.map { it.first }.average()
            val y = xy.map { it.second }.average()
            xy.map { hypot(it.first - x, it.second - y) }.average()
        }
        Text(stringResource(R.string.spread_distance, spread), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.spread_help), style = MaterialTheme.typography.bodySmall)
    } else Text(stringResource(R.string.need_points))
}
