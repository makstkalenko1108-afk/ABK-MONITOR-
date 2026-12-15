package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OblastBoundary
import com.example.data.geo.RaionBoundary
import com.example.data.model.AutoSyncHealth
import com.example.data.model.HomeLocation
import com.example.data.model.MapLayersConfig
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.TacticalEventKind
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import com.example.ui.RadarUiState
import com.example.ui.TimelinePlaybackState
import com.example.ui.components.ActiveThreatsDrawerSheet
import com.example.ui.components.CityDetailCard
import com.example.ui.components.HomeLocationPickerSheet
import com.example.ui.components.OblastDetailCard
import com.example.ui.components.RadarMapCanvas
import com.example.ui.components.RaionDetailCard
import com.example.ui.components.TargetDetailCard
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
import com.example.ui.theme.TacticalPanelBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAviationPurple
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatCabBlue
import com.example.ui.theme.ThreatMissileOrange
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.compassDirectionShort
import com.example.ui.util.formatDurationClock
import com.example.ui.util.formatTimeHm
import com.example.ui.util.formatTimeHms
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val FilterChipOptions = listOf(
    null to "Усі",
    ThreatType.UAV to "БпЛА",
    ThreatType.CRUISE_MISSILE to "Ракети",
    ThreatType.BALLISTIC to "Балістика",
    ThreatType.CAB_GLIDE_BOMB to "КАБ",
    ThreatType.AVIATION to "Авіація",
    ThreatType.RECON_DRONE to "Розвід"
)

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
    onToggleQuickMute: () -> Unit,
    onJumpToTarget: (RadarTarget) -> Unit,
    onShareTargetToChat: (RadarTarget) -> Unit,
    onToggleFollowTarget: (String?) -> Unit = {},
    onBreakFollowMode: () -> Unit = {},
    onEditTargetInOperator: (RadarTarget) -> Unit = {},
    onOpenOperatorConsole: () -> Unit = {},
    onOpenAnalytics: () -> Unit = {},
    onToggleTimelinePlaying: () -> Unit = {},
    onSeekTimeline: (Long) -> Unit = {},
    onCycleTimelineSpeed: () -> Unit = {},
    onStopTimelinePlayback: () -> Unit = {},
    onToggleHeatmap: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Rounded to 0.1x so pinch-zoom does NOT recompose RadarScreen 60 times/sec!
    var displayedZoom by remember { mutableFloatStateOf(1.0f) }
    var zoomTrigger by remember { mutableFloatStateOf(0f) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showHomePicker by remember { mutableStateOf(false) }
    var showMapSearch by remember { mutableStateOf(false) }
    var showLegend by remember { mutableStateOf(false) }
    var showThreatsSheet by remember { mutableStateOf(false) }
    var dismissedUrgentKey by remember { mutableStateOf<String?>(null) }
    var isRulerActive by remember { mutableStateOf(false) }
    var rulerPointA by remember { mutableStateOf<LatLon?>(null) }
    var rulerPointB by remember { mutableStateOf<LatLon?>(null) }

    val urgentBallisticTarget = remember(uiState.allTargets) {
        uiState.allTargets.firstOrNull { it.threatType == ThreatType.BALLISTIC }
    }
    val urgentKey = urgentBallisticTarget?.id
    val showUrgentBanner = urgentBallisticTarget != null && urgentKey != dismissedUrgentKey

    val home = uiState.homeLocation
    val homeCoord = remember(home) { TargetGeoParser.resolveHomeCoordinate(home) }
    val homeColor = when (uiState.homeSectorAlertState) {
        RegionAlertState.CRITICAL -> ThreatBallisticRed
        RegionAlertState.WARNING -> ThreatUavAmber
        RegionAlertState.WATCH -> RadarCyan
        RegionAlertState.CLEAR -> if (home.isConfigured) RadarGreen else RadarCyan
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Lag-Free Two-Layer Cartographic Radar Map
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
            tacticalEvents = uiState.tacticalEvents,
            heatmapPoints = uiState.heatmapPoints,
            followedTargetId = uiState.followedTargetId,
            onBreakFollowMode = onBreakFollowMode,
            onZoomChanged = { rawZoom ->
                val quantized = (rawZoom * 10f).roundToInt() / 10f
                if (quantized != displayedZoom) {
                    displayedZoom = quantized
                }
                if (zoomTrigger != 0f) {
                    zoomTrigger = 0f
                }
            },
            onTargetTap = onSelectTarget,
            onCityTap = onSelectCity,
            onRaionTap = onSelectRaion,
            onOblastTap = onSelectOblast,
            onEmptyTap = onClearSelection,
            isRulerActive = isRulerActive,
            rulerPointA = rulerPointA,
            rulerPointB = rulerPointB,
            onRulerTap = { tappedCoord ->
                when {
                    rulerPointA == null -> rulerPointA = tappedCoord
                    rulerPointB == null -> rulerPointB = tappedCoord
                    else -> {
                        rulerPointA = tappedCoord
                        rulerPointB = null
                    }
                }
            }
        )

        // Screen-edge tactical flash effect for explosion / falling impact
        val flashAlpha = remember { Animatable(0f) }
        val latestFlash = uiState.flashEvent
        LaunchedEffect(latestFlash?.id) {
            if (latestFlash != null) {
                flashAlpha.snapTo(0f)
                flashAlpha.animateTo(0.52f, animationSpec = tween(120))
                flashAlpha.animateTo(0f, animationSpec = tween(720))
            }
        }
        if (flashAlpha.value > 0.005f && latestFlash != null) {
            val flashColor = when (latestFlash.kind) {
                TacticalEventKind.EXPLOSION_IMPACT -> ThreatBallisticRed
                TacticalEventKind.FALLING_IMPACT -> ThreatUavAmber
                else -> RadarCyan
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(
                                flashColor.copy(alpha = flashAlpha.value),
                                flashColor.copy(alpha = flashAlpha.value * 0.45f),
                                Color.Transparent
                            )
                        )
                    )
                    .testTag("tactical_flash_overlay")
            )
        }

        // Atmospheric top gradient for crisp HUD contrast
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            RadarDeepBg.copy(alpha = 0.86f),
                            Color.Transparent
                        )
                    )
                )
        )

        // 2. Tactical Glass Cockpit HUD + Filter Pills + Optional Legend
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = TacticalPanelBg,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle.copy(alpha = 0.9f)),
                tonalElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_abk_foreground_1796934475854),
                                contentDescription = "ABK_MONITOR",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.3.dp, RadarAmber.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(RadarSurface)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            uiState.totalTargetUnits > 0 || uiState.activeAlertRaionsCount > 0 -> ThreatBallisticRed
                                            uiState.isSyncing -> RadarAmber
                                            else -> RadarGreen
                                        }
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = uiState.settings.radarTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                PrecisionClockBadge()
                                if (uiState.settings.isDemoMode) {
                                    Surface(
                                        color = RadarAmber.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = "ДЕМО",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RadarAmber,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            val autoModeLabel = when (uiState.autoSyncHealth) {
                                AutoSyncHealth.SYNCING -> "СИНХР…"
                                AutoSyncHealth.ACTIVE -> "LIVE ${uiState.settings.refreshIntervalSeconds}с"
                                AutoSyncHealth.RETRYING -> "ПОВТОР"
                                AutoSyncHealth.MANUAL -> "РУЧН."
                            }
                            val syncBadgeColor = when (uiState.autoSyncHealth) {
                                AutoSyncHealth.ACTIVE, AutoSyncHealth.SYNCING -> RadarGreen
                                AutoSyncHealth.RETRYING -> ThreatUavAmber
                                AutoSyncHealth.MANUAL -> TextSecondary
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Surface(
                                    color = syncBadgeColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, syncBadgeColor.copy(alpha = 0.52f))
                                ) {
                                    Text(
                                        text = autoModeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = syncBadgeColor,
                                        modifier = Modifier
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                            .testTag("auto_sync_status_badge")
                                    )
                                }
                                SyncAgeChip(
                                    lastSyncMillis = uiState.lastSyncMillis,
                                    intervalSeconds = uiState.settings.refreshIntervalSeconds,
                                    isAutoActive = uiState.autoSyncHealth == AutoSyncHealth.ACTIVE
                                )
                                Text(
                                    text = if (uiState.settings.layers.showAlertFills) {
                                        "Цілі: ${uiState.totalTargetUnits} • Тривог: ${uiState.activeAlertRaionsCount}"
                                    } else {
                                        "Цілей у повітрі: ${uiState.totalTargetUnits}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isAudioEnabled = uiState.settings.alerts.soundAlertsEnabled ||
                                uiState.settings.alerts.voiceAlertsEnabled
                            HudCircleAction(
                                active = !isAudioEnabled,
                                onClick = onToggleQuickMute,
                                testTag = "quick_mute_button"
                            ) {
                                Icon(
                                    imageVector = if (isAudioEnabled) {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    },
                                    contentDescription = if (isAudioEnabled) {
                                        "Вимкнути звук та голос"
                                    } else {
                                        "Увімкнути звук та голос"
                                    },
                                    tint = if (isAudioEnabled) RadarGreen else ThreatUavAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            HudCircleAction(
                                active = showLegend,
                                onClick = { showLegend = !showLegend },
                                testTag = "map_legend_button"
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Легенда карти",
                                    tint = if (showLegend) RadarAmber else TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            HudCircleAction(
                                active = showLayersSheet,
                                onClick = { showLayersSheet = true },
                                testTag = "layers_button"
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = stringResource(R.string.action_layers),
                                    tint = if (showLayersSheet) RadarAmber else TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            HudCircleAction(
                                active = uiState.isSyncing,
                                onClick = onRefresh,
                                testTag = "refresh_radar_button"
                            ) {
                                if (uiState.isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(17.dp),
                                        color = RadarAmber,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.action_refresh),
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.6f), thickness = 1.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showHomePicker = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("home_sector_selector_bar"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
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
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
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

                    HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.45f), thickness = 1.dp)
                    TelemetryBreakdownStrip(uiState = uiState)
                }
            }

            // Sleek Floating Threat Filter Pills powered by precomputed ViewModel counts
            val typeCounts = uiState.targetCountsByType
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChipOptions.forEach { (type, label) ->
                    val selected = uiState.activeThreatFilter == type
                    val accent = type?.color ?: RadarAmber
                    val count = if (type == null) uiState.allTargets.size else (typeCounts[type] ?: 0)
                    Surface(
                        color = if (selected) accent.copy(alpha = 0.22f) else TacticalPanelBg,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (selected) accent else RadarBorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSetFilter(type) }
                            .testTag("filter_chip_${type?.name ?: "ALL"}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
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

            // Follow Mode HUD Pill + Quick Analytics & Operator Console Launchers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val followedTarget = remember(uiState.followedTargetId, uiState.allTargets) {
                    uiState.followedTargetId?.let { fid -> uiState.allTargets.firstOrNull { it.id == fid } }
                }
                if (followedTarget != null) {
                    Surface(
                        color = RadarCyan.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, RadarCyan),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onToggleFollowTarget(null) }
                            .testTag("follow_mode_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GpsFixed,
                                contentDescription = "Вимкнути стеження",
                                tint = RadarCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Стеження: ${followedTarget.locationLabel} ✕",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = TacticalPanelBg,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenAnalytics)
                            .testTag("open_analytics_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = "Аналітика та теплова карта",
                                tint = RadarCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Аналітика",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // Небосхил-style Urgent Ballistic Launch Banner
            AnimatedVisibility(
                visible = showUrgentBanner,
                enter = slideInVertically(animationSpec = spring()) { -it } + fadeIn(),
                exit = fadeOut()
            ) {
                urgentBallisticTarget?.let { bt ->
                    val originText = bt.launchOriginLabel?.let { "Пуск з: $it" } ?: "Фіксація пуску БР"
                    val destText = bt.destinationLabel?.let { " • Напрямок: $it" }
                        ?: " • Сектор: ${bt.locationLabel}"
                    Surface(
                        color = Color(0xEC240A10),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, ThreatBallisticRed.copy(alpha = 0.85f)),
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTarget(bt) }
                            .testTag("urgent_ballistic_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(ThreatBallisticRed.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Загроза балістики",
                                        tint = ThreatBallisticRed,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ЗАГРОЗА БАЛІСТИКИ",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = ThreatBallisticRed
                                    )
                                    Text(
                                        text = "$originText$destText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { dismissedUrgentKey = bt.id },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Сховати попередження",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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

        // 3. Bottom Stack: Floating Map Controls (Bottom-Left/Right) + Bottom Dock Card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Bottom-Left: єТривога-style (+ / - pill) + Center / Home circles
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        color = TacticalPanelBg,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle)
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
                                text = String.format(Locale.US, "%.1fx", displayedZoom),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = RadarAmber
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

                    Surface(
                        color = TacticalPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, RadarBorderSubtle)
                    ) {
                        IconButton(
                            onClick = onCenterMap,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("center_map_button")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = stringResource(R.string.action_center_map), tint = TextPrimary)
                        }
                    }

                    if (home.isConfigured) {
                        Surface(
                            color = TacticalPanelBg,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.75f))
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
                }

                // Bottom-Right: Active Threats Drawer, 1-Tap Map Theme, Search + Київ focus
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val hasBallistic = uiState.allTargets.any { it.threatType == ThreatType.BALLISTIC }
                    val drawerAccent = when {
                        hasBallistic -> ThreatBallisticRed
                        uiState.totalTargetUnits > 0 -> ThreatUavAmber
                        else -> RadarCyan
                    }
                    Surface(
                        color = TacticalPanelBg,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.totalTargetUnits > 0) drawerAccent.copy(alpha = 0.72f) else RadarBorderSubtle
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { showThreatsSheet = true }
                            .testTag("active_targets_drawer_button")
                    ) {
                        Column(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Radar,
                                contentDescription = "Список активних цілей та тривог",
                                tint = drawerAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${uiState.totalTargetUnits}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                fontWeight = FontWeight.Bold,
                                color = drawerAccent
                            )
                        }
                    }

                    Surface(
                        color = if (isRulerActive) RadarCyan.copy(alpha = 0.22f) else TacticalPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (isRulerActive) RadarCyan else RadarBorderSubtle)
                    ) {
                        IconButton(
                            onClick = {
                                if (isRulerActive) {
                                    isRulerActive = false
                                    rulerPointA = null
                                    rulerPointB = null
                                } else {
                                    isRulerActive = true
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pvo_ruler_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Straighten,
                                contentDescription = "Тактична лінійка ППО (відстань та азимут)",
                                tint = if (isRulerActive) RadarCyan else TextPrimary
                            )
                        }
                    }

                    Surface(
                        color = TacticalPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, RadarBorderSubtle)
                    ) {
                        IconButton(
                            onClick = { showMapSearch = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("map_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Знайти село або місто", tint = TextPrimary)
                        }
                    }

                    Surface(
                        color = TacticalPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.58f)),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onFocusKyiv)
                            .testTag("kyiv_focus_button")
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Київ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RadarAmber
                            )
                        }
                    }
                }
            }

            // Interactive PVO Tactical Ruler Telemetry Bar (Distance + Azimuth + Flight Times)
            AnimatedVisibility(
                visible = isRulerActive,
                enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                exit = fadeOut()
            ) {
                VirazhRulerBar(
                    pointA = rulerPointA,
                    pointB = rulerPointB,
                    homeCoord = homeCoord,
                    onUseHomeAsA = {
                        if (homeCoord != null) {
                            rulerPointA = homeCoord
                            rulerPointB = null
                        }
                    },
                    onReset = {
                        rulerPointA = null
                        rulerPointB = null
                    },
                    onClose = {
                        isRulerActive = false
                        rulerPointA = null
                        rulerPointB = null
                    }
                )
            }

            // 24h Historical Timeline Playback Scrubber
            AnimatedVisibility(
                visible = uiState.timelineState.isActive,
                enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                exit = fadeOut()
            ) {
                TimelinePlaybackBar(
                    timeline = uiState.timelineState,
                    onTogglePlay = onToggleTimelinePlaying,
                    onSeek = onSeekTimeline,
                    onCycleSpeed = onCycleTimelineSpeed,
                    onClose = onStopTimelinePlayback
                )
            }

            // 4. Bottom Dock: Inspector Cards OR Home Sector Live Summary
            Box(modifier = Modifier.fillMaxWidth()) {
                val hasSelection = uiState.selectedTarget != null ||
                    uiState.selectedCity != null ||
                    uiState.selectedRaion != null ||
                    uiState.selectedOblast != null

                androidx.compose.animation.AnimatedVisibility(
                    visible = hasSelection,
                    enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                    exit = slideOutVertically(animationSpec = spring()) { it } + fadeOut()
                ) {
                    when {
                        uiState.selectedTarget != null -> TargetDetailCard(
                            target = uiState.selectedTarget,
                            homeLocation = home,
                            isFollowed = uiState.followedTargetId == uiState.selectedTarget.id,
                            onToggleFollow = { onToggleFollowTarget(it.id) },
                            onEditTarget = onEditTargetInOperator,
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

    if (showThreatsSheet) {
        ActiveThreatsDrawerSheet(
            targets = uiState.allTargets,
            regionStatuses = uiState.regionStatuses,
            homeLocation = home,
            onJumpToTarget = onJumpToTarget,
            onJumpToOblast = onQuickLocateOblast,
            onDismiss = { showThreatsSheet = false }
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
                LayerSwitchRow("Формуляри цілей (Ц-01..)", layers.showVirazhFormulas) { checked ->
                    onUpdateLayers { it.copy(showVirazhFormulas = checked) }
                }
                LayerSwitchRow("Живий рух цілей на мапі", uiState.settings.animateTargetMotion) { checked ->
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
                LayerSwitchRow("Координатна сітка та річки", layers.showRiversAndGrid) { checked ->
                    onUpdateLayers { it.copy(showRiversAndGrid = checked) }
                }
                LayerSwitchRow("Підсвітка зон тривоги на мапі", layers.showAlertFills) { checked ->
                    onUpdateLayers { it.copy(showAlertFills = checked) }
                }
                LayerSwitchRow("Маршрути (при натисканні) та БР", layers.showTrajectoryVectors) { checked ->
                    onUpdateLayers { it.copy(showTrajectoryVectors = checked) }
                }
                LayerSwitchRow("Конус та проєкція траєкторії попереду", layers.showPredictionCones) { checked ->
                    onUpdateLayers { it.copy(showPredictionCones = checked) }
                }
                LayerSwitchRow("Теплова карта за 7 днів", layers.showWeeklyHeatmap) { checked ->
                    onToggleHeatmap(checked)
                }
            }
        }
    }
}

@Composable
private fun TimelinePlaybackBar(
    timeline: TimelinePlaybackState,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onClose: () -> Unit
) {
    val span = (timeline.windowEndMillis - timeline.windowStartMillis).coerceAtLeast(1L)
    val fraction = ((timeline.timestampMillis - timeline.windowStartMillis).toFloat() / span.toFloat()).coerceIn(0f, 1f)

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.78f)),
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("timeline_playback_bar")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("timeline_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (timeline.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (timeline.isPlaying) "Пауза" else "Відтворити",
                            tint = RadarCyan
                        )
                    }
                    Column {
                        Text(
                            text = "ТАЙМЛАЙН 24 ГОД • ${formatTimeHm(timeline.timestampMillis)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = RadarCyan
                        )
                        Text(
                            text = "${formatTimeHm(timeline.windowStartMillis)} — ${formatTimeHm(timeline.windowEndMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = RadarAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onCycleSpeed)
                            .testTag("timeline_speed_button")
                    ) {
                        Text(
                            text = "${timeline.speedMultiplier}x",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = RadarAmber,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("timeline_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Вийти з таймлайну", tint = TextSecondary)
                    }
                }
            }
            Slider(
                value = fraction,
                onValueChange = { f ->
                    val targetTs = timeline.windowStartMillis + (span * f).toLong()
                    onSeek(targetTs)
                },
                colors = SliderDefaults.colors(
                    thumbColor = RadarCyan,
                    activeTrackColor = RadarCyan,
                    inactiveTrackColor = RadarBorderSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("timeline_slider")
            )
        }
    }
}

