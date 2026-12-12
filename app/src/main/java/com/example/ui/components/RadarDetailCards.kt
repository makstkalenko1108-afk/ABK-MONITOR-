package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityTier
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.model.HomeLocation
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.telegram.TargetGeoParser
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TargetDetailCard(
    target: RadarTarget,
    homeLocation: HomeLocation,
    onShareToChat: (RadarTarget) -> Unit,
    onClose: () -> Unit
) {
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(target.lastSeenMillis))
    val confPct = (target.confidence * 100).toInt()
    val raionName = target.raionId?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
    val relevance = remember(target, homeLocation) {
        if (homeLocation.isConfigured) TargetGeoParser.evaluateHomeRelevance(target, homeLocation) else null
    }

    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.96f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, target.threatType.color),
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(target.threatType.color))
            Column(modifier = Modifier.padding(14.dp).weight(1f)) {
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = RadarCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onShareToChat(target) }
                                .testTag("share_target_to_chat_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forum,
                                    contentDescription = "Обговорити в чаті",
                                    tint = RadarCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "У чат",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RadarCyan
                                )
                            }
                        }
                        IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = TextSecondary)
                        }
                    }
                }

                if (relevance != null && homeLocation.isConfigured) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val relColor = if (relevance.isRelevant) ThreatBallisticRed else RadarGreen
                    Surface(
                        color = relColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, relColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (relevance.isRelevant) {
                                "${homeLocation.displayLabel}: ${relevance.reasonRu ?: "загроза сектору"}"
                            } else {
                                "Для ${homeLocation.displayLabel}: загроза повз ваш сектор"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = relColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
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
                    Text("Точність: $confPct%", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Text(timeStr, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                }

                if (raionName != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    val speedSuffix = if (target.threatType.estimatedSpeedKmh > 0) {
                        " • Швидкість ~${target.threatType.estimatedSpeedKmh} км/год"
                    } else ""
                    Text("Район: $raionName$speedSuffix", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }

                if (target.waypointLabels.size >= 2) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Маршрут по точках: ${target.waypointLabels.joinToString(" → ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarCyan,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (target.nextApproachingTimeMillis != null && target.nextApproachingEtaMinutes != null) {
                    val etaClock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(target.nextApproachingTimeMillis))
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = ThreatUavAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = ThreatUavAmber, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Розрах. тривога (${target.nextApproachingRegionLabel ?: "наступний район"}): ~$etaClock (${target.nextApproachingEtaMinutes} хв)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ThreatUavAmber
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = target.latestSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary.copy(alpha = 0.9f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (target.matchedKeywords.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "Ключі: ${target.matchedKeywords.joinToString(" • ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ThreatUavAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                val sourcesLabel = if (target.corroboratingChannels.isNotEmpty()) {
                    target.corroboratingChannels.joinToString(", ") { "@$it" }
                } else {
                    "@abk_monitor"
                }
                Text(
                    text = "Джерело: $sourcesLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = RadarCyan.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun CityDetailCard(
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
fun RaionDetailCard(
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
        RegionAlertState.WATCH -> RadarCyan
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
fun OblastDetailCard(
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
        RegionAlertState.WATCH -> RadarCyan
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
