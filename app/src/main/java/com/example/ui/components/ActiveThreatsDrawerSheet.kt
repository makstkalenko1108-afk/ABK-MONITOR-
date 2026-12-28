package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.geo.GeoMath
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.model.HomeLocation
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.TargetTurnTrend
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.compassDirectionShort
import com.example.ui.util.formatCoordWgs84
import com.example.ui.util.formatDurationClock
import com.example.ui.util.formatTimeHms
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class AlertedOblastEntry(
    val oblast: OblastBoundary,
    val status: RegionStatus,
    val severityRank: Int
)

private enum class ThreatSortMode(val labelUk: String) {
    PRIORITY("Пріоритет"),
    CLOSEST("Найближчі"),
    NEWEST("Нові"),
    FASTEST("Швидкі"),
    CONFIRMED("Підтв.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveThreatsDrawerSheet(
    targets: List<RadarTarget>,
    regionStatuses: Map<String, RegionStatus>,
    homeLocation: HomeLocation,
    onJumpToTarget: (RadarTarget) -> Unit,
    onJumpToOblast: (OblastBoundary) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedTypeFilter by remember { mutableStateOf<ThreatType?>(null) }
    var sortMode by remember { mutableStateOf(ThreatSortMode.PRIORITY) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val homeCoord = remember(homeLocation) {
        TargetGeoParser.resolveHomeCoordinate(homeLocation)
    }

    val sortedTargets = remember(targets, homeCoord, selectedTypeFilter, sortMode) {
        val filtered = if (selectedTypeFilter == null) targets else targets.filter { it.threatType == selectedTypeFilter }
        when (sortMode) {
            ThreatSortMode.PRIORITY -> filtered.sortedWith(
                compareByDescending<RadarTarget> { it.threatType.priority }
                    .thenBy { target ->
                        homeCoord?.let { GeoMath.distanceKm(it, target.coordinate) } ?: 9999.0
                    }
                    .thenByDescending { it.lastSeenMillis }
            )
            ThreatSortMode.CLOSEST -> filtered.sortedWith(
                compareBy<RadarTarget> { target ->
                    homeCoord?.let { GeoMath.distanceKm(it, target.coordinate) } ?: 9999.0
                }.thenByDescending { it.threatType.priority }
            )
            ThreatSortMode.NEWEST -> filtered.sortedByDescending { it.lastSeenMillis }
            ThreatSortMode.FASTEST -> filtered.sortedByDescending { it.calculatedSpeedKmh }
            ThreatSortMode.CONFIRMED -> filtered.sortedWith(
                compareByDescending<RadarTarget> { it.corroboratingChannels.size }
                    .thenByDescending { it.confidence }
                    .thenByDescending { it.lastSeenMillis }
            )
        }
    }

    val towardHomeCount = remember(targets) {
        targets.count { !it.isDowned && it.turnTrend == TargetTurnTrend.TURNING_TOWARD }
    }

    val totalUnits = remember(targets) { targets.sumOf { it.quantity } }
    val categoryBreakdown = remember(targets) {
        listOf(
            ThreatType.BALLISTIC,
            ThreatType.CRUISE_MISSILE,
            ThreatType.CAB_GLIDE_BOMB,
            ThreatType.AVIATION,
            ThreatType.HELICOPTER,
            ThreatType.REACTIVE_UAV,
            ThreatType.UAV,
            ThreatType.RECON_DRONE
        ).mapNotNull { type ->
            val sum = targets.filter { it.threatType == type }.sumOf { it.quantity }
            if (sum > 0) type to sum else null
        }
    }

    val alertedOblasts = remember(regionStatuses) {
        OblastPolygonsData.oblasts.mapNotNull { ob ->
            val st = regionStatuses[ob.id] ?: return@mapNotNull null
            val rank = when (st.alertState) {
                RegionAlertState.CRITICAL -> 3
                RegionAlertState.WARNING -> 2
                RegionAlertState.WATCH -> 1
                RegionAlertState.CLEAR -> 0
            }
            if (rank == 0) return@mapNotNull null
            AlertedOblastEntry(ob, st, rank)
        }.sortedWith(
            compareByDescending<AlertedOblastEntry> { it.severityRank }
                .thenByDescending { it.status.activeTargetsCount }
                .thenBy { it.oblast.nameUk }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RadarSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Radar,
                        contentDescription = null,
                        tint = RadarAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Оперативний зріз неба",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        val towardPart = if (towardHomeCount > 0) " • На вас: $towardHomeCount" else ""
                        Text(
                            text = "Час: ${formatTimeHms(nowMillis)} • Од.: $totalUnits • Обл.: ${alertedOblasts.size}$towardPart",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = if (towardHomeCount > 0) ThreatUavAmber else RadarCyan
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Закрити",
                        tint = TextSecondary
                    )
                }
            }

            if (categoryBreakdown.isNotEmpty() && selectedTab == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val allSelected = selectedTypeFilter == null
                    Surface(
                        color = if (allSelected) RadarCyan.copy(alpha = 0.22f) else RadarSurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (allSelected) RadarCyan else RadarBorderSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedTypeFilter = null }
                            .testTag("drawer_filter_all")
                    ) {
                        Text(
                            text = "Усі: $totalUnits",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            fontWeight = FontWeight.Bold,
                            color = if (allSelected) TextPrimary else TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    categoryBreakdown.forEach { (type, count) ->
                        val isSelected = selectedTypeFilter == type
                        Surface(
                            color = if (isSelected) type.color.copy(alpha = 0.28f) else type.color.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, type.color.copy(alpha = if (isSelected) 0.9f else 0.44f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedTypeFilter = if (isSelected) null else type }
                                .testTag("drawer_filter_${type.name.lowercase()}")
                        ) {
                            Text(
                                text = "${type.shortCode}: $count",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                fontWeight = FontWeight.Bold,
                                color = type.color,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 2-tab pill selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DrawerTabPill(
                    label = "Цілі в небі (${sortedTargets.size})",
                    selected = selectedTab == 0,
                    accent = RadarAmber,
                    onClick = { selectedTab = 0 },
                    testTag = "drawer_tab_targets",
                    modifier = Modifier.weight(1f)
                )
                DrawerTabPill(
                    label = "Тривоги (${alertedOblasts.size})",
                    selected = selectedTab == 1,
                    accent = ThreatBallisticRed,
                    onClick = { selectedTab = 1 },
                    testTag = "drawer_tab_alerts",
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedTab == 0) {
                if (targets.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Сорт:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        ThreatSortMode.entries.forEach { mode ->
                            val selected = sortMode == mode
                            Surface(
                                color = if (selected) RadarAmber.copy(alpha = 0.22f) else RadarSurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, if (selected) RadarAmber else RadarBorderSubtle),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { sortMode = mode }
                                    .testTag("drawer_sort_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = mode.labelUk,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) TextPrimary else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                if (sortedTargets.isEmpty()) {
                    EmptyDrawerCard(
                        title = if (selectedTypeFilter != null) {
                            "Цілей типу ${selectedTypeFilter?.shortCode} зараз немає"
                        } else {
                            "Повітряних цілей наразі не зафіксовано"
                        },
                        subtitle = if (selectedTypeFilter != null) {
                            "Натисніть «Усі» вище, щоб показати решту цілей."
                        } else {
                            "Щойно в каналах з'являться траєкторії БпЛА або ракет, вони з'являться тут."
                        }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(sortedTargets, key = { it.id }) { target ->
                            val distanceKm = remember(target.coordinate, homeCoord) {
                                homeCoord?.let { GeoMath.distanceKm(it, target.coordinate).roundToInt() }
                            }
                            val etaMinutes = remember(distanceKm, target.calculatedSpeedKmh, target.turnTrend) {
                                if (distanceKm != null && target.calculatedSpeedKmh > 0 && target.turnTrend == TargetTurnTrend.TURNING_TOWARD) {
                                    ((distanceKm / target.calculatedSpeedKmh.toDouble()) * 60.0).roundToInt().coerceAtLeast(1)
                                } else null
                            }
                            val confidencePct = (target.confidence * 100f).roundToInt().coerceIn(1, 99)
                            val corroborated = target.corroboratingChannels.size >= 2
                            val raionName = remember(target.raionId) {
                                target.raionId?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
                            }
                            val ageClock = formatDurationClock(nowMillis - target.lastSeenMillis)
                            val isFresh = (nowMillis - target.lastSeenMillis) <= 180_000L
                            val accent = target.threatType.color

                            Surface(
                                color = RadarSurfaceElevated,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.48f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        onJumpToTarget(target)
                                        onDismiss()
                                    }
                                    .testTag("drawer_target_item_${target.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                color = accent.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(7.dp),
                                                border = BorderStroke(1.dp, accent.copy(alpha = 0.52f))
                                            ) {
                                                val qty = if (target.quantity > 1) " ×${target.quantity}" else ""
                                                Text(
                                                    text = "${target.threatType.labelRu}$qty",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = accent,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (distanceKm != null) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Straighten,
                                                        contentDescription = null,
                                                        tint = if (etaMinutes != null) ThreatUavAmber else RadarCyan,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = if (etaMinutes != null) "$distanceKm км · ~${etaMinutes}хв" else "$distanceKm км",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily
                                                        ),
                                                        fontWeight = if (etaMinutes != null) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (etaMinutes != null) ThreatUavAmber else RadarCyan
                                                    )
                                                }
                                            }
                                            if (target.turnTrend == TargetTurnTrend.TURNING_TOWARD && !target.isDowned) {
                                                Surface(
                                                    color = ThreatBallisticRed.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(6.dp),
                                                    border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.55f))
                                                ) {
                                                    Text(
                                                        text = "▲ НА ВАС",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily
                                                        ),
                                                        fontWeight = FontWeight.Bold,
                                                        color = ThreatBallisticRed,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            val srcColor = if (target.sourceKind == com.example.data.model.TargetSourceKind.ADMIN_HUMAN) RadarGreen else RadarCyan
                                            Surface(
                                                color = srcColor.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(1.dp, srcColor.copy(alpha = 0.42f))
                                            ) {
                                                Text(
                                                    text = target.sourceKind.badgeShort,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily
                                                    ),
                                                    color = srcColor,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                            if (target.isFalling) {
                                                Text(
                                                    text = "• ПАДАЄ!",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily
                                                    ),
                                                    fontWeight = FontWeight.Bold,
                                                    color = ThreatUavAmber
                                                )
                                            } else if (target.isDowned) {
                                                Text(
                                                    text = "• ЗБИТО?",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily
                                                    ),
                                                    fontWeight = FontWeight.Bold,
                                                    color = ThreatBallisticRed
                                                )
                                            }
                                            val altMeters = target.effectiveAltitudeMeters
                                            val altShort = if (altMeters >= 1000) "${altMeters / 1000}км" else "${altMeters}м"
                                            Text(
                                                text = if (target.calculatedSpeedKmh > 0) {
                                                    "~${target.calculatedSpeedKmh} км/г • $altShort"
                                                } else altShort,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = TextMuted
                                            )
                                        }
                                        Text(
                                            text = buildString {
                                                append(target.locationLabel)
                                                if (!raionName.isNullOrBlank() && !target.locationLabel.contains(raionName, ignoreCase = true)) {
                                                    append(" ($raionName)")
                                                }
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val course = when {
                                                target.destinationLabel != null -> "→ ${target.destinationLabel}"
                                                target.headingDegrees != null -> {
                                                    val deg = ((target.headingDegrees % 360f) + 360f) % 360f
                                                    "${deg.roundToInt()}° (${compassDirectionShort(deg)})"
                                                }
                                                target.headingLabel != null -> "Курс: ${target.headingLabel}"
                                                else -> formatCoordWgs84(target.coordinate.lat, target.coordinate.lon)
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                modifier = Modifier.weight(1f, fill = false)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Explore,
                                                    contentDescription = null,
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = course,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = if (corroborated) {
                                                    "• ✓ $confidencePct% (${target.corroboratingChannels.size} кан.)"
                                                } else {
                                                    "• $confidencePct%"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = if (corroborated) RadarGreen else TextMuted
                                            )
                                            Text(
                                                text = "• $ageClock",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                color = if (isFresh) RadarGreen else TextMuted
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Default.MyLocation,
                                        contentDescription = "Показати на мапі",
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                if (alertedOblasts.isEmpty()) {
                    EmptyDrawerCard(
                        title = "В областях України наразі чисто",
                        subtitle = "Пріоритет: офіційний API (alerts.in.ua / UkraineAlarm) + ранній сигнал TG"
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(alertedOblasts, key = { it.oblast.id }) { item ->
                            val status = item.status
                            val accent = when (status.alertState) {
                                RegionAlertState.CRITICAL -> ThreatBallisticRed
                                RegionAlertState.WARNING -> ThreatUavAmber
                                RegionAlertState.WATCH -> RadarCyan
                                RegionAlertState.CLEAR -> RadarGreen
                            }
                            val updatedMs = status.lastUpdateMillis.takeIf { it > 0L }
                            val durationClock = updatedMs?.let { formatDurationClock(nowMillis - it) }
                            Surface(
                                color = RadarSurfaceElevated,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.52f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        onJumpToOblast(item.oblast)
                                        onDismiss()
                                    }
                                    .testTag("drawer_alert_item_${item.oblast.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(accent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.oblast.nameUk,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val subtitle = buildString {
                                                append(status.alertState.labelRu)
                                                if (status.activeTargetsCount > 0) {
                                                    append(" • цілей: ${status.activeTargetsCount}")
                                                }
                                                if (durationClock != null) {
                                                    append(" • $durationClock")
                                                }
                                            }
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Default.MyLocation,
                                        contentDescription = "Показати область",
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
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
private fun DrawerTabPill(
    label: String,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.18f) else RadarSurfaceHighlight,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) accent else RadarBorderSubtle),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyDrawerCard(title: String, subtitle: String) {
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = RadarGreen,
                modifier = Modifier.size(24.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}
