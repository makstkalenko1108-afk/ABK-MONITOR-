package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CrisisAlert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.example.data.alerts.TacticalWarningItem
import com.example.data.alerts.WarningKind
import com.example.data.alerts.WarningsParser
import com.example.data.geo.AirspaceThreatEngine
import com.example.data.geo.AirspaceThreatLevel
import com.example.data.telegram.TargetGeoParser
import com.example.ui.RadarUiState
import com.example.ui.components.TacticalGlassIconButton
import kotlinx.coroutines.delay
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WarningsScreen(
    uiState: RadarUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    val allWarnings = remember(uiState.parsedMessages, language) {
        WarningsParser.extractWarningsFromMessages(uiState.parsedMessages, language)
    }
    var activeFilter by remember { mutableStateOf<WarningKind?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }
    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(2_000L)
            copiedFeedback = false
        }
    }
    val home = uiState.settings.homeLocation
    val assessment = remember(
        uiState.allTargets,
        uiState.activeAlertRegionsCount,
        uiState.activeAlertRaionsCount,
        allWarnings,
        home
    ) {
        AirspaceThreatEngine.assess(
            targets = uiState.allTargets,
            activeOblastsCount = uiState.activeAlertRegionsCount,
            activeRaionsCount = uiState.activeAlertRaionsCount,
            warnings = allWarnings,
            homeCoord = if (home.isConfigured) TargetGeoParser.resolveHomeCoordinate(home) else null
        )
    }
    val filtered = remember(allWarnings, activeFilter) {
        if (activeFilter == null) allWarnings else allWarnings.filter { it.kind == activeFilter }
    }
    val ballisticCount = remember(allWarnings) { allWarnings.count { it.kind == WarningKind.BALLISTIC } }
    val massiveCount = remember(allWarnings) { allWarnings.count { it.kind == WarningKind.MASSIVE_ATTACK } }
    val levelColor = when (assessment.level) {
        AirspaceThreatLevel.CALM -> RadarGreen
        AirspaceThreatLevel.ELEVATED -> RadarCyan
        AirspaceThreatLevel.HIGH -> RadarAmber
        AirspaceThreatLevel.CRITICAL,
        AirspaceThreatLevel.MASSIVE -> ThreatBallisticRed
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("Попередження", "Предупреждения", "Warnings"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = tr(
                        "Балістика (жовтий) та масовані обстріли (червоний)",
                        "Баллистика (жёлтый) и массированные обстрелы (красный)",
                        "Ballistic threats (yellow) and massive attacks (red)"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TacticalGlassIconButton(
                onClick = onRefresh,
                accent = RadarCyan,
                testTag = "warnings_refresh_button"
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = tr("Оновити попередження", "Обновить предупреждения", "Refresh warnings"),
                    tint = RadarCyan
                )
            }
        }

        // Live Airspace Threat Index & 1-Tap Copy Briefing Card
        Surface(
            color = RadarSurfaceElevated,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(0.9.dp, levelColor.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("airspace_threat_index_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${assessment.level.labelFor(language)} · ${assessment.score}/100",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = levelColor
                        )
                        val meta = buildString {
                            append(tr("Цілей: ", "Целей: ", "Units: ") + assessment.totalUnits)
                            append(" · ")
                            append(tr("Підтв.: ", "Подтв.: ", "Verif.: ") + assessment.corroboratedCount)
                            assessment.dominantAxisLabel?.let { append(" · $it") }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = if (copiedFeedback) RadarGreen.copy(alpha = 0.18f) else RadarSurface,
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(0.85.dp, if (copiedFeedback) RadarGreen else RadarBorderSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(7.dp))
                            .clickable {
                                val text = AirspaceThreatEngine.buildTacticalBriefingText(
                                    assessment = assessment,
                                    activeOblastsCount = uiState.activeAlertRegionsCount,
                                    activeRaionsCount = uiState.activeAlertRaionsCount,
                                    warnings = allWarnings,
                                    homeLabel = if (home.isConfigured) home.displayLabel else null,
                                    nowUtcMillis = System.currentTimeMillis(),
                                    language = language
                                )
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("ABK_MONITOR Briefing", text))
                                copiedFeedback = true
                            }
                            .testTag("copy_tactical_briefing_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (copiedFeedback) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = tr("Копіювати зведення", "Копировать сводку", "Copy briefing"),
                                tint = if (copiedFeedback) RadarGreen else RadarCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (copiedFeedback) {
                                    tr("Готово", "Готово", "Copied")
                                } else {
                                    tr("Зведення", "Сводка", "Brief")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (copiedFeedback) RadarGreen else TextPrimary
                            )
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { (assessment.score / 100f).coerceIn(0f, 1f) },
                    color = levelColor,
                    trackColor = RadarBorderSubtle.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = activeFilter == null,
                onClick = { activeFilter = null },
                label = {
                    Text(tr("Усі (${allWarnings.size})", "Все (${allWarnings.size})", "All (${allWarnings.size})"))
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                    selectedLabelColor = RadarCyan
                ),
                modifier = Modifier.testTag("warnings_filter_all")
            )
            FilterChip(
                selected = activeFilter == WarningKind.BALLISTIC,
                onClick = { activeFilter = WarningKind.BALLISTIC },
                label = {
                    Text(tr("Балістика ($ballisticCount)", "Баллистика ($ballisticCount)", "Ballistic ($ballisticCount)"))
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = RadarAmber.copy(alpha = 0.24f),
                    selectedLabelColor = RadarAmber
                ),
                modifier = Modifier.testTag("warnings_filter_ballistic")
            )
            FilterChip(
                selected = activeFilter == WarningKind.MASSIVE_ATTACK,
                onClick = { activeFilter = WarningKind.MASSIVE_ATTACK },
                label = {
                    Text(tr("Масований ($massiveCount)", "Массир. ($massiveCount)", "Massive ($massiveCount)"))
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ThreatBallisticRed.copy(alpha = 0.24f),
                    selectedLabelColor = ThreatBallisticRed
                ),
                modifier = Modifier.testTag("warnings_filter_massive")
            )
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = RadarSurfaceElevated,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = RadarGreen,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = tr(
                                "Активних попереджень немає",
                                "Активных предупреждений нет",
                                "No active warnings"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Text(
                            text = tr(
                                "Попередження про балістику та масовані обстріли з'являтимуться тут миттєво з повідомлень каналів моніторингу.",
                                "Предупреждения о баллистике и массированных обстрелах будут появляться здесь мгновенно из каналов мониторинга.",
                                "Ballistic and massive attack warnings will appear here instantly from monitoring channels."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { warning ->
                    WarningCard(item = warning)
                }
            }
        }
    }
}

@Composable
private fun WarningCard(item: TacticalWarningItem) {
    val isMassive = item.kind == WarningKind.MASSIVE_ATTACK
    val accent = if (isMassive) ThreatBallisticRed else RadarAmber
    val bgTop = if (isMassive) Color(0xEC2E0D14) else Color(0xEC2D2108)
    val bgBottom = if (isMassive) Color(0xF217070B) else Color(0xF2161105)
    val timeText = remember(item.timestampMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.timestampMillis))
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.95.dp, accent.copy(alpha = 0.62f)),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .testTag("warning_card_${item.kind.name.lowercase(Locale.ROOT)}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMassive) Icons.Default.CrisisAlert else Icons.Default.Warning,
                        contentDescription = item.title,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent
                    )
                    if (!item.regionLabel.isNullOrBlank()) {
                        Text(
                            text = item.regionLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                    }
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextSecondary
                )
            }

            Text(
                text = item.messageText,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(5.dp),
                    border = BorderStroke(0.85.dp, accent.copy(alpha = 0.52f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = tr("Діє: ", "Действует: ", "Valid: ") + item.validityLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = item.sourceChannel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
