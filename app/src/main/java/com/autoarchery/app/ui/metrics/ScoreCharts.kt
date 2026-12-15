package com.autoarchery.app.ui.metrics

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.autoarchery.app.R
import com.autoarchery.app.data.repository.SessionDetailBundle
import kotlinx.coroutines.*
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScoreCharts(snapshot: SessionDetailBundle) {
    val ends = snapshot.ends.filter { it.detectedArrowCount>0 }
    val data = snapshot.arrowsByEnd.values.flatten().filter { it.resultStatus in listOf("CONFIRMED","CORRECTED") }
    var chart by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val distribution = chart == 1
    val rows = if (distribution) {
        val counts = data.groupingBy { it.correctedScoreValue ?: it.scoreValue }.eachCount().toSortedMap(reverseOrder())
        counts.map { (score,n) -> Triple(score.toString(), n, data.size) }
    } else ends.map { Triple("#"+it.endIndex,it.subtotalScore,it.detectedArrowCount*10) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                FilterChip(chart == 0, {chart=0}, label={Text(stringResource(R.string.trend))})
                FilterChip(distribution, {chart=1}, label={Text(stringResource(R.string.score_distribution))})
                FilterChip(chart == 2, {chart=2}, label={Text(stringResource(R.string.history_map))})
            }
            if (rows.isEmpty()) Text(stringResource(R.string.no_results))
            else if (chart == 2) {
                val face = snapshot.session.targetFaceCode
                val end = ends.getOrNull(selected-1)
                val markers = remember(data, end) {
                    data.filter { end == null || it.endId == end.id }.map {
                        com.autoarchery.app.ui.model.ShotMarkerUi(it.id,
                            com.autoarchery.app.domain.mmToNormalized(it.correctedXMm ?: it.xMm, face),
                            com.autoarchery.app.domain.mmToNormalized(it.correctedYMm ?: it.yMm, face),
                            com.autoarchery.app.ui.model.ShotStatus.Confirmed)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment=Alignment.CenterVertically) {
                    TextButton(enabled=selected>0,onClick={selected--}) { Text("‹",style=MaterialTheme.typography.headlineSmall) }
                    Text(if (end==null) stringResource(R.string.summary_all) else stringResource(R.string.new_round,end.endIndex))
                    TextButton(enabled=selected<ends.size,onClick={selected++}) { Text("›",style=MaterialTheme.typography.headlineSmall) }
                }
                com.autoarchery.app.ui.live.DigitalTargetCard(markers = markers,selectedShotId = null,
                    targetFaceCode = face,modifier = Modifier.fillMaxWidth().height(245.dp))
            } else LazyColumn(Modifier.fillMaxWidth().heightIn(max=280.dp)) {
                items(rows) { (label,n,max) ->
                    Row(Modifier.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(label, Modifier.width(54.dp))
                        LinearProgressIndicator(progress={ n.toFloat()/max },modifier=Modifier.weight(1f),
                            color=MaterialTheme.colorScheme.primary)
                        Text("  $n / $max",style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text(stringResource(R.string.charts_help),style=MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportActions(snapshot:SessionDetailBundle) {
    val context=LocalContext.current
    val zh=androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language=="zh"
    val scope=rememberCoroutineScope()
    var message by rememberSaveable {mutableIntStateOf(0)}
    var busy by remember {mutableStateOf(false)}
    fun save(format:ExportFormat,uri:Uri?) {
        if (uri==null) return
        busy=true
        message=0
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use {
                        SessionReport(snapshot,zh).write(format,it)
                    }
                }
                message=R.string.saved_report
            } catch (e:CancellationException) { throw e }
            catch (e:Exception) { message=R.string.failed_report }
            finally { busy=false }
        }
    }
    val enabled = snapshot.session.totalArrows > 0
    Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.save_report),style=MaterialTheme.typography.titleMedium)
        Text(stringResource(if(enabled) R.string.export_help else R.string.export_none))
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            ExportFormat.entries.forEach { format ->
                key(format) {
                    val picker=rememberLauncherForActivityResult(CreateDocument(format.mime)) { save(format,it) }
                    OutlinedButton(onClick={ picker.launch("AutoArchery-${snapshot.session.startedAt}.${format.ext}") },
                        enabled=enabled && !busy) { Text(format.name) }
                }
            }
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message!=0) Text(stringResource(message))
    }
}

@Composable
fun NoteEditor(snapshot:SessionDetailBundle, submit:(String?,String?,String)->Unit) {
    var message by rememberSaveable {mutableStateOf("")}
    var selected by rememberSaveable {mutableIntStateOf(0)}
    var expanded by remember {mutableStateOf(false)}
    val labels=mutableListOf(Triple<String?,String?,String>(null,null,stringResource(R.string.note_scope)))
    snapshot.ends.forEach { end ->
        val rows=snapshot.arrowsByEnd[end.id].orEmpty()
        if(rows.isNotEmpty()) {
            val name=stringResource(R.string.new_round,end.endIndex)
            labels.add(Triple(end.id,null,name))
            rows.forEach { labels.add(Triple(end.id,it.id,name+" / "+stringResource(R.string.arrow_number,it.arrowIndex))) }
        }
    }
    val item=labels.getOrNull(selected) ?: labels.first()
    Box {
        TextButton(onClick={expanded=true}) { Text(item.third+"  ▾") }
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
            labels.forEachIndexed { i,entry ->
                DropdownMenuItem(text={ Text(entry.third) }, onClick={ selected=i;expanded=false })
            }
        }
    }
    OutlinedTextField(message,{message=it},label={Text(stringResource(R.string.new_note))},modifier=Modifier.fillMaxWidth())
    Button(enabled=message.isNotBlank(),onClick={submit(item.first,item.second,message);message=""}) {
        Text(stringResource(R.string.save))
    }
}
