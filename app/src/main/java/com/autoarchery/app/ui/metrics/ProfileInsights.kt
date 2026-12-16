package com.autoarchery.app.ui.metrics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.autoarchery.app.ui.*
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
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading(stringResource(when (tab) {
            1 -> R.string.placement_title
            2 -> R.string.habits_title
            else -> R.string.rating_title
        }))
        if (completed.isEmpty()) {
            Text(stringResource(R.string.insights_empty))
            return@Column
        }
        if (tab == 2) {
            Schedule(habits(completed))
            return@Column
        }
        val groups = remember(completed) { completed.byConditions() }
        var selected by rememberSaveable { mutableStateOf("") }
        val condition = groups.keys.find { "${it.distance}/${it.face}" == selected } ?: groups.keys.first()
        val matching = groups.getValue(condition)
        var expanded by remember { mutableStateOf(false) }
        fun label(key: Conditions) = "${key.distance} m  ·  ${targetFaceLabel(key.face)}"
        Box {
            if (groups.size == 1) {
                Text(label(condition) + "   ·   " + stringResource(R.string.profile_count, matching.size),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(label(condition))
                    Icon(Icons.Rounded.ExpandMore, stringResource(R.string.choose_scope))
                }
                DropdownMenu(expanded, { expanded = false }) {
                    groups.keys.forEach { key ->
                        DropdownMenuItem(text = { Text(label(key)) }, onClick = {
                            selected = "${key.distance}/${key.face}"
                            expanded = false
                        })
                    }
                }
            }
        }
        var onlyLatest by rememberSaveable(condition) { mutableStateOf(false) }
        if (tab == 1 && matching.size >= 2) {
            PageTabs(listOf(if (matching.size == 2) R.string.map_two else R.string.map_three, R.string.map_latest), if (onlyLatest) 1 else 0) {
                onlyLatest = it == 1
            }
        }
        val recent = matching.take(if (tab != 1) 6 else if (onlyLatest) 1 else 3)
        key(condition, onlyLatest) {
            if (tab == 1) Placement(recent, db) else Rating(recent)
        }
        val date = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
        Heading(stringResource(R.string.sources), Icons.Rounded.History)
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
private fun Rating(rows: List<TrainingSessionEntity>) {
    val recent = rows.take(3).segment() ?: return
    val prior = rows.drop(3).segment()
    SummaryPanel {
        Text(stringResource(R.string.segment_count, minOf(3, rows.size), recent.count),
            style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.points_avg, recent.average), fontSize = 32.sp,
            lineHeight = 38.sp, color = Mint, fontWeight = FontWeight.Bold)
        if (prior == null || rows.size < 6) {
            Text(stringResource(R.string.need_history, 6 - rows.size), style = MaterialTheme.typography.bodyMedium)
        } else {
            val delta = recent.average - prior.average
            val direction = when {
                delta >= 0.005 -> R.string.increased
                delta <= -0.005 -> R.string.decreased
                else -> R.string.no_change
            }
            Surface(shape = RoundedCornerShape(10.dp), color = Color.White.copy(alpha = .12f), contentColor = Color.White) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(when (direction) {
                        R.string.increased -> Icons.AutoMirrored.Rounded.TrendingUp
                        R.string.decreased -> Icons.AutoMirrored.Rounded.TrendingDown
                        else -> Icons.AutoMirrored.Rounded.TrendingFlat
                    }, null, tint = if (delta < -.005) Color(0xffffd4a0) else Mint)
                    Text(stringResource(direction, kotlin.math.abs(delta)), fontWeight = FontWeight.Bold)
                }
            }
            Text(stringResource(R.string.previous_segment, prior.count, prior.average), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (rows.size >= 2) SheetPanel {
        Heading(stringResource(R.string.trend_points), Icons.AutoMirrored.Rounded.ShowChart)
        val sorted = rows.asReversed()
        val format = remember { SimpleDateFormat("MM/dd", Locale.getDefault()) }
        val means = sorted.map { it.totalScore.toFloat() / it.totalArrows }
        val dates = sorted.map { format.format(Date(it.startedAt)) }
        val ink = MaterialTheme.colorScheme.primary
        val grid = MaterialTheme.colorScheme.outlineVariant
        val low = means.min() - .15f
        val range = (means.max() + .15f - low).coerceAtLeast(1f)
        val bottom = (low + means.max() + .15f - range) / 2f
        Row {
            means.forEach { mean ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("%.2f".format(mean), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(95.dp)) {
            for (i in 0..2) {
                val y = i * size.height / 2
                drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            val points = means.mapIndexed { i, mean ->
                Offset(size.width * (i + .5f) / means.size, size.height * (1f - (mean - bottom) / range))
            }
            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(line, ink, style = Stroke(width = 2.5.dp.toPx()))
            line.lineTo(points.last().x, size.height)
            line.lineTo(points.first().x, size.height)
            line.close()
            drawPath(line, Brush.verticalGradient(listOf(ink.copy(alpha = .22f), Color.Transparent)))
            points.forEach {
                drawCircle(ink, 5.dp.toPx(), it)
                drawCircle(Color.White, 2.dp.toPx(), it)
            }
        }
        Row {
            dates.forEach { date ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(date, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Text(stringResource(R.string.rating_help), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Schedule(stats: Habits) {
    SummaryPanel {
        StatStrip(R.string.days_label to stats.days.toString(), R.string.sessions_label to stats.sessions.toString(),
            R.string.entries_label to stats.entries.toString())
        if (stats.sessions > 0) Text(stringResource(R.string.period_summary, stats.entries,
            stats.entries.toDouble() / stats.sessions), style = MaterialTheme.typography.bodySmall)
    }
    SheetPanel {
        Heading(stringResource(R.string.weekly), Icons.Rounded.CalendarMonth)
        val date = java.time.format.DateTimeFormatter.ofPattern("M/d")
        val day = java.time.format.DateTimeFormatter.ofPattern("EEEEE", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
        val palette = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 0..7) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(if (i == 7) stringResource(R.string.weekly_total) else day.format(stats.first.plusDays(i.toLong())),
                    style = MaterialTheme.typography.labelSmall, color = palette.onSurfaceVariant)
            }
        }
        for (week in 0..3) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically) {
            for (i in 0..6) {
                val index = week * 7 + i
                val current = stats.first.plusDays(index.toLong())
                val count = stats.daily[index]
                val desc = stringResource(R.string.daily_count, date.format(current), count)
                Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                    .background(if (count == 0) palette.surface else palette.primary)
                    .heightIn(min = 33.dp).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
                    Text(current.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium,
                        color = if (count == 0) palette.onSurfaceVariant else palette.onPrimary)
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(stats.weekly[week].toString(), color = palette.primary, fontWeight = FontWeight.Bold)
            }
        }
        Text(date.format(stats.first) + " – " + date.format(stats.first.plusDays(27)) + "   " +
            stringResource(R.string.calendar_hint), style = MaterialTheme.typography.bodySmall)
    }
    if (stats.sessions > 0) SheetPanel {
        Heading(stringResource(R.string.time_slots), Icons.Rounded.Schedule)
        stats.periods.forEachIndexed { i, n ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("%02d:00–%02d:59".format(i * 6, i * 6 + 5), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { n.toFloat() / stats.periods.max().coerceAtLeast(1) },
                    modifier = Modifier.weight(1.4f).height(10.dp).clip(RoundedCornerShape(5.dp)),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant)
                Text("  $n", fontWeight = FontWeight.Bold)
            }
        }
    }
    Text(stringResource(R.string.habits_help), style = MaterialTheme.typography.bodySmall)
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
    SheetPanel {
        Heading(stringResource(R.string.segment_count, recent.size, data.size), Icons.Rounded.GpsFixed)
        DigitalTargetCard(markers = markers, selectedShotId = null, targetFaceCode = face,
            modifier = Modifier.fillMaxWidth().height(264.dp).clip(RoundedCornerShape(14.dp)))
    }
    if (xy.size >= 2) {
        val spread = remember(xy) {
            val x = xy.map { it.first }.average()
            val y = xy.map { it.second }.average()
            xy.map { hypot(it.first - x, it.second - y) }.average()
        }
        SummaryPanel {
            Text(stringResource(R.string.spread_distance, spread), style = MaterialTheme.typography.titleLarge,
                color = Mint, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.spread_help), style = MaterialTheme.typography.bodySmall)
        }
    } else Text(stringResource(R.string.need_points))
}
