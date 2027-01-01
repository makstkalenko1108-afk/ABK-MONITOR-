package com.example.ui.components

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.stream.EndpointParseResult
import com.example.stream.RtmpTlsClient
import com.example.stream.StreamOrientation
import com.example.stream.StreamQualityPreset
import com.example.stream.TelegramStreamConfig
import com.example.stream.TelegramStreamPreferences
import com.example.stream.TelegramStreamState
import com.example.stream.TelegramStreamStatus
import com.example.stream.parseRtmpEndpoint
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIsLightTheme
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.util.formatDurationClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelegramStreamDialog(
    streamState: TelegramStreamState,
    onStartStreamRequest: (TelegramStreamConfig) -> Unit,
    onStopStream: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isLight = LocalIsLightTheme.current
    val cs = MaterialTheme.colorScheme
    val primaryText = if (isLight) Color.Black else cs.onSurface
    val secondaryText = if (isLight) Color.Black.copy(alpha = 0.72f) else cs.onSurfaceVariant

    val initialConfig = remember { TelegramStreamPreferences.load(context) }
    var serverUrl by remember { mutableStateOf(initialConfig.serverUrl) }
    var streamKey by remember { mutableStateOf(initialConfig.streamKey) }
    var showKey by remember { mutableStateOf(false) }
    var preset by remember { mutableStateOf(initialConfig.preset) }
    var orientation by remember { mutableStateOf(initialConfig.orientation) }
    var cleanRadarMode by remember { mutableStateOf(initialConfig.cleanRadarMode) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    var isProbing by remember { mutableStateOf(false) }
    var probeOk by remember { mutableStateOf<Boolean?>(null) }
    var probeLogs by remember { mutableStateOf<List<String>>(emptyList()) }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(streamState.status, streamState.startedAtMillis) {
        while (streamState.status == TelegramStreamStatus.LIVE && streamState.startedAtMillis > 0L) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val telegramLaunchIntent = remember(context) { findTelegramLaunchIntent(context) }

    val statusColor by animateColorAsState(
        targetValue = when (streamState.status) {
            TelegramStreamStatus.LIVE -> ThreatBallisticRed
            TelegramStreamStatus.CONNECTING, TelegramStreamStatus.RECONNECTING -> RadarAmber
            TelegramStreamStatus.ERROR -> ThreatBallisticRed
            TelegramStreamStatus.IDLE -> RadarGreen
        },
        label = "tg_stream_status_color"
    )

    val statusBadgeLabel = when (streamState.status) {
        TelegramStreamStatus.LIVE -> "В ЕФІРІ"
        TelegramStreamStatus.CONNECTING -> "ПІДКЛЮЧЕННЯ"
        TelegramStreamStatus.RECONNECTING -> "ПЕРЕПІДКЛЮЧЕННЯ"
        TelegramStreamStatus.ERROR -> "ПОМИЛКА"
        TelegramStreamStatus.IDLE -> "ОФЛАЙН"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = cs.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, if (streamState.isActive) ThreatBallisticRed.copy(alpha = 0.65f) else RadarBorderSubtle),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 680.dp)
                .testTag("tg_stream_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(statusColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LiveTv,
                                contentDescription = "Трансляція в Telegram",
                                tint = statusColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Трансляція радару в ТГК",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = statusBadgeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = statusColor
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("tg_stream_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Закрити",
                            tint = secondaryText
                        )
                    }
                }

                // Live Telemetry Card (shown when active or errored)
                if (streamState.isActive || streamState.status == TelegramStreamStatus.ERROR) {
                    Surface(
                        color = statusColor.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.9.dp, statusColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (streamState.status == TelegramStreamStatus.CONNECTING ||
                                        streamState.status == TelegramStreamStatus.RECONNECTING
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = statusColor
                                        )
                                    }
                                    Text(
                                        text = streamState.statusDetail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = primaryText,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (streamState.status == TelegramStreamStatus.LIVE && streamState.startedAtMillis > 0L) {
                                val elapsedSec = ((nowMillis - streamState.startedAtMillis) / 1000L).coerceAtLeast(0L)
                                val sentMb = streamState.sentBytes / (1024.0 * 1024.0)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatDurationClock(elapsedSec),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = statusColor
                                    )
                                    Text(
                                        text = "${streamState.bitrateKbps} кбіт/с",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = primaryText
                                    )
                                    Text(
                                        text = streamState.resolutionLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = secondaryText
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f МБ", sentMb),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = secondaryText
                                    )
                                }
                                Text(
                                    text = "Кадри V:${streamState.videoFramesSent} · IDR:${streamState.keyframesSent} · A:${streamState.audioFramesSent}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = if (streamState.keyframesSent > 0L) RadarGreen else secondaryText,
                                    modifier = Modifier.testTag("tg_stream_frame_counters")
                                )
                            }
                        }
                    }
                }

                // Server URL Input
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = {
                        serverUrl = it
                        validationError = null
                        probeOk = null
                        probeLogs = emptyList()
                    },
                    enabled = !streamState.isActive,
                    singleLine = true,
                    label = { Text("URL сервера (RTMPS)") },
                    placeholder = { Text(TelegramStreamConfig.DEFAULT_SERVER_URL) },
                    trailingIcon = {
                        IconButton(
                            enabled = !streamState.isActive,
                            onClick = {
                                val text = clipboard.getText()?.text?.trim().orEmpty()
                                if (text.isNotEmpty()) {
                                    serverUrl = text
                                    validationError = null
                                    probeOk = null
                                    probeLogs = emptyList()
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentPaste,
                                contentDescription = "Вставити URL сервера"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tg_stream_server_input")
                )

                // Stream Key Input (masked, NEVER hardcoded)
                OutlinedTextField(
                    value = streamKey,
                    onValueChange = {
                        streamKey = it
                        validationError = null
                        probeOk = null
                        probeLogs = emptyList()
                    },
                    enabled = !streamState.isActive,
                    singleLine = true,
                    label = { Text("Ключ трансляції") },
                    placeholder = { Text("Вставте ключ із Telegram-каналу") },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row {
                            IconButton(
                                onClick = { showKey = !showKey },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showKey) "Сховати ключ" else "Показати ключ"
                                )
                            }
                            IconButton(
                                enabled = !streamState.isActive,
                                onClick = {
                                    val text = clipboard.getText()?.text?.trim().orEmpty()
                                    if (text.isNotEmpty()) {
                                        streamKey = text
                                        validationError = null
                                        probeOk = null
                                        probeLogs = emptyList()
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentPaste,
                                    contentDescription = "Вставити ключ трансляції"
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tg_stream_key_input")
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = ThreatBallisticRed,
                        fontWeight = FontWeight.Medium
                    )
                }

                HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.55f))

                // Quality Preset
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Якість відео",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StreamQualityPreset.entries.forEach { option ->
                            val selected = preset == option
                            FilterChip(
                                selected = selected,
                                enabled = !streamState.isActive,
                                onClick = { preset = option },
                                label = { Text(option.shortLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = if (isLight) Color.Black else RadarCyan
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                    Text(
                        text = preset.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryText
                    )
                }

                // Orientation
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Орієнтація потоку",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StreamOrientation.entries.forEach { option ->
                            val selected = orientation == option
                            FilterChip(
                                selected = selected,
                                enabled = !streamState.isActive,
                                onClick = { orientation = option },
                                label = { Text(option.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = if (isLight) Color.Black else RadarCyan
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }

                // Clean Broadcast Mode Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !streamState.isActive) { cleanRadarMode = !cleanRadarMode }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Режим ефіру (чиста карта)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryText
                        )
                        Text(
                            text = "Ховає кнопки та не вимикає екран під час ефіру",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = cleanRadarMode,
                        enabled = !streamState.isActive,
                        onCheckedChange = { cleanRadarMode = it },
                        modifier = Modifier.testTag("tg_stream_clean_mode_switch")
                    )
                }

                // 3-step quick instructions
                Surface(
                    color = cs.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Як запустити ефір у ТГК:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Text(
                            text = "1. Скопіюйте URL сервера та ключ у Telegram → Трансляція → Потокове відтворення",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText
                        )
                        Text(
                            text = "2. Натисніть «Почати трансляцію» нижче та підтвердіть захоплення екрана",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText
                        )
                        Text(
                            text = "3. Перейдіть у Telegram, натисніть «Почати трансляцію» і поверніться на радар",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText
                        )
                    }
                }

                // Primary Action Buttons
                if (streamState.isActive) {
                    Button(
                        onClick = onStopStream,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ThreatBallisticRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("tg_stream_stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Зупинити ефір", fontWeight = FontWeight.Bold)
                    }

                    if (telegramLaunchIntent != null) {
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(telegramLaunchIntent) }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("tg_stream_open_telegram_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Відкрити Telegram")
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            when (val parsed = parseRtmpEndpoint(serverUrl, streamKey)) {
                                is EndpointParseResult.Invalid -> {
                                    validationError = parsed.reason
                                }
                                is EndpointParseResult.Valid -> {
                                    val config = TelegramStreamConfig(
                                        serverUrl = serverUrl.trim(),
                                        streamKey = streamKey.trim(),
                                        preset = preset,
                                        orientation = orientation,
                                        cleanRadarMode = cleanRadarMode
                                    )
                                    TelegramStreamPreferences.save(context, config)
                                    validationError = null
                                    probeOk = null
                                    probeLogs = emptyList()
                                    onStartStreamRequest(config)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ThreatBallisticRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("tg_stream_start_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Почати трансляцію", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        enabled = !isProbing,
                        onClick = {
                            when (val parsed = parseRtmpEndpoint(serverUrl, streamKey)) {
                                is EndpointParseResult.Invalid -> {
                                    validationError = parsed.reason
                                }
                                is EndpointParseResult.Valid -> {
                                    validationError = null
                                    isProbing = true
                                    probeOk = null
                                    probeLogs = listOf("Перевірка ${parsed.endpoint.tcUrl}…")
                                    coroutineScope.launch {
                                        val (ok, logs) = withContext(Dispatchers.IO) {
                                            RtmpTlsClient.probePublish(parsed.endpoint)
                                        }
                                        probeOk = ok
                                        probeLogs = logs
                                        isProbing = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("tg_stream_probe_button")
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isProbing) "Перевірка сервера…" else "Перевірити URL і ключ")
                    }
                }

                // Masked Diagnostic Log Panel (shows exact TLS/RTMP step or server error)
                val shownLogs = if (streamState.diagnosticLines.isNotEmpty() && (streamState.isActive || probeLogs.isEmpty())) {
                    streamState.diagnosticLines
                } else {
                    probeLogs
                }
                if (shownLogs.isNotEmpty()) {
                    val diagAccent = when {
                        probeOk == true && !streamState.isActive -> RadarGreen
                        probeOk == false && !streamState.isActive -> ThreatBallisticRed
                        streamState.status == TelegramStreamStatus.ERROR -> ThreatBallisticRed
                        else -> RadarCyan
                    }
                    Surface(
                        color = diagAccent.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.9.dp, diagAccent.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tg_stream_diagnostics_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Діагностика RTMPS",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = diagAccent
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(shownLogs.joinToString("\n")))
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Копіювати діагностику",
                                        tint = diagAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            shownLogs.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = primaryText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun findTelegramLaunchIntent(context: Context) = listOf(
    "org.telegram.messenger",
    "org.telegram.messenger.web",
    "org.thunderdog.challegram"
).firstNotNullOfOrNull { pkg ->
    runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull()
}
