package com.example.ui

import android.app.Application
import android.content.Context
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
import com.example.data.local.WatchlistEntity
import com.example.data.model.AlertSettings
import com.example.data.model.MapLayersConfig
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarSettings
import com.example.data.model.RadarTarget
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
import kotlinx.coroutines.flow.combine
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
    val settings: RadarSettings = RadarSettings(),
    val channels: List<TelegramChannelInfo> = emptyList(),
    val watchlist: List<WatchlistEntity> = emptyList(),
    val parsedMessages: List<ParsedTelegramMessage> = emptyList(),
    val allTargets: List<RadarTarget> = emptyList(),
    val filteredTargets: List<RadarTarget> = emptyList(),
    val regionStatuses: Map<String, RegionStatus> = emptyMap(),
    val activeThreatFilter: ThreatType? = null,
    val selectedTarget: RadarTarget? = null,
    val selectedCity: CityBoundary? = null,
    val selectedOblast: OblastBoundary? = null,
    val focusRequest: MapFocusRequest? = null,
    val statusBanner: String? = null
) {
    val activeAlertRegionsCount: Int
        get() = regionStatuses.values.count { it.alertState != RegionAlertState.CLEAR }

    val totalTargetUnits: Int
        get() = allTargets.sumOf { it.quantity }

    val watchlistKeys: Set<String>
        get() = watchlist.map { it.key }.toSet()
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

    private data class SyncUiMeta(
        val isSyncing: Boolean = false,
        val lastSyncMillis: Long = 0L,
        val summary: SyncSummary = SyncSummary(0, 0, 0)
    )

    private data class MapSelection(
        val targetId: String? = null,
        val cityId: String? = null,
        val oblastId: String? = null
    )

    private data class CoreSnapshot(
        val settings: RadarSettings,
        val channels: List<TelegramChannelInfo>,
        val watchlist: List<WatchlistEntity>,
        val parsedMessages: List<ParsedTelegramMessage>,
        val targets: List<RadarTarget>,
        val regionStatuses: Map<String, RegionStatus>
    )

    private val coreSnapshotFlow = combine(
        repository.settingsFlow,
        repository.channelsFlow,
        repository.watchlistFlow,
        repository.cachedPostsFlow
    ) { settings, channels, watchlist, cachedPosts ->
        val now = System.currentTimeMillis()
        val liveMessages = repository.parseCachedPosts(cachedPosts, channels)
        val combinedMessages = if (settings.isDemoMode) {
            (TargetGeoParser.generateShowcaseMessages(now) + liveMessages)
                .sortedByDescending { it.timestampMillis }
        } else {
            liveMessages
        }
        val weights = channels.associate { it.username to it.reliabilityWeight }
        val (targets, regionStatuses) = TargetGeoParser.fuseTargets(
            messages = combinedMessages,
            channelWeights = weights,
            nowMillis = now,
            retentionMinutes = settings.targetRetentionMinutes
        )
        CoreSnapshot(
            settings = settings,
            channels = channels,
            watchlist = watchlist,
            parsedMessages = combinedMessages,
            targets = targets,
            regionStatuses = regionStatuses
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
        val resolvedOblast = extras.selection.oblastId?.let { OblastPolygonsData.findOblastById(it) }

        checkWatchlistVibration(core)
        evaluateAudioAndNotificationTriggers(core)

        RadarUiState(
            isSyncing = extras.sync.isSyncing,
            lastSyncMillis = extras.sync.lastSyncMillis,
            syncSummary = extras.sync.summary,
            settings = core.settings,
            channels = core.channels,
            watchlist = core.watchlist,
            parsedMessages = core.parsedMessages,
            allTargets = core.targets,
            filteredTargets = filtered,
            regionStatuses = core.regionStatuses,
            activeThreatFilter = extras.filter,
            selectedTarget = resolvedTarget,
            selectedCity = resolvedCity,
            selectedOblast = resolvedOblast,
            focusRequest = extras.focus,
            statusBanner = extras.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = RadarUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            refreshNow()
        }
        // Auto-refresh scheduler honoring user interval
        viewModelScope.launch {
            while (isActive) {
                val intervalSec = uiState.value.settings.refreshIntervalSeconds
                if (intervalSec > 0) {
                    delay(intervalSec * 1000L)
                    if (!syncState.value.isSyncing) {
                        refreshNow(silent = true)
                    }
                } else {
                    delay(5000L)
                }
            }
        }
    }

    fun refreshNow(silent: Boolean = false) {
        if (syncState.value.isSyncing) return
        viewModelScope.launch {
            syncState.update { it.copy(isSyncing = true) }
            val summary = repository.syncEnabledChannels()
            syncState.update {
                it.copy(
                    isSyncing = false,
                    lastSyncMillis = System.currentTimeMillis(),
                    summary = summary
                )
            }
            if (!silent) {
                val msg = if (summary.onlineChannels > 0) {
                    "Опрошено каналов: ${summary.onlineChannels}/${summary.totalChannels}, сообщений: ${summary.fetchedPosts}"
                } else {
                    "Нет связи с Telegram (проверьте интернет или включите Демо-режим)"
                }
                showBanner(msg)
            }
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

    fun toggleChannel(username: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleChannel(username, enabled)
        }
    }

    fun addCustomChannel(input: String, title: String) {
        viewModelScope.launch {
            val res = repository.addCustomChannel(input, title)
            res.onSuccess { ch ->
                showBanner("Канал @${ch.username} добавлен (${ch.syncStatus.labelRu})")
            }.onFailure { err ->
                showBanner(err.message ?: "Ошибка добавления канала")
            }
        }
    }

    fun removeCustomChannel(username: String) {
        viewModelScope.launch {
            repository.removeCustomChannel(username)
            showBanner("Канал @$username удалён")
        }
    }

    fun toggleWatchlist(kind: String, refId: String, displayName: String) {
        viewModelScope.launch {
            val key = "$kind:$refId"
            val exists = uiState.value.watchlistKeys.contains(key)
            repository.toggleWatchlist(kind, refId, displayName, exists)
            showBanner(if (exists) "$displayName убран из наблюдения" else "$displayName добавлен в наблюдение")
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
                if (enabled) "Включён демо-режим симуляции целей"
                else "Демо-режим выключен, показаны только реальные данные"
            )
        }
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
        showBanner("Тест звука: ${alerts.soundProfile.labelRu} (${alerts.alertVolumePercent}%)")
    }

    fun testNotification() {
        if (!alertEngine.hasNotificationPermission()) {
            showBanner("Разрешите уведомления в системном запросе Android")
            return
        }
        alertEngine.sendTestNotification(uiState.value.settings.radarTitle)
        showBanner("Тестовое уведомление отправлено")
    }

    fun hasNotificationPermission(): Boolean = alertEngine.hasNotificationPermission()

    suspend fun exportChannelsJson(): String = repository.exportChannelsJson()

    fun importChannelsJson(raw: String) {
        viewModelScope.launch {
            val res = repository.importChannelsJson(raw)
            res.onSuccess { count ->
                showBanner("Импортировано каналов: $count")
                refreshNow(silent = true)
            }.onFailure {
                showBanner("Ошибка формата JSON списка каналов")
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
        if (!core.settings.vibrateOnWatchlistThreat || core.watchlist.isEmpty()) return
        val watchOblasts = core.watchlist.filter { it.kind == "oblast" }.map { it.refId }.toSet()
        val watchCities = core.watchlist.filter { it.kind == "city" }.map { it.refId }.toSet()

        val matchingNew = core.targets.filter { t ->
            t.id !in lastAlertedTargetIds && (
                (t.oblastId != null && t.oblastId in watchOblasts) ||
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

        if (!hasBaselineSnapshot) {
            hasBaselineSnapshot = true
            previousTargetIds = currentIds
            previousRegionStates = currentRegions
            return
        }

        val alertCfg = core.settings.alerts
        val watchOblasts = core.watchlist.filter { it.kind == "oblast" }.map { it.refId }.toSet()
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

            if (alertCfg.notifyScopeWatchlistOnly) {
                (target.oblastId != null && target.oblastId in watchOblasts) ||
                    (target.cityId != null && target.cityId in watchCities)
            } else {
                true
            }
        }

        val clearedRegions = if (alertCfg.notifyOnAllClear) {
            currentRegions.entries.mapNotNull { (oblastId, state) ->
                val prev = previousRegionStates[oblastId]
                val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                val scopeOk = !alertCfg.notifyScopeWatchlistOnly || oblastId in watchOblasts
                if (wasActive && state == RegionAlertState.CLEAR && scopeOk) {
                    OblastPolygonsData.findOblastById(oblastId)?.nameRu
                } else {
                    null
                }
            }
        } else {
            emptyList()
        }

        previousTargetIds = currentIds
        previousRegionStates = currentRegions

        if (newTargets.isNotEmpty() || clearedRegions.isNotEmpty()) {
            alertEngine.dispatchTargetAlerts(
                newTargets = newTargets,
                clearedRegions = clearedRegions,
                settings = alertCfg,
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
