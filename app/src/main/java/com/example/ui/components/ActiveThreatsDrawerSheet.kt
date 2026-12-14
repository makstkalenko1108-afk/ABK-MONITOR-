package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import kotlin.math.roundToInt

private data class AlertedOblastEntry(
    val oblast: OblastBoundary,
    val status: RegionStatus,
    val severityRank: Int
)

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

    val homeCoord = remember(homeLocation) {
        TargetGeoParser.resolveHomeCoordinate(homeLocation)
    }

    val sortedTargets = remember(targets, homeCoord) {
        targets.sortedWith(
            compareByDescending<RadarTarget> { it.threatType.priority }
                .thenBy { target ->
                    homeCoord?.let { GeoMath.distanceKm(it, target.coordinate) } ?: 9999.0
                }
                .thenByDescending { it.lastSeenMillis }
        )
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
                    Text(
                        text = "Оперативний зріз неба",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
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
                if (sortedTargets.isEmpty()) {
                    EmptyDrawerCard(
                        title = "Повітряних цілей наразі не зафіксовано",
                        subtitle = "Щойно в каналах з'являться траєкторії БпЛА або ракет, вони з'являться тут."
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
                            val raionName = remember(target.raionId) {
                                target.raionId?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
                            }
                            val ageMinutes = ((System.currentTimeMillis() - target.lastSeenMillis).coerceAtLeast(0L) / 60_000L).toInt()
                            val ageLabel = if (ageMinutes <= 0) "щойно" else "$ageMinutes хв тому"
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
                                                        tint = RadarCyan,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = "До нас: $distanceKm км",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily
                                                        ),
                                                        color = RadarCyan
                                                    )
                                                }
                                            }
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
                                            val course = target.destinationLabel?.let { "→ $it" }
                                                ?: target.headingLabel?.let { "Курс: $it" }
                                                ?: "Локальна фіксація"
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
                                                text = "• $ageLabel",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (ageMinutes <= 3) RadarGreen else TextMuted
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
                        subtitle = "Джерело сповіщень про тривоги: @UkraineAlarmSignal"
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
                            val durationMin = updatedMs?.let {
                                ((System.currentTimeMillis() - it).coerceAtLeast(0L) / 60_000L).toInt().coerceAtLeast(1)
                            }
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
                                                if (durationMin != null) {
                                                    append(" • триває $durationMin хв")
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
