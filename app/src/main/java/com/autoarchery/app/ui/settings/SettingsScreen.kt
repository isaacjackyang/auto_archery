package com.autoarchery.app.ui.settings

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autoarchery.app.R

@Composable
fun SettingsRoute(
    history: () -> Unit,
    profile: (String) -> Unit,
    detail: (String) -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val localeTag = androidx.compose.ui.platform.LocalConfiguration.current.locales.toLanguageTags()
    androidx.compose.runtime.LaunchedEffect(localeTag) { viewModel.refreshLanguage() }

    SettingsScreen(
        history = history, profile = profile, detail = detail,
        onDraftNotes = viewModel::updateDraftNotes,
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onSelectLanguage = viewModel::selectLanguage,
        onToggleTtsFollowDisplayLanguage = viewModel::toggleTtsFollowDisplayLanguage,
        onEdit = viewModel::edit,
        onToggle = viewModel::toggle,
        onSetDefaultAthlete = viewModel::setDefaultAthlete,
        onOpenAddAthleteDialog = viewModel::openAddAthleteDialog,
        onDismissAddAthleteDialog = viewModel::dismissAddAthleteDialog,
        onDraftAthleteNameChanged = viewModel::updateDraftAthleteName,
        onSaveAthlete = viewModel::saveAthlete,
    )
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SettingsScreen(
    history: () -> Unit,
    profile: (String) -> Unit,
    detail: (String) -> Unit,
    uiState: SettingsUiState,
    onNavigateBack: () -> Unit,
    onSelectLanguage: (LanguageOptionUi) -> Unit,
    onToggleTtsFollowDisplayLanguage: (Boolean) -> Unit,
    onEdit: (AthleteItemUi) -> Unit,
    onToggle: (AthleteItemUi) -> Unit,
    onSetDefaultAthlete: (String) -> Unit,
    onOpenAddAthleteDialog: () -> Unit,
    onDismissAddAthleteDialog: () -> Unit,
    onDraftAthleteNameChanged: (String) -> Unit,
    onSaveAthlete: () -> Unit,
    onDraftNotes: (String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                actions = {
                    TextButton(onClick=history) { Text(stringResource(R.string.all_records)) }
                    TextButton(onClick = onNavigateBack) {
                        Text(stringResource(R.string.close))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(stringResource(R.string.settings_intro), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (uiState.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.select_athlete), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.default_athlete, uiState.defaultAthleteName.ifBlank { "-" }))
                        uiState.athletes.forEach { athlete ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(athlete.name, fontWeight = FontWeight.SemiBold)
                                    if (athlete.isDefault) Text(stringResource(R.string.athlete_default_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FilterChip(
                                    selected = athlete.isDefault,
                                    onClick = { onSetDefaultAthlete(athlete.id) },
                                    enabled = !uiState.isLoading && athlete.status == "ACTIVE",
                                    label = {
                                        Text(
                                            if (athlete.isDefault) {
                                                stringResource(R.string.default_badge)
                                            } else {
                                                stringResource(R.string.set_default)
                                            },
                                        )
                                    },
                                )
                            }
                            androidx.compose.foundation.layout.FlowRow {
                                TextButton(onClick = { profile(athlete.id) }) { Text(stringResource(R.string.profile)) }
                                TextButton(onClick = { onEdit(athlete) }) { Text(stringResource(R.string.edit_name)) }
                                if (!athlete.isDefault) TextButton(onClick = { onToggle(athlete) }) {
                                    Text(stringResource(if (athlete.status == "ACTIVE") R.string.disable_athlete else R.string.enable_athlete))
                                }
                            }
                        }
                        OutlinedButton(onClick = onOpenAddAthleteDialog, enabled = !uiState.isLoading, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.add_athlete))
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.language), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        uiState.languages.forEach { option ->
                            Row(
                                modifier = Modifier.fillMaxWidth().selectable(
                                    selected = uiState.selectedLanguage == option,
                                    enabled = !uiState.isLoading, role = Role.RadioButton,
                                    onClick = { onSelectLanguage(option) },
                                ).padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = uiState.selectedLanguage == option,
                                    onClick = null,
                                    enabled = !uiState.isLoading,
                                )
                                Text(stringResource(option.labelRes))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val context = androidx.compose.ui.platform.LocalContext.current
                            val prefs = context.getSharedPreferences("speech",0)
                            val enabled = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(prefs.getBoolean("enabled",true)) }
                            Text(stringResource(R.string.voice_enabled), modifier = Modifier.weight(1f))
                            Switch(checked = enabled.value, onCheckedChange = {
                                enabled.value = it
                                prefs.edit().putBoolean("enabled",it).apply()
                                if (!it) (context.applicationContext as com.autoarchery.app.AutoArcheryApplication).appContainer.speechCoordinator.stop()
                            })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.tts_follow_display_language), modifier = Modifier.weight(1f).padding(end = 16.dp))
                            Switch(
                                checked = uiState.ttsFollowDisplayLanguage,
                                onCheckedChange = onToggleTtsFollowDisplayLanguage,
                                enabled = !uiState.isLoading,
                            )
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.training_records), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        if (uiState.recentSessions.isEmpty() && !uiState.isLoading) {
                            Text(stringResource(R.string.no_training_records))
                        } else {
                            uiState.recentSessions.forEach { session ->
                                Column(Modifier.fillMaxWidth().clickable { detail(session.id) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(session.title, fontWeight = FontWeight.SemiBold)
                                    Text(session.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(session.scoreSummary, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            uiState.errorMessage?.let { errorMessage ->
                item {
                    Text(
                        text = errorMessage,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (uiState.isAddAthleteDialogVisible) {
        AlertDialog(
            onDismissRequest = onDismissAddAthleteDialog,
            title = { Text(stringResource(if (uiState.editingId == null) R.string.add_athlete else R.string.edit_name)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = uiState.draftAthleteName,
                    onValueChange = onDraftAthleteNameChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.athlete_name_label)) },
                    singleLine = true,
                    enabled = !uiState.isLoading,
                    isError = uiState.errorMessage != null,
                    supportingText = { uiState.errorMessage?.let { Text(it) } },
                )
                OutlinedTextField(
                    value = uiState.draftNotes,
                    onValueChange = onDraftNotes,
                    label = { Text(stringResource(R.string.profile_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                    enabled = !uiState.isLoading,
                )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onSaveAthlete,
                    enabled = uiState.draftAthleteName.isNotBlank() && !uiState.isLoading,
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAddAthleteDialog) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
