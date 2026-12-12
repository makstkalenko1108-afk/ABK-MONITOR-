package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.geo.CityBoundary
import com.example.data.geo.OblastBoundary
import com.example.data.geo.RaionBoundary
import com.example.data.model.AutoSyncHealth
import com.example.data.model.HomeLocation
import com.example.data.model.MapLayersConfig
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.ThreatType
import com.example.ui.RadarUiState
import com.example.ui.components.CityDetailCard
import com.example.ui.components.HomeLocationPickerSheet
import com.example.ui.components.OblastDetailCard
import com.example.ui.components.RadarMapCanvas
import com.example.ui.components.RaionDetailCard
import com.example.ui.components.TargetDetailCard
import com.example.ui.theme.RadarBorderBright
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAlertYellow
import com.example.ui.theme.ThreatAviationPurple
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatCabBlue
import com.example.ui.theme.ThreatMissileOrange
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
    onSelectRaion: (RaionBoundary?) -> Unit,
    onSelectOblast: (OblastBoundary?) -> Unit,
    onClearSelection: () -> Unit,
    onCenterMap: () -> Unit,
    onFocusHome: () -> Unit,
    onFocusKyiv: () -> Unit,
    onQuickLocateCity: (CityBoundary) -> Unit,
    onQuickLocateRaion: (RaionBoundary) -> Unit,
    onQuickLocateOblast: (OblastBoundary) -> Unit,
    onSetHomeCity: (CityBoundary) -> Unit,
    onSetHomeRaion: (RaionBoundary) -> Unit,
    onSetHomeOblast: (OblastBoundary) -> Unit,
    onClearHomeLocation: () -> Unit,
    onToggleWatchlist: (String, String, String) -> Unit,
    onUpdateLayers: ((MapLayersConfig) -> MapLayersConfig) -> Unit,
    onUpdateAnimateMotion: (Boolean) -> Unit,
    onEnableDemoMode: (Boolean) -> Unit,
    onShareTargetToChat: (RadarTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    var currentZoom by remember { mutableFloatStateOf(1.06f) }
    var zoomTrigger by remember { mutableFloatStateOf(0f) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showHomePicker by remember { mutableStateOf(false) }
    var showMapSearch by remember { mutableStateOf(false) }
    var showLegend by remember { mutableStateOf(false) }

    val home = uiState.homeLocation
    val homeColor = when (uiState.homeSectorAlertState) {
        RegionAlertState.CRITICAL -> ThreatBallisticRed
        RegionAlertState.WARNING -> ThreatUavAmber
        RegionAlertState.WATCH -> RadarCyan
        RegionAlertState.CLEAR -> if (home.isConfigured) RadarGreen else RadarCyan
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-Bleed Redesigned Vector Cartographic Canvas
        RadarMapCanvas(
            targets = uiState.filteredTargets,
            regionStatuses = uiState.regionStatuses,
            raionStatuses = uiState.raionStatuses,
            layers = uiState.settings.layers,
            homeLocation = home,
            watchlistKeys = uiState.watchlistKeys,
            selectedTargetId = uiState.selectedTarget?.id,
            selectedCityId = uiState.selectedCity?.id,
            selectedRaionId = uiState.selectedRaion?.id,
            selectedOblastId = uiState.selectedOblast?.id,
            focusRequest = uiState.focusRequest,
            externalZoomTrigger = zoomTrigger,
            targetScale = uiState.settings.targetScale,
            animateTargetMotion = uiState.settings.animateTargetMotion,
            onZoomChanged = {
                currentZoom = it
                zoomTrigger = 0f
            },
            onTargetTap = onSelectTarget,
            onCityTap = onSelectCity,
            onRaionTap = onSelectRaion,
            onOblastTap = onSelectOblast,
            onEmptyTap = onClearSelection
        )

        // Atmospheric top gradient for crisp HUD contrast
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(RadarDeepBg.copy(alpha = 0.80f), Color.Transparent)
                    )
                )
        )

        // 2. Midnight Cobalt Glass Cockpit HUD + Filter Pills + Optional Legend
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = RadarSurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, RadarBorderBright.copy(alpha = 0.72f)),
                tonalElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_abk_foreground_1796934475854),
                                contentDescription = "ABK_MONITOR",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, RadarCyan.copy(alpha = 0.85f), CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(RadarSurface)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            uiState.totalTargetUnits > 0 || uiState.activeAlertRaionsCount > 0 -> ThreatBallisticRed
                                            uiState.isSyncing -> RadarCyan
                                            else -> RadarGreen
                                        }
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = uiState.settings.radarTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (uiState.settings.isDemoMode) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = ThreatUavAmber.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.8f))
                                    ) {
                                        Text(
                                            text = "ДЕМО",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ThreatUavAmber,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            val timeStr = if (uiState.lastSyncMillis > 0L) {
                                SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(uiState.lastSyncMillis))
                            } else "--:--"
                            val autoModeLabel = when (uiState.autoSyncHealth) {
                                AutoSyncHealth.SYNCING -> "СИНХР…"
                                AutoSyncHealth.ACTIVE -> "LIVE ${uiState.settings.refreshIntervalSeconds}с"
                                AutoSyncHealth.RETRYING -> "ПОВТОР"
                                AutoSyncHealth.MANUAL -> "РУЧН."
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = when (uiState.autoSyncHealth) {
                                        AutoSyncHealth.ACTIVE, AutoSyncHealth.SYNCING -> RadarGreen.copy(alpha = 0.18f)
                                        AutoSyncHealth.RETRYING -> ThreatUavAmber.copy(alpha = 0.2f)
                                        AutoSyncHealth.MANUAL -> RadarSurfaceHighlight
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        when (uiState.autoSyncHealth) {
                                            AutoSyncHealth.ACTIVE, AutoSyncHealth.SYNCING -> RadarGreen.copy(alpha = 0.65f)
                                            AutoSyncHealth.RETRYING -> ThreatUavAmber.copy(alpha = 0.65f)
                                            AutoSyncHealth.MANUAL -> RadarBorderSubtle
                                        }
                                    )
                                ) {
                                    Text(
                                        text = autoModeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (uiState.autoSyncHealth) {
                                            AutoSyncHealth.ACTIVE, AutoSyncHealth.SYNCING -> RadarGreen
                                            AutoSyncHealth.RETRYING -> ThreatUavAmber
                                            AutoSyncHealth.MANUAL -> TextSecondary
                                        },
                                        modifier = Modifier
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                            .testTag("auto_sync_status_badge")
                                    )
                                }
                                Text(
                                    text = "Цілі: ${uiState.totalTargetUnits} • Тривог: ${uiState.activeAlertRaionsCount} • $timeStr",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = if (showLegend) RadarCyan.copy(alpha = 0.22f) else RadarSurfaceHighlight.copy(alpha = 0.75f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, if (showLegend) RadarCyan else RadarBorderSubtle)
                            ) {
                                IconButton(
                                    onClick = { showLegend = !showLegend },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .testTag("map_legend_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = "Легенда карти",
                                        tint = RadarCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Surface(
                                color = RadarSurfaceHighlight.copy(alpha = 0.75f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, RadarBorderSubtle)
                            ) {
                                IconButton(
                                    onClick = { showLayersSheet = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .testTag("layers_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Layers,
                                        contentDescription = stringResource(R.string.action_layers),
                                        tint = RadarCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Surface(
                                color = RadarSurfaceHighlight.copy(alpha = 0.75f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, RadarBorderSubtle)
                            ) {
                                IconButton(
                                    onClick = onRefresh,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .testTag("refresh_radar_button")
                                ) {
                                    if (uiState.isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(17.dp),
                                            color = RadarCyan,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = stringResource(R.string.action_refresh),
                                            tint = RadarCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.65f), thickness = 1.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showHomePicker = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("home_sector_selector_bar"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(homeColor)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (home.isConfigured) {
                                    "Мій сектор: ${home.displayLabel}"
                                } else {
                                    "Моє місто / район: вся Україна"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = homeColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, homeColor.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        !home.isConfigured -> "Обрати"
                                        uiState.nextThreatToHomeEtaMinutes != null -> "~${uiState.nextThreatToHomeEtaMinutes} хв"
                                        uiState.homeSectorAlertState == RegionAlertState.CRITICAL -> "ТРИВОГА"
                                        uiState.homeSectorAlertState == RegionAlertState.WARNING -> "ЗАГРОЗА"
                                        else -> "Чисто"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = homeColor
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = homeColor,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Sleek Floating Threat Filter Pills with Live Per-Type Counts
            val typeCounts = remember(uiState.allTargets) {
                uiState.allTargets.groupingBy { it.threatType }.eachCount()
            }
            val filterTypes = listOf(
                null to "Усі",
                ThreatType.UAV to "БпЛА",
                ThreatType.CRUISE_MISSILE to "Ракети",
                ThreatType.BALLISTIC to "Балістика",
                ThreatType.CAB_GLIDE_BOMB to "КАБ",
                ThreatType.AVIATION to "Авіація",
                ThreatType.RECON_DRONE to "Розвід"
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
                    val count = if (type == null) uiState.allTargets.size else (typeCounts[type] ?: 0)
                    Surface(
                        color = if (selected) accent.copy(alpha = 0.24f) else RadarSurface.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (selected) accent else RadarBorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSetFilter(type) }
                            .testTag("filter_chip_${type?.name ?: "ALL"}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (type != null) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = if (count > 0 || type == null) "$label ($count)" else label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) TextPrimary else TextSecondary
                            )
                        }
                    }
                }
            }

            // Optional Floating Map Legend Card
            AnimatedVisibility(
                visible = showLegend,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                MapLegendCard(onDismiss = { showLegend = false })
            }
        }

        // 3. Right Floating Vertical Control Rail
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = RadarSurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, RadarBorderBright.copy(alpha = 0.7f))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { zoomTrigger = 1.38f },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("zoom_in_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_zoom_in), tint = TextPrimary)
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
                        Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.action_zoom_out), tint = TextPrimary)
                    }
                }
            }

            if (home.isConfigured) {
                Surface(
                    color = RadarSurface.copy(alpha = 0.90f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.7f))
                ) {
                    IconButton(
                        onClick = onFocusHome,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("focus_home_button")
                    ) {
                        Icon(Icons.Default.Home, contentDescription = "До мого міста", tint = RadarGreen)
                    }
                }
            }

            Surface(
                color = RadarSurface.copy(alpha = 0.88f),
                shape = CircleShape,
                border = BorderStroke(1.dp, RadarBorderBright.copy(alpha = 0.7f))
            ) {
                IconButton(
                    onClick = { showMapSearch = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("map_search_button")
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Знайти село або місто", tint = RadarCyan)
                }
            }

            Surface(
                color = RadarSurface.copy(alpha = 0.88f),
                shape = CircleShape,
                border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.65f)),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onFocusKyiv)
                    .testTag("kyiv_focus_button")
            ) {
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Київ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = RadarCyan
                    )
                }
            }

            Surface(
                color = RadarSurface.copy(alpha = 0.88f),
                shape = CircleShape,
                border = BorderStroke(1.dp, RadarBorderBright.copy(alpha = 0.7f))
            ) {
                IconButton(
                    onClick = onCenterMap,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("center_map_button")
                ) {
                    Icon(Icons.Default.Public, contentDescription = stringResource(R.string.action_center_map), tint = RadarCyan)
                }
            }
        }

        // 4. Bottom Dock: Inspector Cards OR Home Sector Live Summary
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            val hasSelection = uiState.selectedTarget != null ||
                uiState.selectedCity != null ||
                uiState.selectedRaion != null ||
                uiState.selectedOblast != null

            AnimatedVisibility(
                visible = hasSelection,
                enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                exit = slideOutVertically(animationSpec = spring()) { it } + fadeOut()
            ) {
                when {
                    uiState.selectedTarget != null -> TargetDetailCard(
                        target = uiState.selectedTarget,
                        homeLocation = home,
                        onShareToChat = onShareTargetToChat,
                        onClose = onClearSelection
                    )
                    uiState.selectedCity != null -> CityDetailCard(
                        city = uiState.selectedCity,
                        targetsInCity = uiState.allTargets.filter { it.cityId == uiState.selectedCity.id },
                        raionStatus = uiState.raionStatuses[uiState.selectedCity.raionId],
                        isHomeCity = home.cityId == uiState.selectedCity.id,
                        isWatchlisted = uiState.watchlistKeys.contains("city:${uiState.selectedCity.id}"),
                        onSetAsHome = { onSetHomeCity(uiState.selectedCity) },
                        onToggleWatchlist = {
                            onToggleWatchlist("city", uiState.selectedCity.id, uiState.selectedCity.nameUk)
                        },
                        onClose = onClearSelection
                    )
                    uiState.selectedRaion != null -> RaionDetailCard(
                        raion = uiState.selectedRaion,
                        status = uiState.raionStatuses[uiState.selectedRaion.id],
                        isHomeRaion = home.raionId == uiState.selectedRaion.id && home.cityId == null,
                        isWatchlisted = uiState.watchlistKeys.contains("raion:${uiState.selectedRaion.id}"),
                        onSetAsHome = { onSetHomeRaion(uiState.selectedRaion) },
                        onToggleWatchlist = {
                            onToggleWatchlist("raion", uiState.selectedRaion.id, uiState.selectedRaion.nameUk)
                        },
                        onClose = onClearSelection
                    )
                    uiState.selectedOblast != null -> OblastDetailCard(
                        oblast = uiState.selectedOblast,
                        status = uiState.regionStatuses[uiState.selectedOblast.id],
                        isHomeOblast = home.oblastId == uiState.selectedOblast.id && home.raionId == null && home.cityId == null,
                        isWatchlisted = uiState.watchlistKeys.contains("oblast:${uiState.selectedOblast.id}"),
                        onSetAsHome = { onSetHomeOblast(uiState.selectedOblast) },
                        onToggleWatchlist = {
                            onToggleWatchlist("oblast", uiState.selectedOblast.id, uiState.selectedOblast.nameUk)
                        },
                        onClose = onClearSelection
                    )
                }
            }

            if (!hasSelection) {
                HomeSectorDockCard(
                    uiState = uiState,
                    onPickHome = { showHomePicker = true },
                    onEnableDemo = { onEnableDemoMode(!uiState.settings.isDemoMode) }
                )
            }
        }
    }

    if (showHomePicker) {
        HomeLocationPickerSheet(
            currentHome = home,
            onSelectCity = onSetHomeCity,
            onSelectRaion = onSetHomeRaion,
            onSelectOblast = onSetHomeOblast,
            onClearHome = onClearHomeLocation,
            onDismiss = { showHomePicker = false }
        )
    }

    if (showMapSearch) {
        HomeLocationPickerSheet(
            currentHome = HomeLocation(),
            onSelectCity = onQuickLocateCity,
            onSelectRaion = onQuickLocateRaion,
            onSelectOblast = onQuickLocateOblast,
            onClearHome = {},
            onDismiss = { showMapSearch = false },
            title = "Швидкий пошук на мапі",
            subtitle = "Оберіть село, місто або район Києва для переходу на мапі",
            showCurrentHomeBanner = false
        )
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
                Text("Шари мапи ABK_MONITOR", style = MaterialTheme.typography.headlineSmall)
                val layers = uiState.settings.layers
                LayerSwitchRow("Живий рух цілей та промінь радара", uiState.settings.animateTargetMotion) { checked ->
                    onUpdateAnimateMotion(checked)
                }
                HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.5f))
                LayerSwitchRow("Державний кордон", layers.showNationalBorder) { checked ->
                    onUpdateLayers { it.copy(showNationalBorder = checked) }
                }
                LayerSwitchRow("Межі областей (26 регіонів)", layers.showOblastBorders) { checked ->
                    onUpdateLayers { it.copy(showOblastBorders = checked) }
                }
                LayerSwitchRow("Межі районів і Києва", layers.showRaionBorders) { checked ->
                    onUpdateLayers { it.copy(showRaionBorders = checked) }
                }
                LayerSwitchRow("Межі міст і сіл", layers.showCityBoundaries) { checked ->
                    onUpdateLayers { it.copy(showCityBoundaries = checked) }
                }
                LayerSwitchRow("Назви міст і сіл", layers.showCityLabels) { checked ->
                    onUpdateLayers { it.copy(showCityLabels = checked) }
                }
                LayerSwitchRow("Координатна сітка та річки", layers.showRiversAndGrid) { checked ->
                    onUpdateLayers { it.copy(showRiversAndGrid = checked) }
                }
                LayerSwitchRow("Заливка зон тривоги", layers.showAlertFills) { checked ->
                    onUpdateLayers { it.copy(showAlertFills = checked) }
                }
                LayerSwitchRow("Маршрути, вектори та точки", layers.showTrajectoryVectors) { checked ->
                    onUpdateLayers { it.copy(showTrajectoryVectors = checked) }
                }
            }
        }
    }
}

