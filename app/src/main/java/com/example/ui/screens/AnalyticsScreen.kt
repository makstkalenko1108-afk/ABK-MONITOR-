package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.geo.LatLon
import com.example.data.model.ThreatType
import com.example.ui.RadarUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderBright
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber

@Composable
fun AnalyticsScreen(
    uiState: RadarUiState,
    onToggleHeatmap: (Boolean) -> Unit,
    onOpenHeatmapOnMap: () -> Unit,
    onStartTimelinePlayback: () -> Unit,
    onFocusCoordinate: (LatLon, Float) -> Unit,
    onBackToRadar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val analytics = uiState.analyticsSnapshot
    val summary = analytics.dailySummary
    val heatmapEnabled = uiState.settings.layers.showWeeklyHeatmap
    val focusRequester = remember { FocusRequester() }

    BackHandler(enabled = true) {
        onBackToRadar()
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RadarDeepBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Escape) {
                    onBackToRadar()
                    true
                } else {
                    false
                }
            }
    ) {
        Surface(
            color = RadarSurface,
            border = BorderStroke(1.dp, RadarBorderSubtle),
            modifier = Modifier.zIndex(4f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackToRadar,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("analytics_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "На радар", tint = TextPrimary)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Аналітика неба",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Теплова карта 7д • Таймлайн 24г • Коридори заходу на Київ",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 7-Day Weekly Heatmap Control Card
            item {
                AnalyticsSectionCard(
                    title = "Теплова карта за 7 днів",
                    icon = Icons.Default.LocalFireDepartment,
                    accent = ThreatUavAmber
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Шар теплової карти на радарі",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Гарячих зон за тиждень: ${analytics.heatmapPoints.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = heatmapEnabled,
                            onCheckedChange = onToggleHeatmap,
                            modifier = Modifier.testTag("analytics_heatmap_switch")
                        )
                    }

                    if (analytics.heatmapPoints.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            analytics.heatmapPoints.take(6).forEach { hp ->
                                Surface(
                                    color = ThreatBallisticRed.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            if (!heatmapEnabled) onToggleHeatmap(true)
                                            onFocusCoordinate(hp.coordinate, 2.5f)
                                        }
                                ) {
                                    Text(
                                        text = "${hp.label.ifBlank { "Зона" }} (${hp.count})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ThreatUavAmber,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onOpenHeatmapOnMap,
                        colors = ButtonDefaults.buttonColors(containerColor = ThreatUavAmber, contentColor = RadarDeepBg),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_heatmap_on_map_button")
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Відкрити теплову карту на радарі", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 2. 24-Hour Timeline Playback Launcher
            item {
                AnalyticsSectionCard(
                    title = "Програвання доби на таймлайні",
                    icon = Icons.Default.History,
                    accent = RadarCyan
                ) {
                    Text(
                        text = "Покрокове відтворення руху цілей та влучань за останні 24 години на мапі (зафіксовано подій: ${analytics.timelineEventsCount24h}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onStartTimelinePlayback,
                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_timeline_playback_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Запустити таймлайн 24г на мапі", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 3. End-of-Day Summary by Type & Oblast
            item {
                AnalyticsSectionCard(
                    title = "Зведення за добу (типи та області)",
                    icon = Icons.Default.Analytics,
                    accent = RadarGreen
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile("Всього треків", "${summary.totalDetections}", RadarAmber, Modifier.weight(1f))
                        StatTile("Збито", "${summary.downedCount}", RadarGreen, Modifier.weight(1f))
                        StatTile("Робота ППО", "${summary.pvoWorkCount}", RadarCyan, Modifier.weight(1f))
                        StatTile("Падіння/Прил.", "${summary.explosionCount}", ThreatBallisticRed, Modifier.weight(1f))
                    }

                    summary.peakHour?.let { hr ->
                        Text(
                            text = "Пікова година активності: ${String.format(java.util.Locale.US, "%02d:00 – %02d:59", hr, hr)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = RadarCyan
                        )
                    }

                    if (summary.countsByType.isNotEmpty()) {
                        HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.5f))
                        val maxCount = summary.countsByType.values.maxOrNull()?.coerceAtLeast(1) ?: 1
                        summary.countsByType.entries
                            .sortedByDescending { it.value }
                            .forEach { (type, cnt) ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(type.labelRu, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                        Text(
                                            text = "$cnt",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = type.color,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (cnt.toFloat() / maxCount).coerceIn(0.05f, 1f) },
                                        color = type.color,
                                        trackColor = RadarSurfaceHighlight,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                }
                            }
                    }

                    if (summary.topOblasts.isNotEmpty()) {
                        HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.5f))
                        Text("Найактивніші області за 24г:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            summary.topOblasts.forEach { (obName, cnt) ->
                                Surface(
                                    color = RadarSurfaceHighlight,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, RadarBorderSubtle)
                                ) {
                                    Text(
                                        text = "$obName: $cnt",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Frequent Approach Corridors toward Kyiv
            item {
                AnalyticsSectionCard(
                    title = "Часті маршрути заходу на Київ",
                    icon = Icons.Default.Explore,
                    accent = RadarCyan
                ) {
                    val activeSectors = analytics.kyivApproachCorridors.filter { it.count > 0 }
                    val displaySectors = if (activeSectors.isNotEmpty()) activeSectors else analytics.kyivApproachCorridors.take(4)
                    displaySectors.forEach { sector ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(sector.sectorLabel, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                Text(
                                    text = "${sector.count} проходів (${sector.sharePercent}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = RadarCyan
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (sector.sharePercent / 100f).coerceIn(0.03f, 1f) },
                                color = RadarCyan,
                                trackColor = RadarSurfaceHighlight,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }

            // 5. Most-Targeted Raions over 7 days
            item {
                AnalyticsSectionCard(
                    title = "Райони, що частіше під ударом (7 днів)",
                    icon = Icons.Default.Radar,
                    accent = ThreatBallisticRed
                ) {
                    if (analytics.topRaions.isEmpty()) {
                        Text(
                            text = "Статистика по районах накопичується автоматично під час роботи моніторингу (або увімкніть Демо на радарі для прикладу).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        analytics.topRaions.forEachIndexed { idx, stat ->
                            Surface(
                                color = RadarSurfaceHighlight.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RadarBorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onFocusCoordinate(stat.center, 2.5f) }
                                    .testTag("top_raion_row_${stat.raionId}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${idx + 1}. ${stat.raionName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${stat.oblastName} • БпЛА: ${stat.uavCount} • БР: ${stat.ballisticCount} • Інцид.: ${stat.explosionCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = ThreatBallisticRed.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "${stat.totalHits}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                                fontWeight = FontWeight.Bold,
                                                color = ThreatBallisticRed,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.Default.MyLocation, contentDescription = "На мапу", tint = RadarCyan, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, RadarBorderBright)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            content()
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RadarSurfaceHighlight.copy(alpha = 0.72f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
