package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.geo.CityBoundary
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.model.MapLayersConfig
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.ThreatType
import com.example.ui.RadarUiState
import com.example.ui.components.RadarMapCanvas
import com.example.ui.theme.RadarBorderBright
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarScreen(
    uiState: RadarUiState,
    onRefresh: () -> Unit,
    onSetFilter: (ThreatType?) -> Unit,
    onSelectTarget: (RadarTarget?) -> Unit,
    onSelectCity: (CityBoundary?) -> Unit,
    onSelectOblast: (OblastBoundary?) -> Unit,
    onClearSelection: () -> Unit,
    onCenterMap: () -> Unit,
    onToggleWatchlist: (String, String, String) -> Unit,
    onUpdateLayers: ((MapLayersConfig) -> MapLayersConfig) -> Unit,
    onEnableDemoMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var currentZoom by remember { mutableFloatStateOf(1.05f) }
    var zoomTrigger by remember { mutableFloatStateOf(0f) }
    var showLayersSheet by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Interactive Vector Radar Map
        RadarMapCanvas(
            targets = uiState.filteredTargets,
            regionStatuses = uiState.regionStatuses,
            layers = uiState.settings.layers,
            watchlistKeys = uiState.watchlistKeys,
            selectedTargetId = uiState.selectedTarget?.id,
            selectedCityId = uiState.selectedCity?.id,
            selectedOblastId = uiState.selectedOblast?.id,
            focusRequest = uiState.focusRequest,
            externalZoomTrigger = zoomTrigger,
            onZoomChanged = {
                currentZoom = it
                zoomTrigger = 0f
            },
            onTargetTap = onSelectTarget,
            onCityTap = onSelectCity,
            onOblastTap = onSelectOblast,
            onEmptyTap = onClearSelection
        )

        // 2. Top Floating Tactical HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Surface(
                color = RadarSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, RadarBorderBright),
                tonalElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            uiState.totalTargetUnits > 0 -> ThreatBallisticRed
                                            uiState.isSyncing -> RadarCyan
                                            else -> RadarGreen
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = uiState.settings.radarTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (uiState.settings.isDemoMode) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = ThreatUavAmber.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, ThreatUavAmber)
                                ) {
                                    Text(
                                        text = "ДЕМО",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ThreatUavAmber,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        val timeStr = if (uiState.lastSyncMillis > 0L) {
                            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(uiState.lastSyncMillis))
                        } else {
                            "--:--"
                        }
                        Text(
                            text = "Целей: ${uiState.totalTargetUnits} • Регионов: ${uiState.activeAlertRegionsCount}/26 • Обн: $timeStr",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showLayersSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("layers_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = stringResource(R.string.action_layers),
                                tint = RadarCyan
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("refresh_radar_button")
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = RadarCyan,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.action_refresh),
                                    tint = RadarCyan
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Threat Filter Chips
            val filterTypes = listOf(
                null to "Все (${uiState.allTargets.size})",
                ThreatType.UAV to "БпЛА",
                ThreatType.CRUISE_MISSILE to "Ракеты",
                ThreatType.BALLISTIC to "Баллистика",
                ThreatType.CAB_GLIDE_BOMB to "КАБ",
                ThreatType.AVIATION to "Авиация",
                ThreatType.RECON_DRONE to "Развед"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filterTypes.forEach { (type, label) ->
                    val selected = uiState.activeThreatFilter == type
                    val accent = type?.color ?: RadarCyan
                    FilterChip(
                        selected = selected,
                        onClick = { onSetFilter(type) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface.copy(alpha = 0.88f),
                            labelColor = TextSecondary,
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = TextPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = RadarBorderSubtle,
                            selectedBorderColor = accent
                        ),
                        modifier = Modifier.testTag("filter_chip_${type?.name ?: "ALL"}")
                    )
                }
            }
        }

        // 3. Right-side Map Controls (Zoom +, Zoom -, Center, Zoom badge)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = RadarSurface.copy(alpha = 0.9f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { zoomTrigger = 1.38f },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("zoom_in_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.action_zoom_in),
                            tint = TextPrimary
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%.1fx", currentZoom),
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarCyan
                    )
                    IconButton(
                        onClick = { zoomTrigger = 0.72f },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("zoom_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = stringResource(R.string.action_zoom_out),
                            tint = TextPrimary
                        )
                    }
                }
            }

            Surface(
                color = RadarSurface.copy(alpha = 0.9f),
                shape = CircleShape,
                border = BorderStroke(1.dp, RadarBorderSubtle)
            ) {
                IconButton(
                    onClick = onCenterMap,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("center_map_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = stringResource(R.string.action_center_map),
                        tint = RadarCyan
                    )
                }
            }
        }

        // 4. Bottom Clear Sky / Demo Showcase Pill OR Selected Item Inspector Card
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            AnimatedVisibility(
                visible = uiState.selectedTarget != null || uiState.selectedCity != null || uiState.selectedOblast != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                when {
                    uiState.selectedTarget != null -> TargetDetailCard(
                        target = uiState.selectedTarget,
                        onClose = onClearSelection
                    )
                    uiState.selectedCity != null -> CityDetailCard(
                        city = uiState.selectedCity,
                        targetsInCity = uiState.allTargets.filter { it.cityId == uiState.selectedCity.id },
                        isWatchlisted = uiState.watchlistKeys.contains("city:${uiState.selectedCity.id}"),
                        onToggleWatchlist = {
                            onToggleWatchlist("city", uiState.selectedCity.id, uiState.selectedCity.nameRu)
                        },
                        onClose = onClearSelection
                    )
                    uiState.selectedOblast != null -> OblastDetailCard(
                        oblast = uiState.selectedOblast,
                        alertState = uiState.regionStatuses[uiState.selectedOblast.id]?.alertState ?: RegionAlertState.CLEAR,
                        targetsCount = uiState.regionStatuses[uiState.selectedOblast.id]?.activeTargetsCount ?: 0,
                        isWatchlisted = uiState.watchlistKeys.contains("oblast:${uiState.selectedOblast.id}"),
                        onToggleWatchlist = {
                            onToggleWatchlist("oblast", uiState.selectedOblast.id, uiState.selectedOblast.nameRu)
                        },
                        onClose = onClearSelection
                    )
                }
            }

            if (uiState.selectedTarget == null && uiState.selectedCity == null && uiState.selectedOblast == null) {
                if (uiState.allTargets.isEmpty() && !uiState.settings.isDemoMode) {
                    Surface(
                        color = RadarSurface.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.isSyncing) "Опрос Telegram-каналов..." else "Активных угроз не зафиксировано",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RadarGreen
                                )
                                Text(
                                    text = "Нажмите на любой город или область на карте. Для презентации можно включить Демо-режим.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            TextButton(
                                onClick = { onEnableDemoMode(true) },
                                modifier = Modifier.testTag("enable_demo_quick_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Демо", color = ThreatUavAmber)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLayersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLayersSheet = false },
            containerColor = RadarSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Слои тактического радара", style = MaterialTheme.typography.headlineSmall)
                val layers = uiState.settings.layers
                LayerSwitchRow("Границы областей (26 регионов)", layers.showOblastBorders) { checked ->
                    onUpdateLayers { it.copy(showOblastBorders = checked) }
                }
                LayerSwitchRow("Границы городов и контуры", layers.showCityBoundaries) { checked ->
                    onUpdateLayers { it.copy(showCityBoundaries = checked) }
                }
                LayerSwitchRow("Названия городов", layers.showCityLabels) { checked ->
                    onUpdateLayers { it.copy(showCityLabels = checked) }
                }
                LayerSwitchRow("Координатная сетка и р. Днепр", layers.showRiversAndGrid) { checked ->
                    onUpdateLayers { it.copy(showRiversAndGrid = checked) }
                }
                LayerSwitchRow("Заливка зон тревоги", layers.showAlertFills) { checked ->
                    onUpdateLayers { it.copy(showAlertFills = checked) }
                }
                LayerSwitchRow("Векторы курса и коридоры", layers.showTrajectoryVectors) { checked ->
                    onUpdateLayers { it.copy(showTrajectoryVectors = checked) }
                }
                LayerSwitchRow("Луч сканирования радара", layers.showRadarSweep) { checked ->
                    onUpdateLayers { it.copy(showRadarSweep = checked) }
                }
            }
        }
    }
}

