package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.alerts.AlertMessageParser
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.model.ActiveRegionAlertRecord
import com.example.data.model.AirAlertConfigHistoryEntry
import com.example.data.model.AirAlertSystemConfig
import com.example.data.model.AlertAudioDiagnosticLog
import com.example.data.model.AlertChannelConfig
import com.example.data.model.AlertHistoryEntry
import com.example.data.model.AlertRegionKind
import com.example.data.model.AlertReviewItem
import com.example.data.model.AlertReviewStatus
import com.example.data.model.AlertSyncHealth
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.formatDurationClock
import com.example.ui.util.formatTimeHms
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AdminAlertsPanel(
    config: AirAlertSystemConfig,
    alerts: Map<String, ActiveRegionAlertRecord>,
    history: List<AlertHistoryEntry>,
    configHistory: List<AirAlertConfigHistoryEntry>,
    reviewQueue: List<AlertReviewItem>,
    unmatchedRegions: List<String>,
    syncHealth: AlertSyncHealth,
    audioDiagnostics: List<AlertAudioDiagnosticLog>,
    onSyncNow: () -> Unit,
    onManualSetAlert: (String, AlertRegionKind, String, String, String?, Boolean) -> Unit,
    onUpdateConfig: (AirAlertSystemConfig, String) -> Unit,
    onRollbackConfig: (AirAlertConfigHistoryEntry) -> Unit,
    onAddAlias: (String, String) -> Unit,
    onResolveReviewItem: (String, AlertReviewStatus) -> Unit,
    onTestAlertStartSound: () -> Unit,
    onTestAlertClearSound: () -> Unit,
    onExportCsvFile: () -> File?
) {
    val context = LocalContext.current
    val analytics = remember(history) { AlertMessageParser.computeAlertAnalytics(history) }

    var newChannelUsername by remember { mutableStateOf("") }
    var newChannelTitle by remember { mutableStateOf("") }
    var newChannelPriority by remember { mutableStateOf("80") }

    var newAliasWord by remember { mutableStateOf("") }
    var newAliasTargetId by remember { mutableStateOf("kyiv_city") }

    var startTemplatesDraft by remember(config.startTemplates) {
        mutableStateOf(config.startTemplates.joinToString("\n"))
    }
    var clearTemplatesDraft by remember(config.clearTemplates) {
        mutableStateOf(config.clearTemplates.joinToString("\n"))
    }
    var fillOpacityDraft by remember(config.fillOpacity) { mutableFloatStateOf(config.fillOpacity) }
    var staleSecDraft by remember(config.staleThresholdSeconds) { mutableIntStateOf(config.staleThresholdSeconds) }
    var overdueMinDraft by remember(config.overdueAlertMinutes) { mutableIntStateOf(config.overdueAlertMinutes) }
    var alertSoundUrlDraft by remember(config.alertSoundUrl) { mutableStateOf(config.alertSoundUrl) }
    var clearSoundUrlDraft by remember(config.clearSoundUrl) { mutableStateOf(config.clearSoundUrl) }

    val colorPresets = remember {
        listOf("#E11D48" to "Червоний", "#DC2626" to "Алий", "#EA580C" to "Оранж.", "#BE123C" to "Рубін")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_alerts_panel"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Sync Health & Latency Card
        item {
            AlertAdminCard("Синхронізація та затримка", Icons.Default.NotificationsActive) {
                val healthColor = if (syncHealth.isStale) ThreatUavAmber else RadarGreen
                Text(
                    text = if (syncHealth.isStale) "Немає зв'язку з джерелом тривог" else "Синхронізація активна",
                    style = MaterialTheme.typography.labelLarge,
                    color = healthColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Активних областей: ${syncHealth.activeOblastsCount} • районів: ${syncHealth.activeRaionsCount} • прострочено: ${syncHealth.overdueAlertsCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
                val measSec = String.format(Locale.US, "%.1f", syncHealth.measuredLatencyMs / 1000.0)
                val expSec = String.format(Locale.US, "%.1f", syncHealth.expectedLatencyMs / 1000.0)
                Text(
                    text = "Затримка: $measSec с (очікувано ≤ $expSec с) • Джерело: ${syncHealth.sourceLabel}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextSecondary
                )
                if (syncHealth.lastUpdateMillis > 0L) {
                    Text(
                        text = "Останнє оновлення: ${formatTimeHms(syncHealth.lastUpdateMillis)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = RadarCyan
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSyncNow,
                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_alerts_sync_now_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Оновити тривоги", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onTestAlertStartSound,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) { Text("Тест: Тривога", color = ThreatBallisticRed) }
                    OutlinedButton(
                        onClick = onTestAlertClearSound,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) { Text("Тест: Відбій", color = RadarGreen) }
                }
            }
        }

        // 2. Manual Override Controls (Kyiv city strictly separate from Kyiv oblast!)
        item {
            AlertAdminCard("Ручне керування тривогою (м. Київ ≠ область)") {
                val quickRegions = remember {
                    listOf(
                        Triple("kyiv_city", AlertRegionKind.CITY, "м. Київ"),
                        Triple("kyiv_oblast", AlertRegionKind.OBLAST, "Київська область"),
                        Triple("r_kyiv_bucha", AlertRegionKind.RAION, "Бучанський район"),
                        Triple("r_kyiv_brovary", AlertRegionKind.RAION, "Броварський район"),
                        Triple("r_kyiv_boryspil", AlertRegionKind.RAION, "Бориспільський район"),
                        Triple("kharkiv", AlertRegionKind.OBLAST, "Харківська область")
                    )
                }
                quickRegions.forEach { (key, kind, label) ->
                    val rec = alerts[key]
                    val isActive = rec?.active == true
                    val oblastId = if (kind == AlertRegionKind.RAION) "kyiv_oblast" else key
                    val raionId = if (kind == AlertRegionKind.RAION) key else null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodySmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (isActive) "ТРИВОГА • ${rec?.sourceChannel.orEmpty()}" else "Чисто",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) ThreatBallisticRed else RadarGreen
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { onManualSetAlert(key, kind, label, oblastId, raionId, true) },
                                border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_manual_start_$key")
                            ) { Text("Трив.", color = ThreatBallisticRed, style = MaterialTheme.typography.labelSmall) }
                            OutlinedButton(
                                onClick = { onManualSetAlert(key, kind, label, oblastId, raionId, false) },
                                border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_manual_clear_$key")
                            ) { Text("Відбій", color = RadarGreen, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }

        // 3. Telegram Alert Channels & Priorities
        item {
            AlertAdminCard("Telegram-канали тривог та пріоритет") {
                config.channels.sortedByDescending { it.priority }.forEach { ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("@${ch.username} • ${ch.title}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text("Пріоритет: ${ch.priority}", style = MaterialTheme.typography.labelSmall, color = RadarCyan)
                        }
                        Switch(
                            checked = ch.enabled,
                            onCheckedChange = { enabled ->
                                val next = config.channels.map { if (it.username == ch.username) it.copy(enabled = enabled) else it }
                                onUpdateConfig(config.copy(channels = next), "Канал @${ch.username}: ${if (enabled) "увімк." else "вимк."}")
                            }
                        )
                        IconButton(
                            onClick = {
                                val next = config.channels.filterNot { it.username == ch.username }
                                onUpdateConfig(config.copy(channels = next), "Видалено канал тривог @${ch.username}")
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Видалити канал", tint = ThreatBallisticRed)
                        }
                    }
                }
                HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = newChannelUsername,
                        onValueChange = { newChannelUsername = it.removePrefix("@").trim() },
                        label = { Text("@username") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newChannelPriority,
                        onValueChange = { newChannelPriority = it.filter(Char::isDigit).take(3) },
                        label = { Text("Пріор.") },
                        singleLine = true,
                        modifier = Modifier.width(78.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = newChannelTitle,
                    onValueChange = { newChannelTitle = it },
                    label = { Text("Назва каналу") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        val u = newChannelUsername.trim()
                        if (u.isNotEmpty()) {
                            val pr = newChannelPriority.toIntOrNull()?.coerceIn(1, 999) ?: 50
                            val t = newChannelTitle.trim().ifBlank { u }
                            val updated = config.channels.filterNot { it.username.equals(u, ignoreCase = true) } +
                                AlertChannelConfig(u, t, pr, enabled = true)
                            onUpdateConfig(config.copy(channels = updated), "Додано канал тривог @$u (пріоритет $pr)")
                            newChannelUsername = ""
                            newChannelTitle = ""
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_alerts_add_channel_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Додати канал")
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Серверні токени Telegram зберігаються виключно на бекенді — клієнтський APK не містить жодних токенів.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        // 4. Region Aliases & Unmatched Queue
        item {
            AlertAdminCard("Відповідність назв регіонів (${config.regionAliases.size})") {
                if (unmatchedRegions.isNotEmpty()) {
                    Text(
                        text = "Нерозпізнані назви (натисніть щоб підставити):",
                        style = MaterialTheme.typography.labelSmall,
                        color = ThreatUavAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        unmatchedRegions.forEach { raw ->
                            FilterChip(
                                selected = newAliasWord == raw,
                                onClick = { newAliasWord = raw },
                                label = { Text(raw, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                OutlinedTextField(
                    value = newAliasWord,
                    onValueChange = { newAliasWord = it },
                    label = { Text("Фраза з повідомлення") },
                    placeholder = { Text("Напр.: бучанщина") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = newAliasTargetId,
                    onValueChange = { newAliasTargetId = it.trim() },
                    label = { Text("ID регіону (kyiv_city, kyiv_oblast, r_kyiv_...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        if (newAliasWord.isNotBlank() && newAliasTargetId.isNotBlank()) {
                            onAddAlias(newAliasWord, newAliasTargetId)
                            newAliasWord = ""
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text("Зберегти відповідність") }
            }
        }

        // 5. Color, Opacity, Thresholds & Sound URLs
        item {
            AlertAdminCard("Вигляд заливки, пороги та власні звуки") {
                Text("Колір тривоги на мапі", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    colorPresets.forEach { (hex, label) ->
                        FilterChip(
                            selected = config.fillColorHex.equals(hex, ignoreCase = true),
                            onClick = {
                                onUpdateConfig(config.copy(fillColorHex = hex), "Колір тривоги: $label ($hex)")
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Прозорість заливки: ${(fillOpacityDraft * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary
                )
                Slider(
                    value = fillOpacityDraft,
                    onValueChange = { fillOpacityDraft = it },
                    valueRange = 0.08f..0.60f
                )
                Text(
                    text = "Поріг «Немає зв'язку» (штриховка): $staleSecDraft с",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary
                )
                Slider(
                    value = staleSecDraft.toFloat(),
                    onValueChange = { staleSecDraft = it.roundToInt() },
                    valueRange = 60f..900f
                )
                Text(
                    text = "Позначка «Можливо, пропущено відбій»: $overdueMinDraft хв",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary
                )
                Slider(
                    value = overdueMinDraft.toFloat(),
                    onValueChange = { overdueMinDraft = it.roundToInt() },
                    valueRange = 60f..720f
                )
                OutlinedTextField(
                    value = alertSoundUrlDraft,
                    onValueChange = { alertSoundUrlDraft = it },
                    label = { Text("HTTPS URL звуку «Тривога» (опц.)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = clearSoundUrlDraft,
                    onValueChange = { clearSoundUrlDraft = it },
                    label = { Text("HTTPS URL звуку «Відбій» (опц.)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onUpdateConfig(
                            config.copy(
                                fillOpacity = fillOpacityDraft,
                                staleThresholdSeconds = staleSecDraft,
                                overdueAlertMinutes = overdueMinDraft,
                                alertSoundUrl = alertSoundUrlDraft.trim(),
                                clearSoundUrl = clearSoundUrlDraft.trim()
                            ),
                            "Оновлено заливку ${(fillOpacityDraft * 100).roundToInt()}%, пороги ${staleSecDraft}с / ${overdueMinDraft}хв"
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) { Text("Зберегти параметри тривог") }
            }
        }

        // 6. Editable Start / Clear Templates
        item {
            AlertAdminCard("Шаблони початку та відбою тривоги") {
                OutlinedTextField(
                    value = startTemplatesDraft,
                    onValueChange = { startTemplatesDraft = it },
                    label = { Text("Початок тривоги (по одному на рядок)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = clearTemplatesDraft,
                    onValueChange = { clearTemplatesDraft = it },
                    label = { Text("Відбій тривоги (по одному на рядок)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val sList = startTemplatesDraft.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        val cList = clearTemplatesDraft.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        if (sList.isNotEmpty() && cList.isNotEmpty()) {
                            onUpdateConfig(
                                config.copy(startTemplates = sList, clearTemplates = cList),
                                "Оновлено шаблони (${sList.size} старт / ${cList.size} відбій)"
                            )
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text("Зберегти шаблони") }
            }
        }

        // 7. Ambiguous Review Queue
        val pendingReview = reviewQueue.filter { it.status == AlertReviewStatus.PENDING }
        if (pendingReview.isNotEmpty()) {
            item {
                Text(
                    text = "Черга перевірки тривог (${pendingReview.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = ThreatUavAmber,
                    fontWeight = FontWeight.Bold
                )
            }
            items(pendingReview, key = { it.id }) { item ->
                Surface(
                    color = RadarSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("@${item.channelUsername} • ${item.reason}", style = MaterialTheme.typography.labelMedium, color = ThreatUavAmber, fontWeight = FontWeight.Bold)
                        Text(item.rawText, style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onResolveReviewItem(item.id, AlertReviewStatus.APPROVED_START) }) {
                                Text("Тривога", color = ThreatBallisticRed, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(onClick = { onResolveReviewItem(item.id, AlertReviewStatus.APPROVED_CLEAR) }) {
                                Text("Відбій", color = RadarGreen, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(onClick = { onResolveReviewItem(item.id, AlertReviewStatus.DISMISSED) }) {
                                Text("Ігнор", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // 8. History, Daily/Weekly Analytics & CSV Export
        item {
            AlertAdminCard("Історія тривог, аналітика та CSV") {
                Text(
                    text = "Сьогодні: ${analytics.todayCount} • За 7 днів: ${analytics.weekCount} • Усього записів: ${history.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = RadarCyan
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    analytics.dailyCounts.forEach { (day, cnt) ->
                        Surface(
                            color = RadarSurfaceHighlight,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RadarBorderSubtle)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(day, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text("$cnt", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily), color = TextPrimary)
                            }
                        }
                    }
                }
                if (analytics.longestAlerts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Найдовші тривоги:", style = MaterialTheme.typography.labelSmall, color = TextSecondary, fontWeight = FontWeight.Bold)
                    analytics.longestAlerts.take(5).forEach { e ->
                        val dur = formatDurationClock(e.durationMillis)
                        val manual = if (e.manualOverride) " (вручну)" else ""
                        Text(
                            text = "• ${e.regionName}: $dur — ${e.sourceChannel}$manual",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val file = onExportCsvFile()
                        if (file != null) {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "Експорт історії тривог (CSV)"))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RadarGreen, contentColor = RadarDeepBg),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_alerts_export_csv_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Експорт CSV", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 9. Audio Diagnostics Log
        if (audioDiagnostics.isNotEmpty()) {
            item {
                AlertAdminCard("Журнал аудіо-діагностики") {
                    audioDiagnostics.take(10).forEach { log ->
                        val col = when (log.level) {
                            "ERROR" -> ThreatBallisticRed
                            "WARN" -> ThreatUavAmber
                            else -> RadarGreen
                        }
                        Text(
                            text = "${formatTimeHms(log.timestampMillis)} [${log.formatUsed}] ${log.event}: ${log.message}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = col,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 10. Config Change History & 1-Tap Rollback
        if (configHistory.isNotEmpty()) {
            item {
                AlertAdminCard("Історія змін та відкат") {
                    configHistory.take(8).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("v${entry.version} • ${entry.summary}", style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${formatTimeHms(entry.timestampMillis)} • ${entry.authorName}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            OutlinedButton(
                                onClick = { onRollbackConfig(entry) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_alerts_rollback_${entry.version}")
                            ) {
                                Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(14.dp), tint = RadarAmber)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Відкат", color = RadarAmber, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertAdminCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable () -> Unit
) {
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(title, style = MaterialTheme.typography.titleSmall, color = RadarCyan, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}
