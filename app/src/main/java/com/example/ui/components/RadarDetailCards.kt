package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.CityTier
import com.example.data.geo.GeoMath
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.OsmShelterPoint
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.model.HomeLocation
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.SavedPlace
import com.example.data.model.TargetSourceKind
import com.example.data.model.TargetTurnTrend
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIsLightTheme
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TacticalPanelBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.compassDirectionShort
import com.example.ui.util.formatCoordWgs84
import com.example.ui.util.formatDurationClock
import com.example.ui.util.formatTimeHm
import com.example.ui.util.formatTimeHms
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun TargetDetailCard(
    target: RadarTarget,
    homeLocation: HomeLocation,
    customAlertRadiusKm: Int = 35,
    savedPlaces: List<SavedPlace> = emptyList(),
    isFollowed: Boolean = false,
    isSuperadmin: Boolean = false,
    isAiForecasting: Boolean = false,
    onToggleFollow: (RadarTarget) -> Unit = {},
    onEditTarget: (RadarTarget) -> Unit = {},
    onShareToChat: (RadarTarget) -> Unit,
    onForecastWithAi: (RadarTarget) -> Unit = {},
    onReportMapError: (RadarTarget) -> Unit = {},
    onSoftDeleteTarget: (RadarTarget) -> Unit = {},
    onMarkAsNotTarget: (RadarTarget) -> Unit = {},
    colorblindMode: Boolean = false,
    onClose: () -> Unit
) {
    val isLight = LocalIsLightTheme.current
    val cs = MaterialTheme.colorScheme
    var isExpanded by remember(target.id) { mutableStateOf(false) }
    var nowMillis by remember(target.id) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(target.id) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val timeStrHms = remember(target.lastSeenMillis) { formatTimeHms(target.lastSeenMillis) }
    val ageClock = formatDurationClock(nowMillis - target.lastSeenMillis)
    val confPct = (target.confidence * 100).toInt()
    val raionName = remember(target.raionId) {
        target.raionId?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
    }
    val oblastName = remember(target.oblastId) {
        target.oblastId?.let { OblastPolygonsData.findOblastById(it)?.nameUk }
    }
    val relevance = remember(target, homeLocation, customAlertRadiusKm) {
        if (homeLocation.isConfigured) TargetGeoParser.evaluateHomeRelevance(target, homeLocation, customAlertRadiusKm) else null
    }
    val distanceAndBearing = remember(target.coordinate, homeLocation) {
        TargetGeoParser.resolveHomeCoordinate(homeLocation)?.let { homeCoord ->
            val km = GeoMath.distanceKm(homeCoord, target.coordinate).roundToInt()
            val az = ((GeoMath.bearingDegrees(homeCoord, target.coordinate).roundToInt() % 360) + 360) % 360
            km to az
        }
    }
    val placeEtas = remember(target.coordinate, target.calculatedSpeedKmh, savedPlaces) {
        val spd = target.calculatedSpeedKmh.coerceAtLeast(120)
        savedPlaces.mapNotNull { sp ->
            val coord = TargetGeoParser.resolveHomeCoordinate(
                HomeLocation(sp.cityId, sp.raionId, sp.oblastId, sp.label)
            ) ?: return@mapNotNull null
            val km = GeoMath.distanceKm(coord, target.coordinate).roundToInt()
            val eta = ((km.toDouble() / spd) * 60.0).roundToInt().coerceAtLeast(1)
            Triple(sp.label, km, eta)
        }
    }
    val nearestSettlement = remember(target.coordinate) {
        CityGazetteerData.cities
            .minByOrNull { GeoMath.distanceKm(target.coordinate, it.center) }
            ?.let { city ->
                city.nameUk to GeoMath.distanceKm(target.coordinate, city.center).roundToInt()
            }
    }
    val wgs84 = remember(target.coordinate) {
        formatCoordWgs84(target.coordinate.lat, target.coordinate.lon)
    }
    val accent = resolveThreatColor(target.threatType, colorblindMode)
    val sheetBg = if (isLight) cs.surface.copy(alpha = 0.96f) else TacticalPanelBg.copy(alpha = 0.96f)
    val primaryText = cs.onSurface
    val secondaryText = cs.onSurfaceVariant

    Surface(
        color = sheetBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.58f)),
        tonalElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("target_detail_sheet")
            .pointerInput(target.id, isExpanded) {
                var accumDrag = 0f
                detectVerticalDragGestures(
                    onDragStart = { accumDrag = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        accumDrag += dragAmount
                    },
                    onDragEnd = {
                        when {
                            accumDrag < -44f -> isExpanded = true
                            accumDrag > 52f && isExpanded -> isExpanded = false
                            accumDrag > 68f && !isExpanded -> onClose()
                        }
                        accumDrag = 0f
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .then(if (isExpanded) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Swipe/tap handle pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded }
                    .padding(vertical = 4.dp)
                    .testTag("target_sheet_handle"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(cs.outline.copy(alpha = 0.72f))
                )
            }

            // Compact Header Row (always visible — keeps map & target unobstructed!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isExpanded = !isExpanded }
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val cardThreatType = if (target.threatType == ThreatType.UAV && target.isReactiveUav) {
                            ThreatType.REACTIVE_UAV
                        } else {
                            target.threatType
                        }
                        val cardSpriteHint = remember(target.latestSummary, target.matchedKeywords) {
                            if (target.matchedKeywords.isEmpty()) target.latestSummary
                            else "${target.latestSummary} ${target.matchedKeywords.joinToString(" ")}"
                        }
                        TargetLegendGlyph(
                            threatType = cardThreatType,
                            colorblindMode = colorblindMode,
                            isLightSurface = isLight,
                            isUnconfirmed = target.isUnconfirmed,
                            headingDeg = target.headingDegrees ?: 0f,
                            glyphSize = 30.dp,
                            spriteHintText = cardSpriteHint
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (target.quantity > 1) "${target.threatType.labelRu} ×${target.quantity}" else target.threatType.labelRu,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = target.locationLabel.ifBlank { listOfNotNull(raionName, oblastName).joinToString(" • ") },
                            style = MaterialTheme.typography.bodySmall,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val kyivTime = remember(target.lastSeenMillis) {
                            com.example.data.geo.TargetAccuracyEngine.formatKyivHms(target.lastSeenMillis)
                        }
                        val confirmations = target.corroboratingChannels.size.coerceAtLeast(1)
                        val zoneKm = target.precisionRadiusKm.roundToInt()
                        Text(
                            text = "${target.trackStateLabelUk} • ±${zoneKm} км • $confirmations підтв. • $kyivTime (Київ)",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("target_state_summary_line")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val sourceAccent = if (target.sourceKind == TargetSourceKind.ADMIN_HUMAN) RadarGreen else RadarCyan
                    Surface(
                        color = sourceAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, sourceAccent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (target.sourceKind == TargetSourceKind.ADMIN_HUMAN) Icons.Default.Person else Icons.Default.SmartToy,
                                contentDescription = target.sourceKind.labelUk,
                                tint = sourceAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = target.sourceKind.labelUk,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = sourceAccent
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = secondaryText
                        )
                    }
                }
            }

            // Compact 1-line aviation/plotter metrics (Alt • Heading+Cardinal • Speed • Source Confidence • Last Time)
            val altMetersPeek = target.effectiveAltitudeMeters
            val altShortPeek = if (altMetersPeek >= 1000) "${String.format(java.util.Locale.US, "%.1f", altMetersPeek / 1000f)} км" else "$altMetersPeek м"
            val hdgShortPeek = remember(target.headingDegrees) {
                com.example.data.geo.TargetAccuracyEngine.formatTacticalHeading(target.headingDegrees)
            }
            val spdShortPeek = if (target.calculatedSpeedKmh > 0) "${target.calculatedSpeedKmh} км/год" else "—"
            val confirmationsPeek = target.corroboratingChannels.size.coerceAtLeast(1)
            val isStalePeek = target.status == com.example.data.model.TrackStatus.STALE
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryChip(Icons.Default.Height, altShortPeek, RadarCyan, mono = true)
                TelemetryChip(Icons.Default.Explore, hdgShortPeek, accent, mono = true)
                TelemetryChip(Icons.Default.Speed, spdShortPeek, primaryText, mono = true)
                target.waveNumber?.let { waveNum ->
                    TelemetryChip(
                        icon = Icons.Default.Waves,
                        text = "ХВИЛЯ $waveNum",
                        accent = RadarAmber,
                        mono = true
                    )
                }
                if (target.isDirectionOnlyArrow) {
                    TelemetryChip(
                        icon = Icons.Default.Explore,
                        text = "НАПРЯМОК",
                        accent = RadarCyan,
                        mono = true
                    )
                }
                val statusColor = when {
                    isStalePeek -> ThreatUavAmber
                    confirmationsPeek >= 2 -> RadarGreen
                    target.isUnconfirmed -> ThreatUavAmber
                    else -> RadarCyan
                }
                val statusLabel = com.example.data.geo.TargetAccuracyEngine.formatSourceConfidenceTag(
                    corroboratingCount = confirmationsPeek,
                    isUnconfirmed = target.isUnconfirmed,
                    isStale = isStalePeek
                )
                TelemetryChip(
                    icon = Icons.Default.Verified,
                    text = statusLabel,
                    accent = statusColor,
                    mono = true
                )
                TelemetryChip(Icons.Default.Schedule, "$timeStrHms ($ageClock)", secondaryText, mono = true)
            }

            // Expandable full details + route history + actions
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                // Quick Tactical Actions Bar: Follow Target / Share to Chat / AI Forecast / Report Error / Edit / Soft-Delete
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val followAccent = if (isFollowed) RadarGreen else RadarAmber
                    Surface(
                        color = followAccent.copy(alpha = if (isFollowed) 0.22f else 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, followAccent.copy(alpha = 0.60f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleFollow(target) }
                            .testTag("follow_target_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = "Слідкувати за ціллю",
                                tint = followAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isFollowed) "Стеження активне" else "Слідкувати",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = followAccent
                            )
                        }
                    }

                    Surface(
                        color = RadarCyan.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onShareToChat(target) }
                            .testTag("share_target_to_chat_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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

                    Surface(
                        color = RadarGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isAiForecasting) { onForecastWithAi(target) }
                            .testTag("ai_forecast_target_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "ІІ-прогноз курсу",
                                tint = RadarGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isAiForecasting) "Прогноз..." else "ІІ-курс",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RadarGreen
                            )
                        }
                    }

                    Surface(
                        color = ThreatUavAmber.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.50f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onReportMapError(target) }
                            .testTag("report_map_error_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = "Помилка на карті",
                                tint = ThreatUavAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Помилка",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ThreatUavAmber
                            )
                        }
                    }

                    if (isSuperadmin) {
                        Surface(
                            color = RadarSurfaceHighlight.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RadarBorderSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onEditTarget(target) }
                                .testTag("edit_target_admin_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Правити в адмінці",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Правити",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            }
                        }

                        Surface(
                            color = ThreatBallisticRed.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onMarkAsNotTarget(target) }
                                .testTag("target_not_target_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DoNotDisturbOn,
                                    contentDescription = "Це не ціль",
                                    tint = ThreatBallisticRed,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Це не ціль",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ThreatBallisticRed
                                )
                            }
                        }

                        Surface(
                            color = ThreatBallisticRed.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSoftDeleteTarget(target) }
                                .testTag("soft_delete_target_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Прибрати з мапи",
                                    tint = ThreatBallisticRed,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Прибрати",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ThreatBallisticRed
                                )
                            }
                        }
                    }
                }

                // Admin edit attribution & Confirmation badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val confColor = if (target.isUnconfirmed) ThreatUavAmber else RadarGreen
                    Surface(
                        color = confColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, confColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (target.isUnconfirmed) "Непідтв. (1 канал • пунктир)" else "Підтверджено (${target.corroboratingChannels.size.coerceAtLeast(1)} кан.)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = confColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (target.editedByAdminAtMillis != null) {
                        Surface(
                            color = RadarCyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "змінено адміном • ${formatTimeHm(target.editedByAdminAtMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = RadarCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Falling / Downed Warning Banner
                if (target.isFalling) {
                    Surface(
                        color = ThreatUavAmber.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.72f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("target_falling_banner")
                    ) {
                        Text(
                            text = "Ціль падає / втрачає висоту — можливе падіння уламків!",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ThreatUavAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                if (target.isDowned) {
                    Surface(
                        color = ThreatBallisticRed.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("target_downed_banner")
                    ) {
                        Text(
                            text = "Ціль уражено (миготить) — очікує підтвердження у відповідь",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ThreatBallisticRed,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Home Sector Relevance Banner
                if (relevance != null && homeLocation.isConfigured) {
                    val relColor = if (relevance.isRelevant) ThreatBallisticRed else RadarGreen
                    Surface(
                        color = relColor.copy(alpha = 0.13f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, relColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (relevance.isRelevant) {
                                "${homeLocation.displayLabel}: ${relevance.reasonRu ?: "загроза сектору"}"
                            } else {
                                "Для ${homeLocation.displayLabel}: загроза повз ваш сектор"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = relColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Ballistic Launch Origin Banner (ОТРК / TEL Origin)
                if (!target.launchOriginLabel.isNullOrBlank()) {
                    Surface(
                        color = ThreatBallisticRed.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("target_launch_origin_banner")
                    ) {
                        Text(
                            text = "Район пуску БР: ${target.launchOriginLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ThreatBallisticRed,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Precision Telemetry Metrics Row (Swiss-Watch Telemetrics)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryChip(
                        icon = Icons.Default.MyLocation,
                        text = wgs84,
                        accent = RadarAmber,
                        mono = true
                    )
                    if (distanceAndBearing != null) {
                        val (distanceKm, bearingFromHome) = distanceAndBearing
                        val speed = target.calculatedSpeedKmh
                        val directEtaSuffix = if (relevance?.isRelevant == true && speed > 0) {
                            val min = ((distanceKm.toDouble() / speed) * 60.0).roundToInt().coerceAtLeast(1)
                            " (~$min хв)"
                        } else ""
                        val formattedBearing = com.example.data.geo.TargetAccuracyEngine.formatTacticalHeading(bearingFromHome.toFloat())
                        TelemetryChip(
                            icon = Icons.Default.Straighten,
                            text = "Від нас: $distanceKm км · $formattedBearing$directEtaSuffix",
                            accent = RadarCyan,
                            mono = true
                        )
                    }
                    if (target.isReactiveUav) {
                        TelemetryChip(
                            icon = null,
                            text = "РБпЛА",
                            accent = ThreatUavAmber
                        )
                    } else if (target.isHighSpeed) {
                        TelemetryChip(
                            icon = null,
                            text = "Швидкісна",
                            accent = ThreatBallisticRed
                        )
                    }
                    val azimuthChip = when {
                        target.headingDegrees != null -> {
                            val deg = ((target.headingDegrees % 360f) + 360f) % 360f
                            val dir = compassDirectionShort(deg)
                            "Азимут ${deg.roundToInt()}° ($dir)"
                        }
                        target.headingLabel != null -> "Курс ${target.headingLabel}"
                        else -> null
                    }
                    if (azimuthChip != null) {
                        TelemetryChip(
                            icon = Icons.Default.Explore,
                            text = azimuthChip,
                            accent = RadarCyan,
                            mono = true
                        )
                    }
                    if (target.calculatedSpeedKmh > 0) {
                        TelemetryChip(
                            icon = Icons.Default.Speed,
                            text = "~${target.calculatedSpeedKmh} км/год",
                            accent = TextPrimary,
                            mono = true
                        )
                    }
                    // Altitude chip
                    val altMeters = target.effectiveAltitudeMeters
                    val altText = if (altMeters >= 1000) {
                        "Висота ${String.format(java.util.Locale.US, "%.1f", altMeters / 1000f)} км"
                    } else {
                        "Висота $altMeters м"
                    }
                    TelemetryChip(
                        icon = Icons.Default.Height,
                        text = altText,
                        accent = RadarCyan,
                        mono = true
                    )
                    // Time on map chip
                    val firstHm = remember(target.firstSeenMillis) { formatTimeHm(target.firstSeenMillis) }
                    val mapClock = formatDurationClock(nowMillis - target.firstSeenMillis)
                    TelemetryChip(
                        icon = Icons.Default.Schedule,
                        text = "На мапі: $mapClock (з $firstHm)",
                        accent = RadarAmber,
                        mono = true
                    )
                    // Turn Trend chip
                    if (target.turnTrend == TargetTurnTrend.TURNING_TOWARD || target.turnTrend == TargetTurnTrend.MOVING_AWAY) {
                        val trendColor = if (target.turnTrend == TargetTurnTrend.TURNING_TOWARD) ThreatBallisticRed else RadarGreen
                        TelemetryChip(
                            icon = null,
                            text = target.turnTrend.labelUk,
                            accent = trendColor
                        )
                    }
                    TelemetryChip(
                        icon = Icons.Default.Verified,
                        text = "Підтв.: ${target.corroboratingChannels.size.coerceAtLeast(1)} кан. ($confPct%)",
                        accent = RadarGreen,
                        mono = true
                    )
                    TelemetryChip(
                        icon = Icons.Default.Schedule,
                        text = "Фікс $timeStrHms • вік $ageClock",
                        accent = TextSecondary,
                        mono = true
                    )
                }

                if (nearestSettlement != null) {
                    Text(
                        text = "Найближчий н.п.: ${nearestSettlement.first} (~${nearestSettlement.second} км)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = if (isLight) cs.onSurfaceVariant else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val passedLabels = target.passedLocationLabels.ifEmpty { target.waypointLabels }
                if (passedLabels.isNotEmpty()) {
                    Surface(
                        color = RadarSurfaceHighlight.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = null,
                                    tint = RadarCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Пролетів над (${passedLabels.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RadarCyan
                                )
                            }
                            val trailWithTimes = passedLabels.mapIndexed { idx, lbl ->
                                val ts = target.waypointTimestampsMillis.getOrNull(idx)
                                if (ts != null && ts > 0L) "${formatTimeHm(ts)} $lbl" else lbl
                            }.joinToString(" → ")
                            Text(
                                text = trailWithTimes,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (target.predictedDestinations.isNotEmpty()) {
                    Surface(
                        color = RadarGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Ймовірно далі: ${target.predictedDestinations.joinToString(" → ")}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.SemiBold,
                            color = RadarGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                if (placeEtas.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        placeEtas.forEach { (placeName, km, eta) ->
                            TelemetryChip(
                                icon = Icons.Default.Home,
                                text = "$placeName: $km км (~$eta хв)",
                                accent = RadarAmber,
                                mono = true
                            )
                        }
                    }
                }

                if (target.nextApproachingTimeMillis != null && target.nextApproachingEtaMinutes != null) {
                    val etaClock = remember(target.nextApproachingTimeMillis) {
                        formatTimeHm(target.nextApproachingTimeMillis)
                    }
                    Surface(
                        color = RadarCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.48f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = RadarCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Прогнозований проліт: ${target.nextApproachingRegionLabel ?: "наступний район"} (~$etaClock • ${target.nextApproachingEtaMinutes} хв)",
                                style = MaterialTheme.typography.labelSmall,
                                color = RadarCyan
                            )
                        }
                    }
                }

                Text(
                    text = target.latestSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary.copy(alpha = 0.92f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (target.matchedKeywords.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = target.matchedKeywords.take(2).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = ThreatUavAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                } // end expanded column
            } // end AnimatedVisibility
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: ImageVector?,
    text: String,
    accent: Color,
    mono: Boolean = false
) {
    Surface(
        color = RadarSurfaceHighlight.copy(alpha = 0.72f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(0.85.dp, accent.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = if (mono) JetBrainsMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                    fontFeatureSettings = if (mono) "tnum" else null
                ),
                color = accent
            )
        }
    }
}

@Composable
fun CityDetailCard(
    city: CityBoundary,
    targetsInCity: List<RadarTarget>,
    raionStatus: RaionStatus?,
    airAlertRecord: com.example.data.model.ActiveRegionAlertRecord? = null,
    alertHistory: List<com.example.data.model.AlertHistoryEntry> = emptyList(),
    isSuperadmin: Boolean = false,
    onManualSetAlert: ((Boolean) -> Unit)? = null,
    isHomeCity: Boolean,
    isWatchlisted: Boolean,
    onSetAsHome: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onClose: () -> Unit
) {
    var nowMillis by remember(city.id) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(city.id) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val oblast = remember(city.oblastId) { OblastPolygonsData.findOblastById(city.oblastId) }
    val raion = remember(city.raionId) { RaionBoundariesData.findRaionById(city.raionId) }
    val kindLabel = if (city.tier == CityTier.VILLAGE) "Село" else "Населений пункт"
    val borderAccent = when {
        airAlertRecord?.active == true -> ThreatBallisticRed
        isHomeCity -> RadarGreen
        else -> RadarCyan
    }
    val raionAlertState = raionStatus?.alertState ?: RegionAlertState.CLEAR
    val isAlertActive = airAlertRecord?.active == true
    val alertDuration = if (airAlertRecord != null && (airAlertRecord.active || airAlertRecord.endedAtMillis != null)) {
        formatDurationClock(airAlertRecord.durationMillis(nowMillis))
    } else null

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.2.dp, borderAccent.copy(alpha = 0.8f)),
        tonalElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = city.nameUk,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "$kindLabel • ${raion?.nameUk ?: ""} • ${oblast?.nameUk ?: ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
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

            IndependentAlertInfoBlock(
                record = airAlertRecord,
                fallbackActive = false,
                nowMillis = nowMillis,
                isSuperadmin = isSuperadmin,
                onManualSetAlert = onManualSetAlert,
                testTagPrefix = "city_alert_${city.id}"
            )

            val cityHistory = remember(alertHistory, city.id, city.raionId, city.oblastId, nowMillis / 60_000L) {
                filterRegionAlertHistoryLastDays(
                    entries = alertHistory,
                    nowMillis = nowMillis,
                    days = 3,
                    oblastId = city.oblastId,
                    raionId = if (city.oblastId == "kyiv_city" || city.id == "kyiv") null else city.raionId,
                    isStandaloneCity = city.oblastId == "kyiv_city" || city.id == "kyiv"
                )
            }
            RegionAlertHistory3DaysBlock(
                entries = cityHistory,
                activeRecord = airAlertRecord,
                nowMillis = nowMillis,
                testTagPrefix = "city_history_${city.id}"
            )

            val targetAccent = if (targetsInCity.isNotEmpty()) ThreatBallisticRed else if (isAlertActive) ThreatUavAmber else RadarGreen
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(targetAccent)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = buildString {
                        if (targetsInCity.isNotEmpty()) {
                            append("Цілей у секторі: ${targetsInCity.sumOf { it.quantity }}")
                        } else {
                            append("Прямих цілей у секторі немає")
                        }
                        if (isAlertActive && alertDuration != null) {
                            append(" • триває $alertDuration")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = targetAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "WGS-84: ${formatCoordWgs84(city.center.lat, city.center.lon)} • Радіус зони ~${city.radiusKm.roundToInt()} км",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = TextMuted
            )

            ActionSectorButton(
                icon = Icons.Default.LocationCity,
                label = if (isHomeCity) "Обрано як ваше місто" else "Зробити моїм містом",
                isActive = isHomeCity,
                testTag = "set_home_city_button",
                onClick = onSetAsHome
            )
        }
    }
}

@Composable
fun RaionDetailCard(
    raion: RaionBoundary,
    status: RaionStatus?,
    airAlertRecord: com.example.data.model.ActiveRegionAlertRecord? = null,
    alertHistory: List<com.example.data.model.AlertHistoryEntry> = emptyList(),
    isSuperadmin: Boolean = false,
    onManualSetAlert: ((Boolean) -> Unit)? = null,
    isHomeRaion: Boolean,
    isWatchlisted: Boolean,
    onSetAsHome: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onClose: () -> Unit
) {
    var nowMillis by remember(raion.id) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(raion.id) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val oblast = remember(raion.oblastId) { OblastPolygonsData.findOblastById(raion.oblastId) }
    val targetsCount = status?.activeTargetsCount ?: 0
    val statusColor = when {
        airAlertRecord?.active == true -> ThreatBallisticRed
        targetsCount > 0 -> ThreatUavAmber
        else -> RadarGreen
    }
    val ts = airAlertRecord?.receivedAtMillis ?: status?.lastUpdateMillis ?: 0L

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.8f)),
        tonalElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("raion_detail_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = raion.nameUk,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = oblast?.nameUk.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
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

            IndependentAlertInfoBlock(
                record = airAlertRecord,
                fallbackActive = false,
                nowMillis = nowMillis,
                isSuperadmin = isSuperadmin,
                onManualSetAlert = onManualSetAlert,
                testTagPrefix = "raion_alert_${raion.id}"
            )

            val raionHistory = remember(alertHistory, raion.id, raion.oblastId, nowMillis / 60_000L) {
                filterRegionAlertHistoryLastDays(
                    entries = alertHistory,
                    nowMillis = nowMillis,
                    days = 3,
                    oblastId = raion.oblastId,
                    raionId = raion.id,
                    isStandaloneCity = false
                )
            }
            RegionAlertHistory3DaysBlock(
                entries = raionHistory,
                activeRecord = airAlertRecord,
                nowMillis = nowMillis,
                testTagPrefix = "raion_history_${raion.id}"
            )

            val updatedHms = if (ts > 0L) " • Оновлено: ${formatTimeHms(ts)}" else ""
            Text(
                text = "Цілей у районі: $targetsCount • WGS-84: ${formatCoordWgs84(raion.center.lat, raion.center.lon)}$updatedHms",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = TextMuted
            )

            ActionSectorButton(
                icon = Icons.Default.Home,
                label = if (isHomeRaion) "Обрано як ваш район" else "Зробити моїм районом",
                isActive = isHomeRaion,
                testTag = "set_home_raion_button",
                onClick = onSetAsHome
            )
        }
    }
}

@Composable
fun OblastDetailCard(
    oblast: OblastBoundary,
    status: RegionStatus?,
    airAlertRecord: com.example.data.model.ActiveRegionAlertRecord? = null,
    alertHistory: List<com.example.data.model.AlertHistoryEntry> = emptyList(),
    isSuperadmin: Boolean = false,
    onManualSetAlert: ((Boolean) -> Unit)? = null,
    isHomeOblast: Boolean,
    isWatchlisted: Boolean,
    onSetAsHome: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onClose: () -> Unit
) {
    var nowMillis by remember(oblast.id) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(oblast.id) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val targetsCount = status?.activeTargetsCount ?: 0
    val statusColor = when {
        airAlertRecord?.active == true -> ThreatBallisticRed
        targetsCount > 0 -> ThreatUavAmber
        else -> RadarGreen
    }
    val ts = airAlertRecord?.receivedAtMillis ?: status?.lastUpdateMillis ?: 0L

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.8f)),
        tonalElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("oblast_detail_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = oblast.nameUk,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Центр: ${oblast.capitalName} • Код: ${oblast.shortCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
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

            IndependentAlertInfoBlock(
                record = airAlertRecord,
                fallbackActive = false,
                nowMillis = nowMillis,
                isSuperadmin = isSuperadmin,
                onManualSetAlert = onManualSetAlert,
                testTagPrefix = "oblast_alert_${oblast.id}"
            )

            val oblastHistory = remember(alertHistory, oblast.id, nowMillis / 60_000L) {
                filterRegionAlertHistoryLastDays(
                    entries = alertHistory,
                    nowMillis = nowMillis,
                    days = 3,
                    oblastId = oblast.id,
                    raionId = null,
                    isStandaloneCity = oblast.id == "kyiv_city"
                )
            }
            RegionAlertHistory3DaysBlock(
                entries = oblastHistory,
                activeRecord = airAlertRecord,
                nowMillis = nowMillis,
                testTagPrefix = "oblast_history_${oblast.id}"
            )

            val updatedHms = if (ts > 0L) " • Оновлено: ${formatTimeHms(ts)}" else ""
            Text(
                text = "Цілей в області: $targetsCount • WGS-84: ${formatCoordWgs84(oblast.center.lat, oblast.center.lon)}$updatedHms",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = TextMuted
            )

            ActionSectorButton(
                icon = Icons.Default.Public,
                label = if (isHomeOblast) "Обрано як вашу область" else "Зробити моєю областю",
                isActive = isHomeOblast,
                testTag = "set_home_oblast_button",
                onClick = onSetAsHome
            )
        }
    }
}

@Composable
private fun IndependentAlertInfoBlock(
    record: com.example.data.model.ActiveRegionAlertRecord?,
    fallbackActive: Boolean,
    nowMillis: Long,
    isSuperadmin: Boolean,
    onManualSetAlert: ((Boolean) -> Unit)?,
    testTagPrefix: String
) {
    val isActive = record?.active ?: fallbackActive
    val isYellow = isActive && record?.alertLevel == com.example.data.model.AirAlertLevel.YELLOW
    val accent = when {
        isYellow -> ThreatUavAmber
        isActive -> ThreatBallisticRed
        record?.isStale == true -> ThreatUavAmber
        else -> RadarGreen
    }
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.48f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_block")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = when {
                            isYellow -> "ЖОВТА ТРИВОГА • Дрони"
                            isActive -> "ЧЕРВОНА ТРИВОГА • Ракетна"
                            record?.endedAtMillis != null -> "ВІДБІЙ ТРИВОГИ"
                            else -> "ТРИВОГИ НЕМАЄ"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (record != null && (record.active || record.endedAtMillis != null)) {
                    Text(
                        text = formatDurationClock(record.durationMillis(nowMillis)),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("${testTagPrefix}_timer")
                    )
                }
            }

            if (record != null) {
                val startStr = if (record.startedAtMillis > 0L) formatDateTimeKyiv(record.startedAtMillis) else "—"
                val endStr = record.endedAtMillis?.let { " • Відбій: ${formatDateTimeKyiv(it)}" }.orEmpty()
                Text(
                    text = "Початок: $startStr$endStr",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextPrimary
                )
                val latencySec = if (record.latencyMs > 0L) " • затримка ${(record.latencyMs / 1000.0).let { String.format(java.util.Locale.US, "%.1f", it) }}с" else ""
                val manualTag = if (record.manualOverride) " • вручну" else ""
                Text(
                    text = "Джерело: ${record.sourceChannel}$latencySec$manualTag",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (record.isOverdue && record.active) {
                    Text(
                        text = "Можливо, пропущено відбій — перевірте офіційні канали",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ThreatUavAmber,
                        modifier = Modifier.testTag("${testTagPrefix}_overdue_warning")
                    )
                }
                if (record.isStale) {
                    Text(
                        text = "Немає зв'язку з джерелом тривог — статус може бути застарілим",
                        style = MaterialTheme.typography.labelSmall,
                        color = ThreatUavAmber
                    )
                }
            } else {
                Text(
                    text = "Шар тривог працює незалежно від цілей на карті",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            if (isSuperadmin && onManualSetAlert != null) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = ThreatBallisticRed.copy(alpha = if (isActive) 0.30f else 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onManualSetAlert(true) }
                            .testTag("${testTagPrefix}_manual_start")
                    ) {
                        Text(
                            text = "Увімкнути тривогу",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ThreatBallisticRed,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Surface(
                        color = RadarGreen.copy(alpha = if (!isActive) 0.28f else 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onManualSetAlert(false) }
                            .testTag("${testTagPrefix}_manual_clear")
                    ) {
                        Text(
                            text = "Відбій",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RadarGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionSectorButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val accent = if (isActive) RadarGreen else RadarCyan
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
    }
}

@Composable
fun ShelterDetailCard(
    shelter: OsmShelterPoint,
    homeLocation: HomeLocation,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (shelter.isOfficialSource) RadarCyan else RadarGreen
    val homeCoord = remember(homeLocation) { TargetGeoParser.resolveHomeCoordinate(homeLocation) }
    val distFromHomeKm = remember(homeCoord, shelter.coordinate) {
        homeCoord?.let { GeoMath.distanceKm(it, shelter.coordinate) } ?: shelter.distanceKm
    }

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
        tonalElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("shelter_detail_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Укриття",
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = shelter.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = shelter.categoryLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("shelter_detail_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = TextSecondary
                    )
                }
            }

            if (shelter.address.isNotBlank()) {
                Text(
                    text = "Адреса: ${shelter.address}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }

            if (shelter.notes.isNotBlank()) {
                Text(
                    text = shelter.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "WGS-84: ${formatCoordWgs84(shelter.coordinate.lat, shelter.coordinate.lon)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = TextMuted
                )
                if (distFromHomeKm > 0.0 && distFromHomeKm < 900.0) {
                    Text(
                        text = String.format(java.util.Locale.US, "~%.1f км", distFromHomeKm),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = "Джерело: ${shelter.sourceAttribution}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}

/**
 * Formats epoch millis as "dd.MM HH:mm" in Kyiv timezone so every alert timestamp includes its date.
 */
internal fun formatDateTimeKyiv(millis: Long): String {
    if (millis <= 0L) return "—"
    val sdf = java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()).apply {
        timeZone = java.util.TimeZone.getTimeZone("Europe/Kyiv")
    }
    return sdf.format(java.util.Date(millis))
}

/**
 * Filters alert history entries strictly to the last [days] days for a specific city, raion, or oblast.
 * Standalone Kyiv City ("kyiv_city") is kept completely separate from Kyiv Oblast ("kyiv_oblast").
 */
internal fun filterRegionAlertHistoryLastDays(
    entries: List<com.example.data.model.AlertHistoryEntry>,
    nowMillis: Long,
    days: Int = 3,
    oblastId: String,
    raionId: String?,
    isStandaloneCity: Boolean
): List<com.example.data.model.AlertHistoryEntry> {
    val cutoff = nowMillis - days.toLong() * 24L * 60L * 60_000L
    return entries
        .asSequence()
        .filter { entry ->
            val endOrStart = entry.endedAtMillis ?: entry.startedAtMillis
            endOrStart >= cutoff && entry.startedAtMillis > 0L
        }
        .filter { entry ->
            when {
                isStandaloneCity ->
                    entry.regionKey == "kyiv_city" || entry.oblastId == "kyiv_city"
                raionId != null ->
                    entry.raionId == raionId || (entry.raionId == null && entry.oblastId == oblastId)
                else ->
                    entry.oblastId == oblastId && entry.raionId == null
            }
        }
        .sortedByDescending { it.startedAtMillis }
        .distinctBy { "${it.regionKey}_${it.startedAtMillis}" }
        .toList()
}

@Composable
private fun RegionAlertHistory3DaysBlock(
    entries: List<com.example.data.model.AlertHistoryEntry>,
    activeRecord: com.example.data.model.ActiveRegionAlertRecord?,
    nowMillis: Long,
    testTagPrefix: String
) {
    var expanded by remember(testTagPrefix) { mutableStateOf(false) }

    val showActiveRow = activeRecord != null &&
        activeRecord.active &&
        activeRecord.startedAtMillis > 0L &&
        entries.none { kotlin.math.abs(it.startedAtMillis - activeRecord.startedAtMillis) < 60_000L }

    val totalCount = entries.size + (if (showActiveRow) 1 else 0)
    val collapsedLimit = 3
    val visibleEntries = if (expanded) entries else entries.take(
        (collapsedLimit - (if (showActiveRow) 1 else 0)).coerceAtLeast(1)
    )
    val hiddenCount = (entries.size - visibleEntries.size).coerceAtLeast(0)

    Surface(
        color = RadarSurfaceElevated.copy(alpha = 0.72f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle.copy(alpha = 0.75f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_block")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = RadarCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Історія тривог за 3 дні ($totalCount)",
                        style = MaterialTheme.typography.labelMedium,
                        color = RadarCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (hiddenCount > 0 || expanded) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_toggle")
                    ) {
                        Text(
                            text = if (expanded) "Згорнути" else "Ще $hiddenCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = RadarCyan
                        )
                    }
                }
            }

            if (totalCount == 0) {
                Text(
                    text = "За останні 3 дні тривог не зафіксовано",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            } else {
                if (showActiveRow && activeRecord != null) {
                    val isYellow = activeRecord.alertLevel == com.example.data.model.AirAlertLevel.YELLOW
                    val dotColor = if (isYellow) ThreatUavAmber else ThreatBallisticRed
                    val startStr = formatDateTimeKyiv(activeRecord.startedAtMillis)
                    val durStr = formatDurationClock(activeRecord.durationMillis(nowMillis))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = "$startStr — триває",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = dotColor,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = durStr,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = dotColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                visibleEntries.forEach { entry ->
                    val startStr = formatDateTimeKyiv(entry.startedAtMillis)
                    val endStr = entry.endedAtMillis?.let { formatDateTimeKyiv(it) } ?: "відбій"
                    val durMs = if (entry.durationMillis > 0L) {
                        entry.durationMillis
                    } else if (entry.endedAtMillis != null) {
                        (entry.endedAtMillis - entry.startedAtMillis).coerceAtLeast(0L)
                    } else 0L
                    val durStr = if (durMs > 0L) formatDurationClock(durMs) else "—"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(RadarGreen.copy(alpha = 0.85f))
                            )
                            Text(
                                text = "$startStr — $endStr",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = durStr,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