@Composable
private fun LayerSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TargetDetailCard(
    target: RadarTarget,
    onClose: () -> Unit
) {
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(target.lastSeenMillis))
    val confPct = (target.confidence * 100).toInt()
    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.96f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, target.threatType.color),
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = target.threatType.color.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${target.threatType.labelRu} ×${target.quantity}",
                            style = MaterialTheme.typography.labelLarge,
                            color = target.threatType.color,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = target.locationLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = TextSecondary)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (target.headingLabel != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Explore, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Курс: ${target.headingLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RadarCyan
                        )
                    }
                }
                Text(
                    text = "Достоверность: $confPct% (${target.corroboratingChannels.size} кан.)",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = target.latestSummary,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary.copy(alpha = 0.9f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Источники: ${target.corroboratingChannels.joinToString(", ") { "@$it" }}",
                style = MaterialTheme.typography.labelSmall,
                color = RadarCyan.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CityDetailCard(
    city: CityBoundary,
    targetsInCity: List<RadarTarget>,
    isWatchlisted: Boolean,
    onToggleWatchlist: () -> Unit,
    onClose: () -> Unit
) {
    val oblast = OblastPolygonsData.findOblastById(city.oblastId)
    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.96f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarCyan),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${city.nameRu} (${city.nameUk})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = "${oblast?.nameRu ?: ""} • Контур города R≈${city.radiusKm.toInt()} км",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (targetsInCity.isEmpty()) {
                        "Прямых целей в границах города нет"
                    } else {
                        "Активные цели в секторе: ${targetsInCity.sumOf { it.quantity }}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (targetsInCity.isEmpty()) RadarGreen else ThreatBallisticRed,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row {
                IconButton(onClick = onToggleWatchlist, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(
                        imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "В избранное",
                        tint = if (isWatchlisted) ThreatUavAmber else TextSecondary
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun OblastDetailCard(
    oblast: OblastBoundary,
    alertState: RegionAlertState,
    targetsCount: Int,
    isWatchlisted: Boolean,
    onToggleWatchlist: () -> Unit,
    onClose: () -> Unit
) {
    val statusColor = when (alertState) {
        RegionAlertState.CRITICAL -> ThreatBallisticRed
        RegionAlertState.WARNING -> ThreatUavAmber
        RegionAlertState.WATCH -> RadarCyan
        RegionAlertState.CLEAR -> RadarGreen
    }
    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.96f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, statusColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = oblast.nameRu,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Центр: ${oblast.capitalName} • Код: ${oblast.shortCode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${alertState.labelRu} • Целей: $targetsCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )
            }
            Row {
                IconButton(onClick = onToggleWatchlist, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(
                        imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "В избранное",
                        tint = if (isWatchlisted) ThreatUavAmber else TextSecondary
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = TextSecondary)
                }
            }
        }
    }
}