@Composable
private fun VirazhRulerBar(
    pointA: LatLon?,
    pointB: LatLon?,
    homeCoord: LatLon?,
    onUseHomeAsA: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit
) {
    val metrics = remember(pointA, pointB) {
        if (pointA != null && pointB != null) {
            val km = GeoMath.distanceKm(pointA, pointB)
            val az = ((GeoMath.bearingDegrees(pointA, pointB).roundToInt() % 360) + 360) % 360
            val dir = compassDirectionShort(az.toFloat())
            val uavMin = ((km / 185.0) * 60.0).roundToInt().coerceAtLeast(1)
            val krMin = ((km / 850.0) * 60.0).roundToInt().coerceAtLeast(1)
            val blsSec = ((km / 3200.0) * 3600.0).roundToInt().coerceAtLeast(1)
            val blsStr = if (blsSec >= 60) "${blsSec / 60}хв ${blsSec % 60}с" else "${blsSec}с"
            Triple(
                "${km.roundToInt()} км • Азимут ${String.format(Locale.US, "%03d°", az)} ($dir)",
                "Підліт: БпЛА ~${uavMin}хв • КР ~${krMin}хв • БЛС ~$blsStr",
                true
            )
        } else null
    }

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.72f)),
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("virazh_ruler_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        metrics != null -> metrics.first
                        pointA == null -> "Лінійка ППО: торкніться точок А і Б"
                        else -> "Точка А зафіксована • торкніться точки Б"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = RadarCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metrics?.second ?: "Вимірювання дальності, азимута та часу підльоту",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pointA == null && homeCoord != null) {
                    TextButton(onClick = onUseHomeAsA) {
                        Text("Від мене", color = RadarGreen, style = MaterialTheme.typography.labelSmall)
                    }
                } else if (pointA != null) {
                    TextButton(onClick = onReset) {
                        Text("Скинути", color = RadarAmber, style = MaterialTheme.typography.labelSmall)
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = "Закрити лінійку", tint = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun PrecisionClockBadge() {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }
    Surface(
        color = RadarSurfaceHighlight.copy(alpha = 0.85f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.42f))
    ) {
        Text(
            text = formatTimeHms(nowMillis),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            fontWeight = FontWeight.SemiBold,
            color = RadarCyan,
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 1.dp)
                .testTag("precision_clock_badge")
        )
    }
}

