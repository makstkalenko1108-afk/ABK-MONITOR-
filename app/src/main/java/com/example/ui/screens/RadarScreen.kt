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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarBorder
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
import androidx.compose.runtime.key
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityTier
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.model.HomeLocation
import com.example.data.model.MapLayersConfig
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.ThreatType
import com.example.data.repository.ChatRepository
import com.example.data.telegram.TargetGeoParser
import com.example.ui.ChatStreamState
import com.example.ui.ChatViewModel
import com.example.ui.RadarUiState
import com.example.ui.auth.authStateFlow
import com.example.ui.components.HomeLocationPickerSheet
import com.example.ui.components.RadarMapCanvas
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarBorderBright
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TacticalCoordBg
import com.example.ui.theme.TacticalCoordBorder
import com.example.ui.theme.TacticalPanelBg
import com.example.ui.theme.TacticalPanelBorderRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAlertYellow
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
    onShareTargetToChat: (RadarTarget) -> Unit = {},
    onOpenChat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var currentZoom by remember { mutableFloatStateOf(1.04f) }
    var zoomTrigger by remember { mutableFloatStateOf(0f) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showHomePicker by remember { mutableStateOf(false) }
    var showMapSearch by remember { mutableStateOf(false) }

    val home = uiState.homeLocation
    val homeColor = when (uiState.homeSectorAlertState) {
        RegionAlertState.CRITICAL -> ThreatBallisticRed
        RegionAlertState.WARNING -> ThreatUavAmber
        RegionAlertState.WATCH -> ThreatAlertYellow
        RegionAlertState.CLEAR -> if (home.isConfigured) RadarGreen else RadarCyan
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-Bleed Vector Map Canvas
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

        // Subtle Top & Bottom Atmospheric Scrims for HUD Readability
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(RadarDeepBg.copy(alpha = 0.78f), Color.Transparent)
                    )
                )
        )

        // 2. Obsidian Glass Cockpit Header + Home Sector Bar + Filter Pills
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = RadarSurface.copy(alpha = 0.90f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, RadarBorderBright.copy(alpha = 0.75f)),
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
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, RadarCyan.copy(alpha = 0.8f), CircleShape)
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
                                Spacer(modifier = Modifier.width(6.dp))
                                val skyClear = uiState.totalTargetUnits == 0 && uiState.activeAlertRaionsCount == 0
                                Surface(
                                    color = if (skyClear) TacticalCoordBg else ThreatBallisticRed.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(4.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (skyClear) TacticalCoordBorder else TacticalPanelBorderRed
                                    )
                                ) {
                                    Text(
                                        text = if (skyClear) "ЧИСТЕ НЕБО" else "АКТИВНО: ${uiState.totalTargetUnits}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = if (skyClear) RadarGreen else Color(0xFFFCA5A5),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (uiState.settings.isDemoMode) {
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Surface(
                                        color = ThreatUavAmber.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(4.dp),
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
                            Text(
                                text = "Цілі: ${uiState.totalTargetUnits} • Тривог: ${uiState.activeAlertRaionsCount} р-нів • $timeStr",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = RadarSurfaceHighlight.copy(alpha = 0.7f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, RadarBorderSubtle)
                            ) {
                                IconButton(
                                    onClick = { showLayersSheet = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .testTag("layers_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Layers,
                                        contentDescription = stringResource(R.string.action_layers),
                                        tint = RadarCyan,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Surface(
                                color = RadarSurfaceHighlight.copy(alpha = 0.7f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, RadarBorderSubtle)
                            ) {
                                IconButton(
                                    onClick = onRefresh,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .testTag("refresh_radar_button")
                                ) {
                                    if (uiState.isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = RadarCyan,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = stringResource(R.string.action_refresh),
                                            tint = RadarCyan,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.7f), thickness = 1.dp)

                    // Interactive Home Sector Selector Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showHomePicker = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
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
                                    "Моє місто / район: не обрано (вся Україна)"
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

            // Sleek Floating Threat Filter Pills
            val filterTypes = listOf(
                null to "Усі (${uiState.allTargets.size})",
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
                    Surface(
                        color = if (selected) accent.copy(alpha = 0.22f) else RadarSurface.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) accent else RadarBorderSubtle
                        ),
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
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) TextPrimary else TextSecondary
                            )
                        }
                    }
                }
            }

            // Compact Red / Yellow Alert Legend Pill
            Surface(
                color = RadarSurface.copy(alpha = 0.80f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle.copy(alpha = 0.85f)),
                modifier = Modifier.testTag("map_alert_legend_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(ThreatBallisticRed)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Червона — тривога/ракета",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(ThreatUavAmber)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Жовта — БпЛА/курс",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Floating Top-Left Tactical Terminal Inspector (shown when a target marker is tapped)
            val selectedTarget = uiState.selectedTarget
            AnimatedVisibility(
                visible = selectedTarget != null,
                enter = fadeIn() + slideInVertically(animationSpec = spring()) { -it / 4 },
                exit = fadeOut() + slideOutVertically(animationSpec = spring()) { -it / 4 }
            ) {
                if (selectedTarget != null) {
                    TargetDetailCard(
                        target = selectedTarget,
                        homeLocation = home,
                        onShareToChat = { onShareTargetToChat(selectedTarget) },
                        onClose = onClearSelection,
                        modifier = Modifier.widthIn(max = 315.dp)
                    )
                }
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

        val hasBottomDetail = uiState.selectedCity != null ||
            uiState.selectedRaion != null ||
            uiState.selectedOblast != null

        // 3b. Translucent Live Mini-Chat Feed Overlay above Bottom Dock (left of Coordinate HUD)
        if (!hasBottomDetail) {
            RadarLiveChatOverlay(
                onOpenChat = onOpenChat,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 92.dp, end = 166.dp)
            )
        }

        // 4. Bottom Dock: Regional Inspector Cards OR Home Sector Live Summary
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            AnimatedVisibility(
                visible = hasBottomDetail,
                enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                exit = slideOutVertically(animationSpec = spring()) { it } + fadeOut()
            ) {
                when {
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

            if (!hasBottomDetail) {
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
                LayerSwitchRow("Живий рух цілей по точках", uiState.settings.animateTargetMotion) { checked ->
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
        sectorState == RegionAlertState.WATCH -> ThreatAlertYellow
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
                                    "Щоб отримувати сповіщення лише для вашого сектора, а не інших міст"
                                relevantCount > 0 ->
                                    "Загроз у вашому напрямку: $relevantCount • Всього по країні: ${uiState.totalTargetUnits}"
                                else ->
                                    "Всього по Україні: цілей ${uiState.totalTargetUnits}, тривог у ${uiState.activeAlertRaionsCount} р-нах"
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

@Composable
private fun RadarLiveChatOverlay(
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val user = currentUser
        if (user != null) {
            key(user.uid) {
                val chatViewModel: ChatViewModel = viewModel(
                    key = "radar_mini_${user.uid}",
                    factory = viewModelFactory {
                        initializer {
                            ChatViewModel(
                                repository = ChatRepository(context.applicationContext),
                                currentUserId = user.uid,
                                currentUserName = user.displayName?.takeIf { it.isNotBlank() } ?: "Спостерігач"
                            )
                        }
                    }
                )
                val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
                val recentMessages = when (val stream = chatState.streamState) {
                    is ChatStreamState.Ready -> stream.messages.takeLast(2)
                    else -> emptyList()
                }
                recentMessages.forEach { msg ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x9E090D0E))
                            .clickable(onClick = onOpenChat)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${msg.senderName}: ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RadarCyan,
                            maxLines = 1
                        )
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Surface(
            color = Color(0xB8111517),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, RadarBorderSubtle.copy(alpha = 0.85f)),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onOpenChat)
                .testTag("radar_open_chat_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Forum,
                    contentDescription = "Відкрити чат",
                    tint = RadarCyan,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (user != null) "Напиши щось..." else "Напиши щось... • Чат",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TargetDetailCard(
    target: RadarTarget,
    homeLocation: HomeLocation,
    onShareToChat: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(target.lastSeenMillis))
    val raionName = target.raionId?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
    val relevance = remember(target, homeLocation) {
        if (homeLocation.isConfigured) TargetGeoParser.evaluateHomeRelevance(target, homeLocation) else null
    }
    val borderColor = if (target.threatType == ThreatType.UAV) TacticalPanelBorderRed else target.threatType.color
    val monoBody = MaterialTheme.typography.bodySmall.copy(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
    val titleLabel = when {
        target.threatType == ThreatType.UAV && target.quantity > 1 -> "Група БпЛА (${target.quantity}+)"
        target.quantity > 1 -> "${target.threatType.labelRu} (${target.quantity}+)"
        else -> target.threatType.labelRu
    }

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.2.dp, borderColor),
        tonalElevation = 8.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(start = 11.dp, end = 6.dp, top = 6.dp, bottom = 9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = titleLabel,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .testTag("close_target_inspector_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = if (raionName != null && !target.locationLabel.contains(raionName, ignoreCase = true)) {
                    "${target.locationLabel} ($raionName)"
                } else target.locationLabel,
                style = monoBody,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = String.format(Locale.US, "Координати: %.4f, %.4f", target.coordinate.lat, target.coordinate.lon),
                style = monoBody,
                color = TextPrimary
            )
            val courseText = target.headingDegrees?.let { "${it.toInt()}°" } ?: target.headingLabel ?: "—"
            Text(
                text = "Курс: $courseText",
                style = monoBody,
                color = TextPrimary
            )
            if (target.estimatedSpeedKmh > 0) {
                Text(
                    text = "Швидкість: ~${target.estimatedSpeedKmh} км/год (${target.speedSourceLabel})",
                    style = monoBody,
                    color = ThreatUavAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Джерел: ${target.corroboratingChannels.size.coerceAtLeast(1)}",
                style = monoBody,
                color = TextPrimary
            )
            Text(
                text = "Оновлено: $timeStr",
                style = monoBody,
                color = TextPrimary
            )

            if (relevance != null && homeLocation.isConfigured) {
                Spacer(modifier = Modifier.height(4.dp))
                val relColor = if (relevance.isRelevant) ThreatBallisticRed else RadarGreen
                Text(
                    text = if (relevance.isRelevant) {
                        "${homeLocation.displayLabel}: ${relevance.reasonRu ?: "загроза сектору"}"
                    } else {
                        "Для ${homeLocation.displayLabel}: повз сектор"
                    },
                    style = monoBody.copy(fontSize = 10.sp),
                    color = relColor
                )
            }

            if (target.nextApproachingTimeMillis != null && target.nextApproachingEtaMinutes != null) {
                val etaClock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(target.nextApproachingTimeMillis))
                Text(
                    text = "Підліт (${target.nextApproachingRegionLabel ?: "далі"}): ~$etaClock (${target.nextApproachingEtaMinutes} хв)",
                    style = monoBody.copy(fontSize = 10.sp),
                    color = ThreatUavAmber
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = TacticalPanelBorderRed.copy(alpha = 0.45f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = target.latestSummary,
                style = monoBody,
                color = TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 5.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Підтверджень: ${target.corroboratingChannels.size.coerceAtLeast(1)}.",
                    style = monoBody,
                    color = TextSecondary
                )
                Surface(
                    color = RadarCyan.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onShareToChat)
                        .testTag("share_target_to_chat_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Forum,
                            contentDescription = "В чат",
                            tint = RadarCyan,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "В чат",
                            style = monoBody.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                            color = RadarCyan
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CityDetailCard(
    city: CityBoundary,
    targetsInCity: List<RadarTarget>,
    raionStatus: RaionStatus?,
    isHomeCity: Boolean,
    isWatchlisted: Boolean,
    onSetAsHome: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onClose: () -> Unit
) {
    val oblast = OblastPolygonsData.findOblastById(city.oblastId)
    val raion = RaionBoundariesData.findRaionById(city.raionId)
    val kindLabel = if (city.tier == CityTier.VILLAGE) "Село" else "Населений пункт"
    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.96f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, if (isHomeCity) RadarGreen else RadarCyan),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(city.nameUk, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "$kindLabel • ${raion?.nameUk ?: ""} • ${oblast?.nameUk ?: ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val etaText = if (targetsInCity.isEmpty() && raionStatus?.estimatedAlertStartMillis != null && raionStatus.etaMinutes != null) {
                        val etaClock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(raionStatus.estimatedAlertStartMillis))
                        " • Розрах. тривога в районі: ~$etaClock (${raionStatus.etaMinutes} хв)"
                    } else ""
                    Text(
                        text = if (targetsInCity.isEmpty()) {
                            "Прямих цілей немає$etaText"
                        } else {
                            "Активні цілі у секторі: ${targetsInCity.sumOf { it.quantity }}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            targetsInCity.isNotEmpty() -> ThreatBallisticRed
                            etaText.isNotEmpty() -> ThreatUavAmber
                            else -> RadarGreen
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row {
                    IconButton(onClick = onToggleWatchlist, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "В обране",
                            tint = if (isWatchlisted) ThreatUavAmber else TextSecondary
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = TextSecondary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = (if (isHomeCity) RadarGreen else RadarCyan).copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, (if (isHomeCity) RadarGreen else RadarCyan).copy(alpha = 0.55f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSetAsHome)
                    .testTag("set_home_city_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationCity,
                        contentDescription = null,
                        tint = if (isHomeCity) RadarGreen else RadarCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHomeCity) "Обрано як ваше місто" else "Зробити моїм містом",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isHomeCity) RadarGreen else RadarCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun RaionDetailCard(
    raion: RaionBoundary,
    status: RaionStatus?,
    isHomeRaion: Boolean,
    isWatchlisted: Boolean,
    onSetAsHome: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onClose: () -> Unit
) {
    val oblast = OblastPolygonsData.findOblastById(raion.oblastId)
    val alertState = status?.alertState ?: RegionAlertState.CLEAR
    val targetsCount = status?.activeTargetsCount ?: 0
    val statusColor = when (alertState) {
        RegionAlertState.CRITICAL -> ThreatBallisticRed
        RegionAlertState.WARNING -> ThreatUavAmber
        RegionAlertState.WATCH -> ThreatAlertYellow
        RegionAlertState.CLEAR -> RadarGreen
    }
    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.96f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, statusColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(raion.nameUk, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = oblast?.nameUk.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Тривога району: ${alertState.labelRu} • Цілей: $targetsCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (status?.estimatedAlertStartMillis != null && status.etaMinutes != null) {
                        val etaClock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(status.estimatedAlertStartMillis))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Розрах. час початку тривоги: ~$etaClock (через ${status.etaMinutes} хв) — ${status.approachingThreat?.labelRu ?: "загроза"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ThreatUavAmber
                        )
                    }
                }
                Row {
                    IconButton(onClick = onToggleWatchlist, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "В обране",
                            tint = if (isWatchlisted) ThreatUavAmber else TextSecondary
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = TextSecondary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = (if (isHomeRaion) RadarGreen else RadarCyan).copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, (if (isHomeRaion) RadarGreen else RadarCyan).copy(alpha = 0.55f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSetAsHome)
                    .testTag("set_home_raion_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        tint = if (isHomeRaion) RadarGreen else RadarCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHomeRaion) "Обрано як ваш район" else "Зробити моїм районом",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isHomeRaion) RadarGreen else RadarCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun OblastDetailCard(
    oblast: OblastBoundary,
    status: RegionStatus?,
    isHomeOblast: Boolean,
    isWatchlisted: Boolean,
    onSetAsHome: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onClose: () -> Unit
) {
    val alertState = status?.alertState ?: RegionAlertState.CLEAR
    val targetsCount = status?.activeTargetsCount ?: 0
    val statusColor = when (alertState) {
        RegionAlertState.CRITICAL -> ThreatBallisticRed
        RegionAlertState.WARNING -> ThreatUavAmber
        RegionAlertState.WATCH -> ThreatAlertYellow
        RegionAlertState.CLEAR -> RadarGreen
    }
    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.96f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, statusColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(oblast.nameUk, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text("Центр: ${oblast.capitalName} • Код: ${oblast.shortCode}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("${alertState.labelRu} • Цілей: $targetsCount", style = MaterialTheme.typography.labelMedium, color = statusColor)
                    if (status?.estimatedAlertStartMillis != null && status.etaMinutes != null) {
                        val etaClock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(status.estimatedAlertStartMillis))
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Розрах. час початку тривоги: ~$etaClock (через ${status.etaMinutes} хв)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ThreatUavAmber
                        )
                    }
                }
                Row {
                    IconButton(onClick = onToggleWatchlist, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "В обране",
                            tint = if (isWatchlisted) ThreatUavAmber else TextSecondary
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = TextSecondary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = (if (isHomeOblast) RadarGreen else RadarCyan).copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, (if (isHomeOblast) RadarGreen else RadarCyan).copy(alpha = 0.55f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSetAsHome)
                    .testTag("set_home_oblast_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = null,
                        tint = if (isHomeOblast) RadarGreen else RadarCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHomeOblast) "Обрано як вашу область" else "Зробити моєю областю",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isHomeOblast) RadarGreen else RadarCyan
                    )
                }
            }
        }
    }
}
