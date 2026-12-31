package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.CityTier
import com.example.data.geo.LatLon
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.model.RegionAlertState
import com.example.ui.RadarUiState
import com.example.ui.components.HomeLocationPickerSheet
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TacticalPanelBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import androidx.compose.runtime.LaunchedEffect
import com.example.ui.util.formatDurationClock
import kotlinx.coroutines.delay

private enum class RegionQuickFilter {
    ALL,
    ALERTING,
    FAVORITES
}

@Composable
fun RegionsScreen(
    uiState: RadarUiState,
    onSetHomeCity: (CityBoundary) -> Unit,
    onSetHomeRaion: (RaionBoundary) -> Unit,
    onSetHomeOblast: (OblastBoundary) -> Unit,
    onClearHomeLocation: () -> Unit,
    onToggleWatchlist: (String, String, String) -> Unit,
    onFocusOnMap: (LatLon, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var tabIndex by remember { mutableIntStateOf(1) } // Default to Raions
    var quickFilter by remember { mutableStateOf(RegionQuickFilter.ALL) }
    var search by remember { mutableStateOf("") }
    var showHomePicker by remember { mutableStateOf(false) }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val home = uiState.homeLocation

    // Pre-index oblast & raion names once for O(1) lookup inside filters and LazyColumn items
    val oblastNamesById = remember {
        OblastPolygonsData.oblasts.associate { it.id to it.nameUk }
    }
    val raionNamesById = remember {
        RaionBoundariesData.raions.associate { it.id to it.nameUk }
    }

    val alertingCountForTab = remember(tabIndex, uiState.regionStatuses, uiState.raionStatuses, uiState.cityTargetCounts) {
        when (tabIndex) {
            0 -> OblastPolygonsData.oblasts.count {
                (uiState.regionStatuses[it.id]?.alertState ?: RegionAlertState.CLEAR) != RegionAlertState.CLEAR
            }
            1 -> RaionBoundariesData.raions.count {
                (uiState.raionStatuses[it.id]?.alertState ?: RegionAlertState.CLEAR) != RegionAlertState.CLEAR
            }
            else -> CityGazetteerData.cities.count { (uiState.cityTargetCounts[it.id] ?: 0) > 0 }
        }
    }

    val favoritesCountForTab = remember(tabIndex, uiState.watchlistKeys) {
        val prefix = when (tabIndex) {
            0 -> "oblast:"
            1 -> "raion:"
            else -> "city:"
        }
        uiState.watchlistKeys.count { it.startsWith(prefix) }
    }

    val sortedOblasts = remember(uiState.regionStatuses, uiState.watchlistKeys, home, search, quickFilter) {
        val q = search.trim().lowercase()
        OblastPolygonsData.oblasts
            .filter { oblast ->
                val matchesSearch = q.isEmpty() ||
                    oblast.nameUk.lowercase().contains(q) ||
                    oblast.nameRu.lowercase().contains(q) ||
                    oblast.capitalName.lowercase().contains(q)
                val matchesQuick = when (quickFilter) {
                    RegionQuickFilter.ALL -> true
                    RegionQuickFilter.ALERTING -> (uiState.regionStatuses[oblast.id]?.alertState ?: RegionAlertState.CLEAR) != RegionAlertState.CLEAR
                    RegionQuickFilter.FAVORITES -> uiState.watchlistKeys.contains("oblast:${oblast.id}")
                }
                matchesSearch && matchesQuick
            }
            .sortedWith(
                compareByDescending<OblastBoundary> { home.oblastId == it.id }
                    .thenByDescending { uiState.watchlistKeys.contains("oblast:${it.id}") }
                    .thenByDescending { uiState.regionStatuses[it.id]?.alertState?.ordinal ?: 0 }
                    .thenByDescending { uiState.regionStatuses[it.id]?.activeTargetsCount ?: 0 }
                    .thenBy { it.nameUk }
            )
    }

    val sortedRaions = remember(uiState.raionStatuses, uiState.watchlistKeys, home, search, quickFilter) {
        val q = search.trim().lowercase()
        RaionBoundariesData.raions
            .filter { raion ->
                val oblastName = oblastNamesById[raion.oblastId].orEmpty().lowercase()
                val matchesSearch = q.isEmpty() ||
                    raion.nameUk.lowercase().contains(q) ||
                    raion.nameRu.lowercase().contains(q) ||
                    oblastName.contains(q)
                val matchesQuick = when (quickFilter) {
                    RegionQuickFilter.ALL -> true
                    RegionQuickFilter.ALERTING -> (uiState.raionStatuses[raion.id]?.alertState ?: RegionAlertState.CLEAR) != RegionAlertState.CLEAR
                    RegionQuickFilter.FAVORITES -> uiState.watchlistKeys.contains("raion:${raion.id}")
                }
                matchesSearch && matchesQuick
            }
            .sortedWith(
                compareByDescending<RaionBoundary> { home.raionId == it.id }
                    .thenByDescending { uiState.watchlistKeys.contains("raion:${it.id}") }
                    .thenByDescending { uiState.raionStatuses[it.id]?.alertState?.ordinal ?: 0 }
                    .thenByDescending { uiState.raionStatuses[it.id]?.activeTargetsCount ?: 0 }
                    .thenBy { it.nameUk }
            )
    }

    // Uses precomputed uiState.cityTargetCounts (O(1) per city instead of O(N*M))
    val sortedCities = remember(uiState.cityTargetCounts, uiState.watchlistKeys, home, search, quickFilter) {
        val q = search.trim().lowercase()
        CityGazetteerData.cities
            .filter { city ->
                val matchesSearch = if (q.isEmpty()) true
                else {
                    val oblastName = oblastNamesById[city.oblastId].orEmpty().lowercase()
                    val raionName = raionNamesById[city.raionId].orEmpty().lowercase()
                    city.nameUk.lowercase().contains(q) ||
                        city.nameRu.lowercase().contains(q) ||
                        oblastName.contains(q) ||
                        raionName.contains(q)
                }
                val matchesQuick = when (quickFilter) {
                    RegionQuickFilter.ALL -> true
                    RegionQuickFilter.ALERTING -> (uiState.cityTargetCounts[city.id] ?: 0) > 0
                    RegionQuickFilter.FAVORITES -> uiState.watchlistKeys.contains("city:${city.id}")
                }
                matchesSearch && matchesQuick
            }
            .sortedWith(
                compareByDescending<CityBoundary> { home.cityId == it.id }
                    .thenByDescending { uiState.watchlistKeys.contains("city:${it.id}") }
                    .thenByDescending { c -> uiState.cityTargetCounts[c.id] ?: 0 }
                    .thenBy { it.tier.ordinal }
                    .thenBy { it.nameUk }
            )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ThreatBallisticRed.copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.2f, 0f),
                        radius = size.width * 0.8f
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Регіони та мій сектор",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Compact Alert Telemetry Strip
        Surface(
            color = TacticalPanelBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, RadarBorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RegionsStatItem(
                    label = "Областей у тривозі",
                    value = "${uiState.activeAlertRegionsCount}/${OblastPolygonsData.oblasts.size}",
                    accent = if (uiState.activeAlertRegionsCount > 0) ThreatBallisticRed else RadarGreen,
                    onClick = {
                        val wasTab0 = tabIndex == 0
                        tabIndex = 0
                        quickFilter = if (quickFilter == RegionQuickFilter.ALERTING && wasTab0) RegionQuickFilter.ALL else RegionQuickFilter.ALERTING
                    }
                )
                RegionsStatItem(
                    label = "Районів у тривозі",
                    value = "${uiState.activeAlertRaionsCount}/${RaionBoundariesData.raions.size}",
                    accent = if (uiState.activeAlertRaionsCount > 0) ThreatUavAmber else RadarGreen,
                    onClick = {
                        val wasTab1 = tabIndex == 1
                        tabIndex = 1
                        quickFilter = if (quickFilter == RegionQuickFilter.ALERTING && wasTab1) RegionQuickFilter.ALL else RegionQuickFilter.ALERTING
                    }
                )
                RegionsStatItem(
                    label = "Обране",
                    value = "${uiState.watchlist.size}",
                    accent = RadarCyan,
                    onClick = {
                        quickFilter = if (quickFilter == RegionQuickFilter.FAVORITES) RegionQuickFilter.ALL else RegionQuickFilter.FAVORITES
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Home Sector Banner
        Surface(
            color = RadarSurfaceHighlight.copy(alpha = 0.72f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, if (home.isConfigured) RadarGreen.copy(alpha = 0.58f) else RadarCyan.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { showHomePicker = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        tint = if (home.isConfigured) RadarGreen else RadarCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (home.isConfigured) "Мій сектор: ${home.displayLabel}" else "Обрати своє місто або район",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Натисніть, щоб змінити домашній сектор оповіщення",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (home.isConfigured) "Змінити" else "Вказати",
                    style = MaterialTheme.typography.labelMedium,
                    color = RadarCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Знайти область, район, місто чи село...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = RadarCyan) },
            trailingIcon = if (search.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { search = "" },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("regions_search_clear")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Очистити пошук", tint = TextSecondary)
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                1 to "Райони (${RaionBoundariesData.raions.size})" to "regions_tab_raions",
                0 to "Області (${OblastPolygonsData.oblasts.size})" to "regions_tab_oblasts",
                2 to "Міста і села (${CityGazetteerData.cities.size})" to "regions_tab_cities"
            ).forEach { (pair, tag) ->
                val (idx, label) = pair
                val selected = tabIndex == idx
                Surface(
                    color = if (selected) RadarCyan.copy(alpha = 0.22f) else RadarSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, if (selected) RadarCyan else RadarBorderSubtle),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { tabIndex = idx }
                        .testTag(tag)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) TextPrimary else TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Quick filter chips (All / Alerting / Favorites)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                Triple(RegionQuickFilter.ALL, "Усі", RadarCyan) to "regions_filter_all",
                Triple(RegionQuickFilter.ALERTING, "У тривозі ($alertingCountForTab)", ThreatBallisticRed) to "regions_filter_alerting",
                Triple(RegionQuickFilter.FAVORITES, "Обране ($favoritesCountForTab)", ThreatUavAmber) to "regions_filter_favorites"
            ).forEach { (item, tag) ->
                val (filter, label, accent) = item
                val selected = quickFilter == filter
                Surface(
                    color = if (selected) accent.copy(alpha = 0.20f) else RadarSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, if (selected) accent else RadarBorderSubtle),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { quickFilter = if (selected && filter != RegionQuickFilter.ALL) RegionQuickFilter.ALL else filter }
                        .testTag(tag)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) TextPrimary else TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val currentListEmpty = when (tabIndex) {
            0 -> sortedOblasts.isEmpty()
            1 -> sortedRaions.isEmpty()
            else -> sortedCities.isEmpty()
        }
        if (currentListEmpty) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = when (quickFilter) {
                        RegionQuickFilter.ALERTING -> "Зараз немає активних тривог у цій вкладці"
                        RegionQuickFilter.FAVORITES -> "Список обраного порожній — натисніть ⭐ біля регіону"
                        RegionQuickFilter.ALL -> "Нічого не знайдено за запитом"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (search.isNotEmpty() || quickFilter != RegionQuickFilter.ALL) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = {
                        search = ""
                        quickFilter = RegionQuickFilter.ALL
                    }) {
                        Text("Скинути фільтри", color = RadarCyan)
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (tabIndex) {
                    0 -> items(sortedOblasts, key = { it.id }) { oblast ->
                        val status = uiState.regionStatuses[oblast.id]
                        val alertState = status?.alertState ?: RegionAlertState.CLEAR
                        val isWatch = uiState.watchlistKeys.contains("oblast:${oblast.id}")
                        val isHome = home.oblastId == oblast.id && home.raionId == null && home.cityId == null
                        val statusColor = alertColor(alertState)
                        val durationLine = if (
                            (alertState == RegionAlertState.CRITICAL || alertState == RegionAlertState.WARNING) &&
                            (status?.lastUpdateMillis ?: 0L) > 0L
                        ) {
                            "Триває: ${formatDurationClock(nowMillis - (status?.lastUpdateMillis ?: 0L))}"
                        } else null

                        RegionRowCard(
                            title = oblast.nameUk,
                            subtitle = "${alertState.labelRu} • Цілей: ${status?.activeTargetsCount ?: 0}",
                            etaLine = durationLine,
                            accentColor = statusColor,
                            isAlerted = alertState != RegionAlertState.CLEAR,
                            isHome = isHome,
                            isWatch = isWatch,
                            onSetHome = { onSetHomeOblast(oblast) },
                            onToggleWatch = { onToggleWatchlist("oblast", oblast.id, oblast.nameUk) },
                            onFocus = { onFocusOnMap(oblast.center, 2.0f) }
                        )
                    }

                    1 -> items(sortedRaions, key = { it.id }) { raion ->
                        val status = uiState.raionStatuses[raion.id]
                        val alertState = status?.alertState ?: RegionAlertState.CLEAR
                        val oblastName = oblastNamesById[raion.oblastId].orEmpty()
                        val isWatch = uiState.watchlistKeys.contains("raion:${raion.id}")
                        val isHome = home.raionId == raion.id && home.cityId == null
                        val statusColor = alertColor(alertState)
                        val durationLine = if (
                            (alertState == RegionAlertState.CRITICAL || alertState == RegionAlertState.WARNING) &&
                            (status?.lastUpdateMillis ?: 0L) > 0L
                        ) {
                            "Триває: ${formatDurationClock(nowMillis - (status?.lastUpdateMillis ?: 0L))}"
                        } else null

                        RegionRowCard(
                            title = raion.nameUk,
                            subtitle = "$oblastName • ${alertState.labelRu} (${status?.activeTargetsCount ?: 0})",
                            etaLine = durationLine,
                            accentColor = statusColor,
                            isAlerted = alertState != RegionAlertState.CLEAR,
                            isHome = isHome,
                            isWatch = isWatch,
                            onSetHome = { onSetHomeRaion(raion) },
                            onToggleWatch = { onToggleWatchlist("raion", raion.id, raion.nameUk) },
                            onFocus = { onFocusOnMap(raion.center, 2.8f) }
                        )
                    }

                    else -> items(sortedCities, key = { it.id }) { city ->
                        val targetsInCity = uiState.cityTargetCounts[city.id] ?: 0
                        val oblastName = oblastNamesById[city.oblastId].orEmpty()
                        val raionName = raionNamesById[city.raionId].orEmpty()
                        val isWatch = uiState.watchlistKeys.contains("city:${city.id}")
                        val isHome = home.cityId == city.id
                        val kindBadge = if (city.tier == CityTier.VILLAGE) "с. " else ""

                        RegionRowCard(
                            title = "$kindBadge${city.nameUk}",
                            subtitle = "$raionName • $oblastName",
                            etaLine = if (targetsInCity > 0) "Активні цілі у секторі: $targetsInCity" else null,
                            accentColor = if (targetsInCity > 0) ThreatBallisticRed else RadarGreen,
                            isAlerted = targetsInCity > 0,
                            isHome = isHome,
                            isWatch = isWatch,
                            onSetHome = { onSetHomeCity(city) },
                            onToggleWatch = { onToggleWatchlist("city", city.id, city.nameUk) },
                            onFocus = { onFocusOnMap(city.center, if (city.tier == CityTier.VILLAGE) 4.2f else 3.5f) }
                        )
                    }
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
}

@Composable
private fun RegionsStatItem(
    label: String,
    value: String,
    accent: Color,
    onClick: (() -> Unit)? = null
) {
    val clickMod = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    } else Modifier
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = clickMod
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun RegionRowCard(
    title: String,
    subtitle: String,
    etaLine: String?,
    accentColor: Color,
    isAlerted: Boolean,
    isHome: Boolean,
    isWatch: Boolean,
    onSetHome: () -> Unit,
    onToggleWatch: () -> Unit,
    onFocus: () -> Unit
) {
    val borderCol = when {
        isHome -> RadarGreen
        isAlerted -> accentColor.copy(alpha = 0.6f)
        else -> RadarBorderSubtle
    }
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderCol),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onFocus)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(if (isHome) RadarGreen else if (isAlerted) accentColor else RadarBorderSubtle)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isHome) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = RadarGreen.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "МІЙ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RadarGreen,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isAlerted) accentColor else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (etaLine != null) {
                        Text(
                            text = etaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = ThreatUavAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onSetHome,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (isHome) Icons.Filled.Home else Icons.Outlined.Home,
                            contentDescription = "Зробити моїм",
                            tint = if (isHome) RadarGreen else TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onToggleWatch,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (isWatch) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "В обране",
                            tint = if (isWatch) ThreatUavAmber else TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onFocus,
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

private fun alertColor(state: RegionAlertState) = when (state) {
    RegionAlertState.CRITICAL -> ThreatBallisticRed
    RegionAlertState.WARNING -> ThreatUavAmber
    RegionAlertState.WATCH -> RadarCyan
    RegionAlertState.CLEAR -> RadarGreen
}
