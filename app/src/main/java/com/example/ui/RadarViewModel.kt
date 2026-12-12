package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.alerts.RadarAlertEngine
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.LatLon
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.local.WatchlistEntity
import com.example.data.model.AlertScopeMode
import com.example.data.model.AlertSettings
import com.example.data.model.AutoSyncHealth
import com.example.data.model.AutonomousFilterStats
import com.example.data.model.HomeLocation
import com.example.data.model.MapLayersConfig
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarSettings
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.repository.RadarRepository
import com.example.data.repository.SyncSummary
import com.example.data.telegram.TargetGeoParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MapFocusRequest(
    val coordinate: LatLon,
    val zoom: Float,
    val nonce: Long = System.currentTimeMillis()
)

data class RadarUiState(
    val isSyncing: Boolean = false,
    val lastSyncMillis: Long = 0L,
    val syncSummary: SyncSummary = SyncSummary(0, 0, 0),
    val autoSyncHealth: AutoSyncHealth = AutoSyncHealth.ACTIVE,
    val filterStats: AutonomousFilterStats = AutonomousFilterStats(),
    val settings: RadarSettings = RadarSettings(),
    val channels: List<TelegramChannelInfo> = emptyList(),
    val watchlist: List<WatchlistEntity> = emptyList(),
    val watchlistKeys: Set<String> = emptySet(),
    val parsedMessages: List<ParsedTelegramMessage> = emptyList(),
    val allTargets: List<RadarTarget> = emptyList(),
    val filteredTargets: List<RadarTarget> = emptyList(),
    val targetCountsByType: Map<ThreatType, Int> = emptyMap(),
    val cityTargetCounts: Map<String, Int> = emptyMap(),
    val regionStatuses: Map<String, RegionStatus> = emptyMap(),
    val raionStatuses: Map<String, RaionStatus> = emptyMap(),
    val activeAlertRegionsCount: Int = 0,
    val activeAlertRaionsCount: Int = 0,
    val totalTargetUnits: Int = 0,
    val homeRelevantTargets: List<RadarTarget> = emptyList(),
    val homeSectorAlertState: RegionAlertState = RegionAlertState.CLEAR,
    val nextThreatToHomeEtaMinutes: Int? = null,
    val activeThreatFilter: ThreatType? = null,
    val selectedTarget: RadarTarget? = null,
    val selectedCity: CityBoundary? = null,
    val selectedRaion: RaionBoundary? = null,
    val selectedOblast: OblastBoundary? = null,
    val focusRequest: MapFocusRequest? = null,
    val statusBanner: String? = null
) {
    val homeLocation: HomeLocation
        get() = settings.homeLocation

    val homeRaionStatus: RaionStatus?
        get() = settings.homeLocation.raionId?.let { raionStatuses[it] }

    val homeOblastStatus: RegionStatus?
        get() = settings.homeLocation.oblastId?.let { regionStatuses[it] }
}

class RadarViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = RadarRepository(application)
    private val alertEngine = RadarAlertEngine(application)

    private val syncState = MutableStateFlow(SyncUiMeta())
    private val filterState = MutableStateFlow<ThreatType?>(null)
    private val selectionState = MutableStateFlow(MapSelection())
    private val focusState = MutableStateFlow<MapFocusRequest?>(null)
    private val bannerState = MutableStateFlow<String?>(null)

    private var hasBaselineSnapshot = false
    private var lastAlertedTargetIds = emptySet<String>()
    private var previousTargetIds = emptySet<String>()
    private var previousRegionStates = emptyMap<String, RegionAlertState>()
    private var previousRaionStates = emptyMap<String, RegionAlertState>()

    private data class SyncUiMeta(
        val isSyncing: Boolean = false,
        val lastSyncMillis: Long = 0L,
        val summary: SyncSummary = SyncSummary(0, 0, 0),
        val hadSyncError: Boolean = false
    )

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private data class MapSelection(
        val targetId: String? = null,
        val cityId: String? = null,
        val raionId: String? = null,
        val oblastId: String? = null
    )

    private data class CoreSnapshot(
        val settings: RadarSettings,
        val channels: List<TelegramChannelInfo>,
        val watchlist: List<WatchlistEntity>,
        val watchlistKeys: Set<String>,
        val parsedMessages: List<ParsedTelegramMessage>,
        val filterStats: AutonomousFilterStats,
        val targets: List<RadarTarget>,
        val targetCountsByType: Map<ThreatType, Int>,
        val cityTargetCounts: Map<String, Int>,
        val regionStatuses: Map<String, RegionStatus>,
        val raionStatuses: Map<String, RaionStatus>,
        val activeAlertRegionsCount: Int,
        val activeAlertRaionsCount: Int,
        val totalTargetUnits: Int,
        val homeRelevantTargets: List<RadarTarget>,
        val homeSectorAlertState: RegionAlertState,
        val nextThreatToHomeEtaMinutes: Int?
    )

    private val coreSnapshotFlow = combine(
        repository.settingsFlow,
        repository.channelsFlow,
        repository.watchlistFlow,
        repository.cachedPostsFlow,
        repository.liveAlertsFlow
    ) { settings, channels, watchlist, cachedPosts, liveAlerts ->
        val now = System.currentTimeMillis()
        val filterResult = repository.filterCachedPosts(cachedPosts, channels)
        val liveMessages = filterResult.parsedMessages
        val combinedMessages = if (settings.isDemoMode) {
            (TargetGeoParser.generateShowcaseMessages(now) + liveMessages)
                .sortedByDescending { it.timestampMillis }
        } else {
            liveMessages
        }
        val weights = channels.associate { it.username to it.reliabilityWeight }
        val fusion = TargetGeoParser.fuseTargets(
            messages = combinedMessages,
            channelWeights = weights,
            nowMillis = now,
            retentionMinutes = settings.targetRetentionMinutes,
            liveAlerts = liveAlerts
        )

        val home = settings.homeLocation
        val watchKeys = watchlist.mapTo(HashSet(watchlist.size)) { it.key }
        val countsByType = fusion.targets.groupingBy { it.threatType }.eachCount()
        val cityCounts = buildMap<String, Int> {
            fusion.targets.forEach { t ->
                val cid = t.cityId
                if (cid != null) put(cid, (get(cid) ?: 0) + t.quantity)
            }
        }
        val alertRegionsCount = fusion.oblastStatuses.values.count { it.alertState != RegionAlertState.CLEAR }
        val alertRaionsCount = fusion.raionStatuses.values.count {
            it.alertState == RegionAlertState.CRITICAL || it.alertState == RegionAlertState.WARNING
        }
        val totalUnits = fusion.targets.sumOf { it.quantity }

        val relevantTargets: List<RadarTarget>
        val nextHomeEta: Int?
        val homeAlertState: RegionAlertState
        if (!home.isConfigured) {
            relevantTargets = fusion.targets
            nextHomeEta = null
            homeAlertState = RegionAlertState.CLEAR
        } else {
            val relList = mutableListOf<RadarTarget>()
            var minEta: Int? = null
            for (t in fusion.targets) {
                val eval = TargetGeoParser.evaluateHomeRelevance(t, home)
                if (eval.isRelevant) {
                    relList.add(t)
                    val e = eval.etaMinutes
                    if (e != null && (minEta == null || e < minEta)) {
                        minEta = e
                    }
                }
            }
            relevantTargets = relList
            val raionStatus = home.raionId?.let { fusion.raionStatuses[it] }
            val oblastStatus = home.oblastId?.let { fusion.oblastStatuses[it] }
            val raionEta = raionStatus?.etaMinutes
            nextHomeEta = listOfNotNull(minEta, raionEta).minOrNull()

            val targetMaxState = relList.maxByOrNull { it.threatType.priority }?.let { t ->
                when (t.threatType) {
                    ThreatType.BALLISTIC, ThreatType.CRUISE_MISSILE, ThreatType.AIR_ALERT -> RegionAlertState.CRITICAL
                    ThreatType.UAV, ThreatType.CAB_GLIDE_BOMB, ThreatType.AVIATION -> RegionAlertState.WARNING
                    else -> RegionAlertState.WATCH
                }
            }
            val directState = when {
                home.raionId != null && raionStatus != null -> raionStatus.alertState
                oblastStatus != null -> oblastStatus.alertState
                else -> RegionAlertState.CLEAR
            }
            homeAlertState = if (targetMaxState != null && targetMaxState.ordinal > directState.ordinal) {
                targetMaxState
            } else {
                directState
            }
        }

        CoreSnapshot(
            settings = settings,
            channels = channels,
            watchlist = watchlist,
            watchlistKeys = watchKeys,
            parsedMessages = combinedMessages,
            filterStats = filterResult.stats,
            targets = fusion.targets,
            targetCountsByType = countsByType,
            cityTargetCounts = cityCounts,
            regionStatuses = fusion.oblastStatuses,
            raionStatuses = fusion.raionStatuses,
            activeAlertRegionsCount = alertRegionsCount,
            activeAlertRaionsCount = alertRaionsCount,
            totalTargetUnits = totalUnits,
            homeRelevantTargets = relevantTargets,
            homeSectorAlertState = homeAlertState,
            nextThreatToHomeEtaMinutes = nextHomeEta
        )
    }

    private val uiExtrasFlow = combine(
        syncState,
        filterState,
        selectionState,
        focusState,
        bannerState
    ) { sync, filter, selection, focus, banner ->
        ExtrasSnapshot(sync, filter, selection, focus, banner)
    }

    private data class ExtrasSnapshot(
        val sync: SyncUiMeta,
        val filter: ThreatType?,
        val selection: MapSelection,
        val focus: MapFocusRequest?,
        val banner: String?
    )

    val uiState: StateFlow<RadarUiState> = combine(coreSnapshotFlow, uiExtrasFlow) { core, extras ->
        val filtered = if (extras.filter == null) {
            core.targets
        } else {
            core.targets.filter { it.threatType == extras.filter }
        }

        val resolvedTarget = extras.selection.targetId?.let { id ->
            core.targets.find { it.id == id }
        }
        val resolvedCity = extras.selection.cityId?.let { CityGazetteerData.findCityById(it) }
        val resolvedRaion = extras.selection.raionId?.let { RaionBoundariesData.findRaionById(it) }
        val resolvedOblast = extras.selection.oblastId?.let { OblastPolygonsData.findOblastById(it) }

        checkWatchlistVibration(core)
        evaluateAudioAndNotificationTriggers(core)

        val health = when {
            extras.sync.isSyncing -> AutoSyncHealth.SYNCING
            core.settings.refreshIntervalSeconds <= 0 -> AutoSyncHealth.MANUAL
            extras.sync.hadSyncError -> AutoSyncHealth.RETRYING
            else -> AutoSyncHealth.ACTIVE
        }

        RadarUiState(
            isSyncing = extras.sync.isSyncing,
            lastSyncMillis = extras.sync.lastSyncMillis,
            syncSummary = extras.sync.summary,
            autoSyncHealth = health,
            filterStats = core.filterStats,
            settings = core.settings,
            channels = core.channels,
            watchlist = core.watchlist,
            watchlistKeys = core.watchlistKeys,
            parsedMessages = core.parsedMessages,
            allTargets = core.targets,
            filteredTargets = filtered,
            targetCountsByType = core.targetCountsByType,
            cityTargetCounts = core.cityTargetCounts,
            regionStatuses = core.regionStatuses,
            raionStatuses = core.raionStatuses,
            activeAlertRegionsCount = core.activeAlertRegionsCount,
            activeAlertRaionsCount = core.activeAlertRaionsCount,
            totalTargetUnits = core.totalTargetUnits,
            homeRelevantTargets = core.homeRelevantTargets,
            homeSectorAlertState = core.homeSectorAlertState,
            nextThreatToHomeEtaMinutes = core.nextThreatToHomeEtaMinutes,
            activeThreatFilter = extras.filter,
            selectedTarget = resolvedTarget,
            selectedCity = resolvedCity,
            selectedRaion = resolvedRaion,
            selectedOblast = resolvedOblast,
            focusRequest = extras.focus,
            statusBanner = extras.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = RadarUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            refreshNow(silent = true)
        }
        viewModelScope.launch {
            repository.settingsFlow
                .map { it.refreshIntervalSeconds }
                .distinctUntilChanged()
                .collectLatest { intervalSec ->
                    if (intervalSec <= 0) return@collectLatest
                    while (isActive) {
                        val backoffSec = if (syncState.value.hadSyncError) 10 else intervalSec
                        delay(backoffSec * 1000L)
                        if (!syncState.value.isSyncing) {
                            performSync(silent = true)
                        }
                    }
                }
        }
        registerNetworkRecoveryCallback()
    }

    private fun registerNetworkRecoveryCallback() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != false
                if (hasInternet && uiState.value.settings.refreshIntervalSeconds > 0) {
                    val ageMs = System.currentTimeMillis() - syncState.value.lastSyncMillis
                    if (ageMs >= 6_000L && !syncState.value.isSyncing) {
                        refreshNow(silent = true)
                    }
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    override fun onCleared() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback?.let { cb ->
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        super.onCleared()
    }

    fun onForegroundResumed() {
        val intervalSec = uiState.value.settings.refreshIntervalSeconds
        if (intervalSec <= 0) return
        val ageMs = System.currentTimeMillis() - syncState.value.lastSyncMillis
        if (ageMs >= 10_000L && !syncState.value.isSyncing) {
            refreshNow(silent = true)
        }
    }

    fun refreshNow(silent: Boolean = false) {
        if (syncState.value.isSyncing) return
        viewModelScope.launch {
            performSync(silent = silent)
        }
    }

    private suspend fun performSync(silent: Boolean) {
        if (syncState.value.isSyncing) return
        syncState.update { it.copy(isSyncing = true) }
        val summary = runCatching { repository.syncEnabledChannels() }
            .getOrElse { SyncSummary(0, 0, 0, 0) }
        val isOnline = summary.onlineChannels > 0 || summary.liveAlertsCount > 0
        syncState.update {
            it.copy(
                isSyncing = false,
                lastSyncMillis = System.currentTimeMillis(),
                summary = summary,
                hadSyncError = !isOnline
            )
        }
        if (!silent) {
            val msg = if (isOnline) {
                "ABK_MONITOR: оновлено (${summary.onlineChannels}/${summary.totalChannels} кан., подій: ${summary.fetchedPosts})"
            } else {
                "Немає зв'язку з сервером — авто-повтор через 10 с"
            }
            showBanner(msg)
        }
    }

    fun setThreatFilter(type: ThreatType?) {
        filterState.value = if (filterState.value == type) null else type
    }

    fun selectTarget(target: RadarTarget?) {
        selectionState.value = MapSelection(targetId = target?.id)
    }

    fun selectCity(city: CityBoundary?) {
        selectionState.value = MapSelection(cityId = city?.id)
    }

    fun selectRaion(raion: RaionBoundary?) {
        selectionState.value = MapSelection(raionId = raion?.id)
    }

    fun selectOblast(oblast: OblastBoundary?) {
        selectionState.value = MapSelection(oblastId = oblast?.id)
    }

    fun clearSelection() {
        selectionState.value = MapSelection()
    }

    fun focusOnCoordinate(coord: LatLon, zoom: Float = 2.6f) {
        focusState.value = MapFocusRequest(coordinate = coord, zoom = zoom)
    }

    fun resetMapFocus() {
        focusState.value = MapFocusRequest(coordinate = LatLon(48.65, 31.2), zoom = 1.0f)
    }

    fun focusOnKyivDistricts() {
        focusState.value = MapFocusRequest(coordinate = LatLon(50.4501, 30.5234), zoom = 4.4f)
    }

    fun focusAndSelectCity(city: CityBoundary) {
        selectionState.value = MapSelection(cityId = city.id)
        val z = when (city.tier) {
            com.example.data.geo.CityTier.VILLAGE -> 3.5f
            com.example.data.geo.CityTier.DISTRICT_TOWN -> if (city.oblastId == "kyiv_city") 4.5f else 2.9f
            else -> 2.5f
        }
        focusOnCoordinate(city.center, z)
    }

    fun focusAndSelectRaion(raion: RaionBoundary) {
        selectionState.value = MapSelection(raionId = raion.id)
        val z = if (raion.oblastId == "kyiv_city") 4.5f else 2.5f
        focusOnCoordinate(raion.center, z)
    }

    fun focusAndSelectOblast(oblast: OblastBoundary) {
        selectionState.value = MapSelection(oblastId = oblast.id)
        focusOnCoordinate(oblast.center, if (oblast.id == "kyiv_city") 4.4f else 1.85f)
    }

    fun focusOnHomeLocation() {
        val coord = TargetGeoParser.resolveHomeCoordinate(uiState.value.settings.homeLocation)
        if (coord != null) {
            val home = uiState.value.settings.homeLocation
            val z = when {
                home.oblastId == "kyiv_city" -> 4.3f
                home.cityId != null -> 2.9f
                else -> 2.3f
            }
            focusOnCoordinate(coord, z)
        } else {
            resetMapFocus()
        }
    }

    fun setHomeCity(city: CityBoundary) {
        viewModelScope.launch {
            val home = HomeLocation(
                cityId = city.id,
                raionId = city.raionId,
                oblastId = city.oblastId,
                displayLabel = city.nameUk
            )
            repository.updateHomeLocation(home, autoScope = true)
            focusOnCoordinate(city.center, 2.7f)
            showBanner("Моє місто: ${city.nameUk}. Сповіщення налаштовано під ваш сектор")
        }
    }

    fun setHomeRaion(raion: RaionBoundary) {
        viewModelScope.launch {
            val home = HomeLocation(
                cityId = null,
                raionId = raion.id,
                oblastId = raion.oblastId,
                displayLabel = raion.nameUk
            )
            repository.updateHomeLocation(home, autoScope = true)
            focusOnCoordinate(raion.center, 2.4f)
            showBanner("Мій район: ${raion.nameUk}. Сповіщення налаштовано під ваш сектор")
        }
    }

    fun setHomeOblast(oblast: OblastBoundary) {
        viewModelScope.launch {
            val home = HomeLocation(
                cityId = null,
                raionId = null,
                oblastId = oblast.id,
                displayLabel = oblast.nameUk
            )
            repository.updateHomeLocation(home, autoScope = true)
            focusOnCoordinate(oblast.center, 1.9f)
            showBanner("Мій регіон: ${oblast.nameUk}. Сповіщення налаштовано під ваш сектор")
        }
    }

    fun clearHomeLocation() {
        viewModelScope.launch {
            repository.updateHomeLocation(HomeLocation(), autoScope = true)
            showBanner("Прив'язку до міста знято — показано всю Україну")
        }
    }

    fun setAlertScopeMode(mode: AlertScopeMode) {
        viewModelScope.launch {
            repository.updateAlertSettings {
                it.copy(
                    scopeMode = mode,
                    notifyScopeWatchlistOnly = mode == AlertScopeMode.WATCHLIST_ONLY
                )
            }
        }
    }

    fun toggleChannel(username: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleChannel(username, enabled)
            if (enabled) {
                refreshNow(silent = true)
            }
        }
    }

    fun enableAllPopularChannels() {
        viewModelScope.launch {
            repository.enableAllPopularChannels()
            showBanner("Увімкнено всі популярні Telegram-канали моніторингу")
            refreshNow(silent = true)
        }
    }

    fun addCustomChannel(input: String, title: String) {
        viewModelScope.launch {
            val res = repository.addCustomChannel(input, title)
            res.onSuccess { ch ->
                showBanner("Канал @${ch.username} додано (${ch.syncStatus.labelRu})")
            }.onFailure { err ->
                showBanner(err.message ?: "Помилка додавання каналу")
            }
        }
    }

    fun removeCustomChannel(username: String) {
        viewModelScope.launch {
            repository.removeCustomChannel(username)
            showBanner("Канал @$username видалено")
        }
    }

    fun toggleWatchlist(kind: String, refId: String, displayName: String) {
        viewModelScope.launch {
            val key = "$kind:$refId"
            val exists = uiState.value.watchlistKeys.contains(key)
            repository.toggleWatchlist(kind, refId, displayName, exists)
            showBanner(if (exists) "$displayName видалено зі спостереження" else "$displayName додано до спостереження")
        }
    }

    fun updateRadarTitle(title: String) {
        viewModelScope.launch { repository.updateTitle(title) }
    }

    fun updateRefreshInterval(seconds: Int) {
        viewModelScope.launch { repository.updateRefreshInterval(seconds) }
    }

    fun updateRetentionMinutes(minutes: Int) {
        viewModelScope.launch { repository.updateRetentionMinutes(minutes) }
    }

    fun updateVibrateWatchlist(enabled: Boolean) {
        viewModelScope.launch { repository.updateVibrateWatchlist(enabled) }
    }

    fun updateDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateDemoMode(enabled)
            showBanner(
                if (enabled) "Увімкнено демо-режим симуляції цілей"
                else "Демо-режим вимкнено, показано лише реальні дані"
            )
        }
    }

    fun updateTargetScale(scale: Float) {
        viewModelScope.launch { repository.updateTargetScale(scale) }
    }

    fun updateAnimateTargetMotion(enabled: Boolean) {
        viewModelScope.launch { repository.updateAnimateTargetMotion(enabled) }
    }

    fun updateLayers(transform: (MapLayersConfig) -> MapLayersConfig) {
        viewModelScope.launch { repository.updateLayers(transform) }
    }

    fun updateAlertSettings(transform: (AlertSettings) -> AlertSettings) {
        viewModelScope.launch { repository.updateAlertSettings(transform) }
    }

    fun testAudioAlert() {
        val alerts = uiState.value.settings.alerts
        alertEngine.playPreview(alerts.soundProfile, alerts.alertVolumePercent)
        showBanner("Тест звуку: ${alerts.soundProfile.labelRu} (${alerts.alertVolumePercent}%)")
    }

    fun testNotification() {
        if (!alertEngine.hasNotificationPermission()) {
            showBanner("Дозвольте сповіщення у системному запиті Android")
            return
        }
        alertEngine.sendTestNotification(
            radarTitle = uiState.value.settings.radarTitle,
            homeLabel = uiState.value.settings.homeLocation.displayLabel
        )
        showBanner("Тестове сповіщення надіслано")
    }

    fun hasNotificationPermission(): Boolean = alertEngine.hasNotificationPermission()

    suspend fun exportChannelsJson(): String = repository.exportChannelsJson()

    fun importChannelsJson(raw: String) {
        viewModelScope.launch {
            val res = repository.importChannelsJson(raw)
            res.onSuccess { count ->
                showBanner("Імпортовано каналів: $count")
                refreshNow(silent = true)
            }.onFailure {
                showBanner("Помилка формату JSON списку каналів")
            }
        }
    }

    fun dismissBanner() {
        bannerState.value = null
    }

    private fun showBanner(message: String) {
        bannerState.value = message
    }

    private fun checkWatchlistVibration(core: CoreSnapshot) {
        if (!core.settings.vibrateOnWatchlistThreat) return
        val home = core.settings.homeLocation
        val watchOblasts = core.watchlist.filter { it.kind == "oblast" }.map { it.refId }.toSet()
        val watchRaions = core.watchlist.filter { it.kind == "raion" }.map { it.refId }.toSet()
        val watchCities = core.watchlist.filter { it.kind == "city" }.map { it.refId }.toSet()

        if (!home.isConfigured && core.watchlist.isEmpty()) return

        val matchingNew = core.targets.filter { t ->
            t.id !in lastAlertedTargetIds && (
                (home.isConfigured && TargetGeoParser.evaluateHomeRelevance(t, home).isRelevant) ||
                    (t.oblastId != null && t.oblastId in watchOblasts) ||
                    (t.raionId != null && t.raionId in watchRaions) ||
                    (t.cityId != null && t.cityId in watchCities)
                )
        }
        if (matchingNew.isNotEmpty()) {
            lastAlertedTargetIds = core.targets.map { it.id }.toSet()
            triggerVibration()
        } else if (lastAlertedTargetIds.isEmpty() && core.targets.isNotEmpty()) {
            lastAlertedTargetIds = core.targets.map { it.id }.toSet()
        }
    }

    private fun evaluateAudioAndNotificationTriggers(core: CoreSnapshot) {
        val currentIds = core.targets.map { it.id }.toSet()
        val currentRegions = core.regionStatuses.mapValues { it.value.alertState }
        val currentRaions = core.raionStatuses.mapValues { it.value.alertState }

        if (!hasBaselineSnapshot) {
            hasBaselineSnapshot = true
            previousTargetIds = currentIds
            previousRegionStates = currentRegions
            previousRaionStates = currentRaions
            return
        }

        val alertCfg = core.settings.alerts
        val home = core.settings.homeLocation
        val effectiveScope = when {
            alertCfg.scopeMode == AlertScopeMode.MY_LOCATION_AND_CORRIDOR && home.isConfigured ->
                AlertScopeMode.MY_LOCATION_AND_CORRIDOR
            alertCfg.scopeMode == AlertScopeMode.WATCHLIST_ONLY || alertCfg.notifyScopeWatchlistOnly ->
                AlertScopeMode.WATCHLIST_ONLY
            else -> AlertScopeMode.ALL_UKRAINE
        }

        val watchOblasts = core.watchlist.filter { it.kind == "oblast" }.map { it.refId }.toSet()
        val watchRaions = core.watchlist.filter { it.kind == "raion" }.map { it.refId }.toSet()
        val watchCities = core.watchlist.filter { it.kind == "city" }.map { it.refId }.toSet()

        val newTargets = core.targets.filter { target ->
            if (target.id in previousTargetIds) return@filter false
            val typeAllowed = when (target.threatType) {
                ThreatType.BALLISTIC, ThreatType.CRUISE_MISSILE, ThreatType.AVIATION ->
                    alertCfg.notifyOnBallisticAndMissiles
                ThreatType.UAV, ThreatType.CAB_GLIDE_BOMB, ThreatType.RECON_DRONE ->
                    alertCfg.notifyOnUavAndCab
                else -> false
            }
            if (!typeAllowed) return@filter false

            when (effectiveScope) {
                AlertScopeMode.MY_LOCATION_AND_CORRIDOR ->
                    TargetGeoParser.evaluateHomeRelevance(target, home).isRelevant
                AlertScopeMode.WATCHLIST_ONLY ->
                    (target.oblastId != null && target.oblastId in watchOblasts) ||
                        (target.raionId != null && target.raionId in watchRaions) ||
                        (target.cityId != null && target.cityId in watchCities)
                AlertScopeMode.ALL_UKRAINE -> true
            }
        }

        // Trigger alert when user's chosen Home Raion or Oblast transitions into active alert
        val activatedHomeAlerts = mutableListOf<Pair<String, RegionAlertState>>()
        if (home.isConfigured) {
            if (home.raionId != null) {
                val prev = previousRaionStates[home.raionId] ?: RegionAlertState.CLEAR
                val curr = currentRaions[home.raionId] ?: RegionAlertState.CLEAR
                val becameAlert = (prev == RegionAlertState.CLEAR || prev == RegionAlertState.WATCH) &&
                    (curr == RegionAlertState.WARNING || curr == RegionAlertState.CRITICAL)
                if (becameAlert && newTargets.none { it.raionId == home.raionId }) {
                    activatedHomeAlerts.add(home.displayLabel to curr)
                }
            } else if (home.oblastId != null) {
                val prev = previousRegionStates[home.oblastId] ?: RegionAlertState.CLEAR
                val curr = currentRegions[home.oblastId] ?: RegionAlertState.CLEAR
                val becameAlert = (prev == RegionAlertState.CLEAR || prev == RegionAlertState.WATCH) &&
                    (curr == RegionAlertState.WARNING || curr == RegionAlertState.CRITICAL)
                if (becameAlert && newTargets.none { it.oblastId == home.oblastId }) {
                    activatedHomeAlerts.add(home.displayLabel to curr)
                }
            }
        }

        val clearedRegions = if (alertCfg.notifyOnAllClear) {
            when (effectiveScope) {
                AlertScopeMode.MY_LOCATION_AND_CORRIDOR -> {
                    val rid = home.raionId
                    val oid = home.oblastId
                    if (rid != null) {
                        val prev = previousRaionStates[rid]
                        val curr = currentRaions[rid]
                        val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                        if (wasActive && curr == RegionAlertState.CLEAR) listOf(home.displayLabel) else emptyList()
                    } else if (oid != null) {
                        val prev = previousRegionStates[oid]
                        val curr = currentRegions[oid]
                        val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                        if (wasActive && curr == RegionAlertState.CLEAR) listOf(home.displayLabel) else emptyList()
                    } else emptyList()
                }
                else -> {
                    val clearedRaionNames = currentRaions.entries.mapNotNull { (raionId, state) ->
                        val prev = previousRaionStates[raionId]
                        val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                        val raion = RaionBoundariesData.findRaionById(raionId)
                        val scopeOk = effectiveScope == AlertScopeMode.ALL_UKRAINE ||
                            raionId in watchRaions ||
                            (raion != null && raion.oblastId in watchOblasts)
                        if (wasActive && state == RegionAlertState.CLEAR && scopeOk) raion?.nameUk else null
                    }
                    if (clearedRaionNames.isNotEmpty()) {
                        clearedRaionNames
                    } else {
                        currentRegions.entries.mapNotNull { (oblastId, state) ->
                            val prev = previousRegionStates[oblastId]
                            val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                            val scopeOk = effectiveScope == AlertScopeMode.ALL_UKRAINE || oblastId in watchOblasts
                            if (wasActive && state == RegionAlertState.CLEAR && scopeOk) {
                                OblastPolygonsData.findOblastById(oblastId)?.nameUk
                            } else null
                        }
                    }
                }
            }
        } else {
            emptyList()
        }

        previousTargetIds = currentIds
        previousRegionStates = currentRegions
        previousRaionStates = currentRaions

        if (newTargets.isNotEmpty() || activatedHomeAlerts.isNotEmpty() || clearedRegions.isNotEmpty()) {
            alertEngine.dispatchTargetAlerts(
                newTargets = newTargets,
                activatedHomeAlerts = activatedHomeAlerts,
                clearedRegions = clearedRegions,
                settings = alertCfg,
                homeLocation = home,
                radarTitle = core.settings.radarTitle
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun triggerVibration() {
        val ctx = getApplication<Application>()
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator.vibrate(180)
                }
            }
        } catch (_: Exception) {
        }
    }
}
