package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import com.example.data.model.AlertSettings
import com.example.data.model.AlertSoundProfile
import com.example.ui.RadarUiState
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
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
    onUpdateAlertSettings: ((AlertSettings) -> AlertSettings) -> Unit,
    onTestAudioAlert: () -> Unit,
    onTestNotification: () -> Unit,
    onExportChannelsJson: suspend () -> String,
    onImportChannelsJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val alerts = settings.alerts
    val context = LocalContext.current
    var titleDraft by remember(settings.radarTitle) { mutableStateOf(settings.radarTitle) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf<String?>(null) }
    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            onUpdateAlertSettings { it.copy(notificationsEnabled = true) }
        }
    }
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

        // 3. Audio Alerts & Notification Triggers
        SettingsCard(title = "Звуковые оповещения и уведомления") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                Surface(
                    color = ThreatBallisticRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Требуется разрешение Android на показ уведомлений о новых целях",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            colors = ButtonDefaults.buttonColors(containerColor = ThreatBallisticRed, contentColor = TextPrimary),
                            modifier = Modifier.testTag("request_notif_permission_button")
                        ) {
                            Text("Разрешить")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            AlertSwitchRow(
                title = "Системные push-уведомления",
                subtitle = if (hasNotifPermission) "При обнаружении новых целей и отбоях" else "Ожидает разрешения Android",
                checked = alerts.notificationsEnabled,
                testTag = "notifications_enabled_switch"
            ) { checked ->
                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onUpdateAlertSettings { it.copy(notificationsEnabled = checked) }
            }

            Spacer(modifier = Modifier.height(8.dp))
            AlertSwitchRow(
                title = "Звуковой сигнал тревоги",
                subtitle = "Воспроизводить звуковой профиль при появлении новой угрозы",
                checked = alerts.soundAlertsEnabled,
                testTag = "sound_alerts_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(soundAlertsEnabled = checked) }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Звуковой профиль", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AlertSoundProfile.entries.forEach { profile ->
                    FilterChip(
                        selected = alerts.soundProfile == profile,
                        onClick = { onUpdateAlertSettings { it.copy(soundProfile = profile) } },
                        label = { Text(profile.labelRu, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("sound_profile_${profile.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Громкость сигнала", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text("${alerts.alertVolumePercent}%", style = MaterialTheme.typography.labelLarge, color = RadarCyan)
            }
            Slider(
                value = alerts.alertVolumePercent.toFloat(),
                onValueChange = { vol ->
                    onUpdateAlertSettings { it.copy(alertVolumePercent = vol.toInt()) }
                },
                valueRange = 20f..100f,
                steps = 7,
                colors = SliderDefaults.colors(
                    thumbColor = RadarCyan,
                    activeTrackColor = RadarCyan,
                    inactiveTrackColor = RadarBorderSubtle
                ),
                modifier = Modifier.testTag("alert_volume_slider")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onTestAudioAlert,
                    border = BorderStroke(1.dp, RadarCyan),
                    modifier = Modifier.testTag("test_audio_button")
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Тест звука", color = RadarCyan)
                }
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onTestNotification()
                        }
                    },
                    border = BorderStroke(1.dp, RadarGreen),
                    modifier = Modifier.testTag("test_notification_button")
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = RadarGreen, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Тест пуша", color = RadarGreen)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Триггеры срабатывания", style = MaterialTheme.typography.titleSmall, color = RadarCyan)
            Spacer(modifier = Modifier.height(6.dp))

            AlertSwitchRow(
                title = "Баллистика, ракеты и авиация",
                subtitle = "Экстренные высокоскоростные угрозы",
                checked = alerts.notifyOnBallisticAndMissiles,
                testTag = "trigger_ballistic_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(notifyOnBallisticAndMissiles = checked) }
            }
            AlertSwitchRow(
                title = "БпЛА, КАБ и разведдроны",
                subtitle = "Новые ударные дроны и авиабомбы в секторах",
                checked = alerts.notifyOnUavAndCab,
                testTag = "trigger_uav_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(notifyOnUavAndCab = checked) }
            }
            AlertSwitchRow(
                title = "Уведомлять об отбое тревоги",
                subtitle = "Оповещение при переходе активного региона в статус «Чисто»",
                checked = alerts.notifyOnAllClear,
                testTag = "trigger_all_clear_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(notifyOnAllClear = checked) }
            }
            AlertSwitchRow(
                title = "Только избранные города и области",
                subtitle = "Игнорировать цели вне вашего списка наблюдения",
                checked = alerts.notifyScopeWatchlistOnly,
                testTag = "trigger_watchlist_only_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(notifyScopeWatchlistOnly = checked) }
            }
            AlertSwitchRow(
                title = "Учитывать беззвучный режим",
                subtitle = "Не воспроизводить звук, если телефон на беззвучном",
                checked = alerts.respectSilentMode,
                testTag = "trigger_respect_silent_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(respectSilentMode = checked) }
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
private fun AlertSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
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
