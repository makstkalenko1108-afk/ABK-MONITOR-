package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.repository.SyncSummary
import com.example.data.telegram.TargetGeoParser
import com.example.service.RadarMonitorService
import com.example.service.RadarSyncCoordinator
import com.example.service.SyncUiMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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

    private val coordinator = RadarSyncCoordinator.getInstance(application)
    private val repository = coordinator.repository
    private val alertEngine = coordinator.alertEngine

    private val syncState = coordinator.syncState
    private val filterState = MutableStateFlow<ThreatType?>(null)
    private val selectionState = MutableStateFlow(MapSelection())
    private val focusState = MutableStateFlow<MapFocusRequest?>(null)
    private val bannerState = MutableStateFlow<String?>(null)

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
            liveAlerts = liveAlerts,
            alertAuthoritativeChannels = setOf("ukrainealarmsignal")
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
                TargetGeoParser.threatToAlertState(t.threatType)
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
    }.flowOn(Dispatchers.Default).conflate()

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
                .map { it.alerts.backgroundMonitoringEnabled to it.refreshIntervalSeconds }
                .distinctUntilChanged()
                .collectLatest { (bgEnabled, intervalSec) ->
                    RadarMonitorService.syncServiceState(
                        getApplication(),
                        shouldRun = bgEnabled && intervalSec > 0
                    )
                }
        }
        viewModelScope.launch {
            repository.settingsFlow
                .map { it.refreshIntervalSeconds }
                .distinctUntilChanged()
                .collectLatest { intervalSec ->
                    if (intervalSec <= 0) return@collectLatest
                    while (isActive) {
                        val backoffSec = if (syncState.value.hadSyncError) 5 else intervalSec.coerceAtLeast(4)
                        delay(backoffSec * 1000L)
                        val elapsedMs = System.currentTimeMillis() - syncState.value.lastSyncMillis
                        if (!syncState.value.isSyncing && elapsedMs >= (backoffSec * 1000L - 400L)) {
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
                    if (ageMs >= 3_500L && !syncState.value.isSyncing) {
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
        if (ageMs >= 4_000L && !syncState.value.isSyncing) {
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
        val summary = coordinator.performSync()
        val isOnline = summary.onlineChannels > 0 || summary.liveAlertsCount > 0
        if (!silent) {
            val msg = if (isOnline) {
                "ABK_MONITOR: оновлено (${summary.onlineChannels}/${summary.totalChannels} кан., подій: ${summary.fetchedPosts})"
            } else {
                "Немає зв'язку з сервером — авто-повтор через 5 с"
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

    fun updateChatNickname(nickname: String) {
        val clean = nickname.trim().replace(Regex("\\s+"), " ").take(40)
        viewModelScope.launch {
            repository.updateChatNickname(clean)
            showBanner(
                if (clean.isBlank()) "Нік у чаті скинуто до стандартного"
                else "Нік у чаті збережено: $clean"
            )
        }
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
            if (enabled) {
                coordinator.evaluateAlertsFromLatestDb()
            }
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

    fun toggleQuickAudioMute() {
        val alerts = uiState.value.settings.alerts
        val currentlyActive = alerts.soundAlertsEnabled || alerts.voiceAlertsEnabled
        val nextEnabled = !currentlyActive
        viewModelScope.launch {
            repository.updateAlertSettings {
                it.copy(
                    soundAlertsEnabled = nextEnabled,
                    voiceAlertsEnabled = nextEnabled
                )
            }
            showBanner(
                if (nextEnabled) "Звук і голосові сповіщення увімкнено"
                else "Звук і голосові сповіщення вимкнено"
            )
        }
    }

    fun testAudioAlert() {
        val alerts = uiState.value.settings.alerts
        alertEngine.playPreview(alerts.soundProfile, alerts.alertVolumePercent)
        showBanner("Тест звуку: ${alerts.soundProfile.labelRu} (${alerts.alertVolumePercent}%)")
    }

    fun previewVoice(phrase: String) {
        val alerts = uiState.value.settings.alerts
        alertEngine.previewVoicePhrase(phrase, alerts.alertVolumePercent)
        showBanner("Голосове сповіщення: $phrase")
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
}
