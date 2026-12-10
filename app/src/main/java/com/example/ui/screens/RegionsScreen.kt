package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.LatLon
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.model.RegionAlertState
import com.example.ui.RadarUiState
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber

@Composable
fun RegionsScreen(
    uiState: RadarUiState,
    onToggleWatchlist: (String, String, String) -> Unit,
    onFocusOnMap: (LatLon, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var tabIndex by remember { mutableIntStateOf(0) } // 0 = Oblasts, 1 = Cities
    var search by remember { mutableStateOf("") }

    val sortedOblasts = remember(uiState.regionStatuses, uiState.watchlistKeys, search) {
        val q = search.trim().lowercase()
        OblastPolygonsData.oblasts
            .filter { q.isEmpty() || it.nameRu.lowercase().contains(q) || it.capitalName.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<OblastBoundary> { uiState.watchlistKeys.contains("oblast:${it.id}") }
                    .thenByDescending { uiState.regionStatuses[it.id]?.activeTargetsCount ?: 0 }
                    .thenBy { it.nameRu }
            )
    }

    val sortedCities = remember(uiState.allTargets, uiState.watchlistKeys, search) {
        val q = search.trim().lowercase()
        CityGazetteerData.cities
            .filter { q.isEmpty() || it.nameRu.lowercase().contains(q) || it.nameUk.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<CityBoundary> { uiState.watchlistKeys.contains("city:${it.id}") }
                    .thenByDescending { c -> uiState.allTargets.count { it.cityId == c.id } }
                    .thenBy { it.tier.ordinal }
                    .thenBy { it.nameRu }
            )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Text("Области и города", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text(
            text = "Активных зон тревоги: ${uiState.activeAlertRegionsCount} • В избранном: ${uiState.watchlist.size}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Найти область или город...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = RadarSurface,
                unfocusedContainerColor = RadarSurface,
                focusedBorderColor = RadarCyan,
                unfocusedBorderColor = RadarBorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("regions_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                label = { Text("Области (${OblastPolygonsData.oblasts.size})", style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = RadarSurface,
                    selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                    labelColor = TextSecondary,
                    selectedLabelColor = TextPrimary
                ),
                modifier = Modifier.testTag("regions_tab_oblasts")
            )
            FilterChip(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                label = { Text("Города (${CityGazetteerData.cities.size})", style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = RadarSurface,
                    selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                    labelColor = TextSecondary,
                    selectedLabelColor = TextPrimary
                ),
                modifier = Modifier.testTag("regions_tab_cities")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (tabIndex == 0) {
                items(sortedOblasts, key = { it.id }) { oblast ->
                    val status = uiState.regionStatuses[oblast.id]
                    val alertState = status?.alertState ?: RegionAlertState.CLEAR
                    val isWatch = uiState.watchlistKeys.contains("oblast:${oblast.id}")
                    val statusColor = when (alertState) {
                        RegionAlertState.CRITICAL -> ThreatBallisticRed
                        RegionAlertState.WARNING -> ThreatUavAmber
                        RegionAlertState.WATCH -> RadarCyan
                        RegionAlertState.CLEAR -> RadarGreen
                    }

                    Surface(
                        color = RadarSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (alertState != RegionAlertState.CLEAR) statusColor.copy(alpha = 0.55f) else RadarBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onFocusOnMap(oblast.center, 2.0f) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = oblast.nameRu,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${alertState.labelRu} • Целей: ${status?.activeTargetsCount ?: 0}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = statusColor
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onToggleWatchlist("oblast", oblast.id, oblast.nameRu) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (isWatch) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = "В избранное",
                                        tint = if (isWatch) ThreatUavAmber else TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { onFocusOnMap(oblast.center, 2.0f) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MyLocation,
                                        contentDescription = stringResource(R.string.action_locate_on_map),
                                        tint = RadarCyan
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(sortedCities, key = { it.id }) { city ->
                    val targetsInCity = uiState.allTargets.filter { it.cityId == city.id }.sumOf { it.quantity }
                    val oblastName = OblastPolygonsData.findOblastById(city.oblastId)?.nameRu.orEmpty()
                    val isWatch = uiState.watchlistKeys.contains("city:${city.id}")
                    Surface(
                        color = RadarSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (targetsInCity > 0) ThreatUavAmber else RadarBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onFocusOnMap(city.center, 3.6f) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = city.nameRu,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "$oblastName • R≈${city.radiusKm.toInt()} км",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (targetsInCity > 0) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Целей в секторе: $targetsInCity",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ThreatBallisticRed
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onToggleWatchlist("city", city.id, city.nameRu) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (isWatch) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = "В избранное",
                                        tint = if (isWatch) ThreatUavAmber else TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { onFocusOnMap(city.center, 3.6f) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MyLocation,
                                        contentDescription = stringResource(R.string.action_locate_on_map),
                                        tint = RadarCyan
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