@Composable
private fun TelemetryBreakdownStrip(uiState: RadarUiState) {
    val breakdown = remember(uiState.allTargets) {
        listOf(
            ThreatType.BALLISTIC,
            ThreatType.CRUISE_MISSILE,
            ThreatType.CAB_GLIDE_BOMB,
            ThreatType.AVIATION,
            ThreatType.UAV,
            ThreatType.RECON_DRONE
        ).mapNotNull { type ->
            val sum = uiState.allTargets.filter { it.threatType == type }.sumOf { it.quantity }
            if (sum > 0) type to sum else null
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (uiState.settings.layers.showAlertFills) {
            Surface(
                color = RadarSurfaceHighlight.copy(alpha = 0.68f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle)
            ) {
                Text(
                    text = "Обл: ${uiState.activeAlertRegionsCount} • Р-н: ${uiState.activeAlertRaionsCount}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = if (uiState.activeAlertRaionsCount > 0) ThreatUavAmber else RadarGreen,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (breakdown.isEmpty()) {
            Text(
                text = "ПОВІТРЯНИЙ ПРОСТІР • МОНІТОРИНГ 24/7",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                color = TextSecondary
            )
        } else {
            breakdown.forEach { (type, units) ->
                Surface(
                    color = type.color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, type.color.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "${type.shortCode} $units",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        fontWeight = FontWeight.Bold,
                        color = type.color,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncAgeChip(
    lastSyncMillis: Long,
    intervalSeconds: Int,
    isAutoActive: Boolean
) {
    var nowMillis by remember(lastSyncMillis) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastSyncMillis) {
        if (lastSyncMillis <= 0L) return@LaunchedEffect
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val label = if (lastSyncMillis <= 0L) {
        "очік."
    } else {
        val elapsedSec = ((nowMillis - lastSyncMillis).coerceAtLeast(0L) / 1000L).toInt()
        when {
            isAutoActive && elapsedSec < intervalSeconds -> {
                val remain = (intervalSeconds - elapsedSec).coerceAtLeast(0)
                "${elapsedSec}с • -${remain}с"
            }
            elapsedSec < 60 -> "${elapsedSec}с"
            else -> "${elapsedSec / 60}хв"
        }
    }
    Surface(
        color = RadarSurfaceHighlight.copy(alpha = 0.85f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            color = TextSecondary,
            modifier = Modifier
                .padding(horizontal = 5.dp, vertical = 1.dp)
                .testTag("sync_age_chip")
        )
    }
}

@Composable
private fun HudCircleAction(
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = if (active) RadarAmber.copy(alpha = 0.22f) else RadarSurfaceHighlight.copy(alpha = 0.78f),
        shape = CircleShape,
        border = BorderStroke(1.dp, if (active) RadarAmber else RadarBorderSubtle)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .testTag(testTag)
        ) {
            content()
        }
    }
}

@Composable
private fun MapLegendCard(onDismiss: () -> Unit) {
    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(18.dp),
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
                Text("Умовні позначення карти", style = MaterialTheme.typography.titleSmall, color = RadarAmber)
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
                LegendDotItem("Тривога / КАБ", ThreatBallisticRed.copy(alpha = 0.75f))
                LegendDotItem("Загроза БпЛА", ThreatUavAmber.copy(alpha = 0.75f))
                LegendDotItem("Проліт / ETA", RadarCyan.copy(alpha = 0.75f))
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
    val relevantCount = remember(uiState.homeRelevantTargets) {
        uiState.homeRelevantTargets.sumOf { it.quantity }
    }
    val alertUpdatedMs = uiState.homeRaionStatus?.lastUpdateMillis?.takeIf { it > 0L }
        ?: uiState.homeOblastStatus?.lastUpdateMillis?.takeIf { it > 0L }
    var nowSecMillis by remember(alertUpdatedMs, sectorState) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(alertUpdatedMs, sectorState) {
        if (home.isConfigured &&
            (sectorState == RegionAlertState.CRITICAL || sectorState == RegionAlertState.WARNING) &&
            alertUpdatedMs != null
        ) {
            while (true) {
                nowSecMillis = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }
    val elapsedClock = if (home.isConfigured &&
        (sectorState == RegionAlertState.CRITICAL || sectorState == RegionAlertState.WARNING) &&
        alertUpdatedMs != null
    ) {
        formatDurationClock(nowSecMillis - alertUpdatedMs)
    } else null
    val durationSuffix = if (elapsedClock != null) " • $elapsedClock" else ""

    val showAlertsUi = uiState.settings.layers.showAlertFills
    val accent = when {
        !home.isConfigured && showAlertsUi && uiState.activeAlertRaionsCount > 0 -> ThreatBallisticRed
        !home.isConfigured -> RadarAmber
        sectorState == RegionAlertState.CRITICAL && showAlertsUi -> ThreatBallisticRed
        sectorState == RegionAlertState.WARNING || etaMin != null -> ThreatUavAmber
        sectorState == RegionAlertState.WATCH -> RadarCyan
        else -> RadarGreen
    }

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.58f)),
        tonalElevation = 8.dp,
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if ((showAlertsUi && sectorState == RegionAlertState.CRITICAL) || sectorState == RegionAlertState.WARNING) {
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
                                !home.isConfigured && showAlertsUi && uiState.activeAlertRaionsCount > 0 ->
                                    "Тривога у ${uiState.activeAlertRaionsCount} районах України"
                                !home.isConfigured ->
                                    "Оберіть ваше місто або район"
                                etaMin != null ->
                                    "${home.displayLabel}: підліт загрози ~$etaMin хв"
                                showAlertsUi && sectorState == RegionAlertState.CRITICAL ->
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
                                    "Загроз у вашому напрямку: $relevantCount • Всього: ${uiState.totalTargetUnits}$durationSuffix"
                                showAlertsUi ->
                                    "По Україні: цілей ${uiState.totalTargetUnits}, тривог у ${uiState.activeAlertRaionsCount} р-нах$durationSuffix"
                                else ->
                                    "По Україні: активних цілей у повітрі ${uiState.totalTargetUnits}"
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