@Composable
private fun MapLegendCard(onDismiss: () -> Unit) {
    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarBorderBright),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("map_legend_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Умовні позначення карти", style = MaterialTheme.typography.titleSmall, color = RadarCyan)
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Закрити легенду",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onDismiss)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LegendDotItem("Балістика", ThreatBallisticRed)
                LegendDotItem("Крилаті КР", ThreatMissileOrange)
                LegendDotItem("БпЛА", ThreatUavAmber)
                LegendDotItem("КАБ", ThreatCabBlue)
                LegendDotItem("Авіація", ThreatAviationPurple)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LegendDotItem("Тривога", ThreatBallisticRed.copy(alpha = 0.7f))
                LegendDotItem("Загроза БпЛА", ThreatUavAmber.copy(alpha = 0.7f))
                LegendDotItem("Проліт / ETA", ThreatAlertYellow.copy(alpha = 0.7f))
                LegendDotItem("Мій сектор", RadarGreen)
            }
        }
    }
}

@Composable
private fun LegendDotItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun HomeSectorDockCard(
    uiState: RadarUiState,
    onPickHome: () -> Unit,
    onEnableDemo: () -> Unit
) {
    val home = uiState.homeLocation
    val sectorState = uiState.homeSectorAlertState
    val etaMin = uiState.nextThreatToHomeEtaMinutes
    val relevantCount = uiState.homeRelevantTargets.sumOf { it.quantity }

    val accent = when {
        !home.isConfigured && uiState.activeAlertRaionsCount > 0 -> ThreatBallisticRed
        !home.isConfigured -> RadarCyan
        sectorState == RegionAlertState.CRITICAL -> ThreatBallisticRed
        sectorState == RegionAlertState.WARNING || etaMin != null -> ThreatUavAmber
        sectorState == RegionAlertState.WATCH -> RadarCyan
        else -> RadarGreen
    }

    Surface(
        color = RadarSurface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onPickHome() }
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (sectorState == RegionAlertState.CRITICAL || sectorState == RegionAlertState.WARNING) {
                                Icons.Default.Warning
                            } else {
                                Icons.Default.Shield
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !home.isConfigured && uiState.activeAlertRaionsCount > 0 ->
                                    "Тривога у ${uiState.activeAlertRaionsCount} районах України"
                                !home.isConfigured ->
                                    "Оберіть ваше місто або район"
                                etaMin != null ->
                                    "${home.displayLabel}: підліт загрози ~$etaMin хв"
                                sectorState == RegionAlertState.CRITICAL ->
                                    "${home.displayLabel}: ПОВІТРЯНА ТРИВОГА"
                                sectorState == RegionAlertState.WARNING ->
                                    "${home.displayLabel}: загроза у секторі ($relevantCount)"
                                else ->
                                    "${home.displayLabel}: у вашому секторі чисто"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                !home.isConfigured ->
                                    "Щоб отримувати сповіщення лише для вашого сектора"
                                relevantCount > 0 ->
                                    "Загроз у вашому напрямку: $relevantCount • Всього: ${uiState.totalTargetUnits}"
                                else ->
                                    "По Україні: цілей ${uiState.totalTargetUnits}, тривог у ${uiState.activeAlertRaionsCount} р-нах"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    onClick = onEnableDemo,
                    modifier = Modifier.testTag("enable_demo_quick_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp), tint = ThreatUavAmber)
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(if (uiState.settings.isDemoMode) "Стоп" else "Демо", color = ThreatUavAmber)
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
