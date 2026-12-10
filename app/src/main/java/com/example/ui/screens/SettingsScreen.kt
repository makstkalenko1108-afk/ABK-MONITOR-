package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.ui.RadarUiState
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatUavAmber
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    uiState: RadarUiState,
    onUpdateTitle: (String) -> Unit,
    onUpdateRefreshInterval: (Int) -> Unit,
    onUpdateRetentionMinutes: (Int) -> Unit,
    onUpdateVibrateWatchlist: (Boolean) -> Unit,
    onUpdateDemoMode: (Boolean) -> Unit,
    onExportChannelsJson: suspend () -> String,
    onImportChannelsJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    var titleDraft by remember(settings.radarTitle) { mutableStateOf(settings.radarTitle) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Конфигурация радара", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text(
            text = "Автономная работа без серверов и обновлений",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        // 1. Commercial / Branding Card
        SettingsCard(title = "Брендинг и презентация") {
            OutlinedTextField(
                value = titleDraft,
                onValueChange = { titleDraft = it },
                label = { Text("Название радара на HUD") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("radar_title_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onUpdateTitle(titleDraft) },
                colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                modifier = Modifier.testTag("save_title_button")
            ) {
                Text("Сохранить название")
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Демо-режим (симуляция целей)",
                        style = MaterialTheme.typography.titleSmall,
                        color = ThreatUavAmber
                    )
                    Text(
                        text = "Генерирует учебную обстановку для показа работы радара при чистом небе",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = settings.isDemoMode,
                    onCheckedChange = onUpdateDemoMode,
                    modifier = Modifier.testTag("demo_mode_switch")
                )
            }
        }

        // 2. Refresh & Retention
        SettingsCard(title = "Опрос Telegram и время жизни целей") {
            Text("Интервал автообновления", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            val intervals = listOf(15 to "15с", 30 to "30с", 60 to "60с", 120 to "2м", 0 to "Вручную")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                intervals.forEach { (sec, label) ->
                    FilterChip(
                        selected = settings.refreshIntervalSeconds == sec,
                        onClick = { onUpdateRefreshInterval(sec) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Удерживать цели на карте", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            val retentions = listOf(15 to "15 мин", 35 to "35 мин", 60 to "60 мин")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                retentions.forEach { (min, label) ->
                    FilterChip(
                        selected = settings.targetRetentionMinutes == min,
                        onClick = { onUpdateRetentionMinutes(min) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Вибрация при угрозе избранному", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text("Сигнал при появлении цели в отмеченных городах/областях", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Switch(
                    checked = settings.vibrateOnWatchlistThreat,
                    onCheckedChange = onUpdateVibrateWatchlist,
                    modifier = Modifier.testTag("vibrate_watchlist_switch")
                )
            }
        }

        // 3. Autonomous JSON Channel Backup/Import
        SettingsCard(title = "Резервная копия и импорт каналов") {
            Text(
                text = "Переносите базу Telegram-каналов между устройствами в формате JSON — обновления приложения не требуются.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val exported = onExportChannelsJson()
                            clipboard.setText(AnnotatedString(exported))
                            showExportDialog = exported
                        }
                    },
                    border = BorderStroke(1.dp, RadarCyan),
                    modifier = Modifier.testTag("export_channels_button")
                ) {
                    Text("Экспорт JSON", color = RadarCyan)
                }
                OutlinedButton(
                    onClick = { showImportDialog = true },
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier.testTag("import_channels_button")
                ) {
                    Text("Импорт JSON", color = TextPrimary)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = RadarSurfaceElevated,
            titleContentColor = TextPrimary,
            title = { Text("Импорт списка каналов (JSON)") },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    label = { Text("Вставьте JSON") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportChannelsJson(jsonInput)
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg)
                ) {
                    Text("Импортировать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Отмена", color = TextSecondary)
                }
            }
        )
    }

    if (showExportDialog != null) {
        AlertDialog(
            onDismissRequest = { showExportDialog = null },
            containerColor = RadarSurfaceElevated,
            titleContentColor = TextPrimary,
            title = { Text("JSON скопирован в буфер") },
            text = {
                Text(
                    text = showExportDialog!!.take(600) + if (showExportDialog!!.length > 600) "\n..." else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = null }) {
                    Text("Готово", color = RadarCyan)
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RadarCyan)
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
