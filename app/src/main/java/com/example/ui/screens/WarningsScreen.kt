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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CrisisAlert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.alerts.TacticalWarningItem
import com.example.data.alerts.WarningKind
import com.example.data.alerts.WarningsParser
import com.example.ui.RadarUiState
import com.example.ui.components.TacticalGlassIconButton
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
    val language = LocalAppLanguage.current
    val allWarnings = remember(uiState.parsedMessages, language) {
        WarningsParser.extractWarningsFromMessages(uiState.parsedMessages, language)
    }
    var activeFilter by remember { mutableStateOf<WarningKind?>(null) }
    val filtered = remember(allWarnings, activeFilter) {
        if (activeFilter == null) allWarnings else allWarnings.filter { it.kind == activeFilter }
    }
    val ballisticCount = remember(allWarnings) { allWarnings.count { it.kind == WarningKind.BALLISTIC } }
    val massiveCount = remember(allWarnings) { allWarnings.count { it.kind == WarningKind.MASSIVE_ATTACK } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    color = TextPrimary
                )
                Text(
                    text = tr(
                        "Балістика (жовтий) та масовані обстріли (червоний)",
                        "Баллистика (жёлтый) и массированные обстрелы (красный)",
                        "Ballistic threats (yellow) and massive attacks (red)"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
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
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.25.dp,
            brush = Brush.linearGradient(listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.35f)))
        ),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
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
                    color = accent.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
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
