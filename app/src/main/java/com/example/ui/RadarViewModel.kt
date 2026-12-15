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
import com.example.data.local.HistoricalEventEntity
import com.example.data.local.WatchlistEntity
import com.example.data.model.AlertScopeMode
import com.example.data.model.AlertSettings
import com.example.data.model.AnalyticsSnapshot
import com.example.data.model.AutoSyncHealth
import com.example.data.model.AutonomousFilterStats
import com.example.data.model.DisputeResolutionStatus
import com.example.data.model.DisputedMessageItem
import com.example.data.model.FlashEffectEvent
import com.example.data.model.HeatmapPoint
import com.example.data.model.HomeLocation
import com.example.data.model.LiveRegionAlert
import com.example.data.model.MapLayersConfig
import com.example.data.model.MotionCue
import com.example.data.model.NeedsReviewMessageItem
import com.example.data.model.OperatorTrackMutation
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarSettings
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.ReviewDecisionRecord
import com.example.data.model.ReviewStatus
import com.example.data.model.TacticalEventKind
import com.example.data.model.TacticalEventMarker
import com.example.data.model.TargetSourceKind
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.repository.AnalyticsEngine
import com.example.data.repository.SyncSummary
import com.example.data.telegram.TargetGeoParser
import com.example.service.RadarMonitorService
import com.example.service.RadarSyncCoordinator
import com.example.service.SyncUiMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MapFocusRequest(
    val coordinate: LatLon,
    val zoom: Float,
    val nonce: Long = System.currentTimeMillis()
)

data class TimelinePlaybackState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis(),
    val windowStartMillis: Long = System.currentTimeMillis() - 24L * 60 * 60_000L,
    val windowEndMillis: Long = System.currentTimeMillis(),
    val speedMultiplier: Int = 5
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
    val tacticalEvents: List<TacticalEventMarker> = emptyList(),
    val disputedMessages: List<DisputedMessageItem> = emptyList(),
    val needsReviewMessages: List<NeedsReviewMessageItem> = emptyList(),
    val manualTargets: List<RadarTarget> = emptyList(),
    val analyticsSnapshot: AnalyticsSnapshot = AnalyticsSnapshot(),
    val heatmapPoints: List<HeatmapPoint> = emptyList(),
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
    val followedTargetId: String? = null,
    val flashEvent: FlashEffectEvent? = null,
    val timelineState: TimelinePlaybackState = TimelinePlaybackState(),
    val focusRequest: MapFocusRequest? = null,
    val statusBanner: String? = null,
    val isOperatorUnlocked: Boolean = false
) {
    val homeLocation: HomeLocation
        get() = settings.homeLocation

    val homeRaionStatus: RaionStatus?
        get() = settings.homeLocation.raionId?.let { raionStatuses[it] }

    val homeOblastStatus: RegionStatus?
        get() = settings.homeLocation.oblastId?.let { regionStatuses[it] }

    val pendingDisputesCount: Int
        get() = disputedMessages.count { it.status == DisputeResolutionStatus.PENDING }

    val pendingNeedsReviewCount: Int
        get() = needsReviewMessages.count { it.status == ReviewStatus.PENDING }
}

class RadarViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = RadarSyncCoordinator.getInstance(application)
    private val repository = coordinator.repository
    private val alertEngine = coordinator.alertEngine

    private val syncState = coordinator.syncState
    private val flashFlow = coordinator.latestFlashEvent
    private val filterState = MutableStateFlow<ThreatType?>(null)
    private val selectionState = MutableStateFlow(MapSelection())
    private val followTargetState = MutableStateFlow<String?>(null)
    private val timelineFlow = MutableStateFlow(TimelinePlaybackState())
    private val focusState = MutableStateFlow<MapFocusRequest?>(null)
    private val bannerState = MutableStateFlow<String?>(null)
    private val operatorUnlockedState = MutableStateFlow(false)

    companion object {
        const val OPERATOR_ACCESS_CODE = "abk4308_tyv"
    }

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var timelineTickerJob: Job? = null

    private data class MapSelection(
        val targetId: String? = null,
        val cityId: String? = null,
        val raionId: String? = null,
        val oblastId: String? = null
    )

    private data class SourcesBundle(
        val settings: RadarSettings,
        val channels: List<TelegramChannelInfo>,
        val watchlist: List<WatchlistEntity>,
        val cachedPosts: List<com.example.data.local.CachedPostEntity>,
        val liveAlerts: List<LiveRegionAlert>
    )

    private data class OperatorAndHistoryBundle(
        val manualTargets: List<RadarTarget>,
        val disputes: List<DisputedMessageItem>,
        val historical7d: List<HistoricalEventEntity>,
        val trackMutations: List<OperatorTrackMutation>,
        val reviewDecisions: Map<String, ReviewDecisionRecord>
    )

    private data class CoreSnapshot(
        val settings: RadarSettings,
        val channels: List<TelegramChannelInfo>,
        val watchlist: List<WatchlistEntity>,
        val watchlistKeys: Set<String>,
        val parsedMessages: List<ParsedTelegramMessage>,
        val filterStats: AutonomousFilterStats,
        val targets: List<RadarTarget>,
        val tacticalEvents: List<TacticalEventMarker>,
        val disputedMessages: List<DisputedMessageItem>,
        val needsReviewMessages: List<NeedsReviewMessageItem>,
        val manualTargets: List<RadarTarget>,
        val effectiveHistory7d: List<HistoricalEventEntity>,
        val analyticsSnapshot: AnalyticsSnapshot,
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

    private val sourcesBundleFlow = combine(
        repository.settingsFlow,
        repository.channelsFlow,
        repository.watchlistFlow,
        repository.cachedPostsFlow,
        repository.liveAlertsFlow
    ) { settings, channels, watchlist, cachedPosts, liveAlerts ->
        SourcesBundle(settings, channels, watchlist, cachedPosts, liveAlerts)
    }

    private val operatorBundleFlow = combine(
        repository.manualTargetsFlow,
        repository.disputedMessagesFlow,
        repository.historicalEvents7dFlow,
        repository.operatorTrackMutationsFlow,
        repository.reviewDecisionsFlow
    ) { manualTargets, disputes, historical7d, trackMutations, reviewDecisions ->
        OperatorAndHistoryBundle(manualTargets, disputes, historical7d, trackMutations, reviewDecisions)
    }

    private val coreSnapshotFlow = combine(
        sourcesBundleFlow,
        operatorBundleFlow
    ) { src, op ->
        val settings = src.settings
        val channels = src.channels
        val watchlist = src.watchlist
        val now = System.currentTimeMillis()
        val filterResult = repository.filterCachedPosts(src.cachedPosts, channels)
        val liveMessages = filterResult.parsedMessages
        val combinedMessages = if (settings.isDemoMode) {
            (TargetGeoParser.generateShowcaseMessages(now) + liveMessages)
                .sortedByDescending { it.timestampMillis }
        } else {
            liveMessages
        }
        val weights = channels.associate { it.username to it.reliabilityWeight }
        val resolvedDisputes = op.disputes
            .filter { it.status != DisputeResolutionStatus.PENDING }
            .associate { it.id to it.status }

        val fusion = TargetGeoParser.fuseTargets(
            messages = combinedMessages,
            channelWeights = weights,
            nowMillis = now,
            retentionMinutes = settings.targetRetentionMinutes,
            liveAlerts = src.liveAlerts,
            alertAuthoritativeChannels = setOf("ukrainealarmsignal"),
            manualTargets = op.manualTargets,
            resolvedDisputes = resolvedDisputes,
            homeLocation = settings.homeLocation,
            needsReviewCandidates = filterResult.needsReviewCandidates,
            reviewDecisions = op.reviewDecisions,
            operatorTrackMutations = op.trackMutations
        )

        val mergedDisputes = (op.disputes + fusion.disputedMessages)
            .distinctBy { it.id }
            .sortedByDescending { it.timestampMillis }

        val effectiveHistory = if (op.historical7d.isEmpty() && settings.isDemoMode) {
            AnalyticsEngine.generateDemoHistoricalEvents(now)
        } else {
            op.historical7d
        }
        val analyticsSnapshot = AnalyticsEngine.computeAnalyticsSnapshot(
            rawEvents = effectiveHistory,
            nowMillis = now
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
            tacticalEvents = fusion.tacticalEvents,
            disputedMessages = mergedDisputes,
            needsReviewMessages = fusion.needsReviewMessages,
            manualTargets = op.manualTargets,
            effectiveHistory7d = effectiveHistory,
            analyticsSnapshot = analyticsSnapshot,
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

    private val extrasBaseFlow = combine(
        syncState,
        filterState,
        selectionState,
        focusState,
        bannerState
    ) { sync, filter, selection, focus, banner ->
        ExtrasBase(sync, filter, selection, focus, banner)
    }

    private val extrasFlow = combine(
        extrasBaseFlow,
        followTargetState,
        timelineFlow,
        flashFlow,
        operatorUnlockedState
    ) { base, followedId, timeline, flash, unlocked ->
        ExtrasSnapshot(base, followedId, timeline, flash, unlocked)
    }

    private data class ExtrasBase(
        val sync: SyncUiMeta,
        val filter: ThreatType?,
        val selection: MapSelection,
        val focus: MapFocusRequest?,
        val banner: String?
    )

    private data class ExtrasSnapshot(
        val base: ExtrasBase,
        val followedTargetId: String?,
        val timeline: TimelinePlaybackState,
        val flash: FlashEffectEvent?,
        val isOperatorUnlocked: Boolean
    )

    val uiState: StateFlow<RadarUiState> = combine(coreSnapshotFlow, extrasFlow) { core, extras ->
        val (displayTargets, displayEvents) = if (extras.timeline.isActive) {
            val events24h = core.effectiveHistory7d.filter {
                it.timestampMillis >= extras.timeline.windowStartMillis
            }
            AnalyticsEngine.reconstructTimelineAt(events24h, extras.timeline.timestampMillis)
        } else {
            core.targets to core.tacticalEvents
        }

        val filtered = if (extras.base.filter == null) {
            displayTargets
        } else {
            displayTargets.filter { it.threatType == extras.base.filter }
        }

        val resolvedTarget = extras.base.selection.targetId?.let { id ->
            displayTargets.find { it.id == id }
        }
        val resolvedCity = extras.base.selection.cityId?.let { CityGazetteerData.findCityById(it) }
        val resolvedRaion = extras.base.selection.raionId?.let { RaionBoundariesData.findRaionById(it) }
        val resolvedOblast = extras.base.selection.oblastId?.let { OblastPolygonsData.findOblastById(it) }

        val activeFollowId = extras.followedTargetId?.takeIf { fid ->
            displayTargets.any { it.id == fid }
        }

        val health = when {
            extras.base.sync.isSyncing -> AutoSyncHealth.SYNCING
            core.settings.refreshIntervalSeconds <= 0 -> AutoSyncHealth.MANUAL
            extras.base.sync.hadSyncError -> AutoSyncHealth.RETRYING
            else -> AutoSyncHealth.ACTIVE
        }

        val activeCountsByType = if (extras.timeline.isActive) {
            displayTargets.groupingBy { it.threatType }.eachCount()
        } else {
            core.targetCountsByType
        }
        val activeUnits = if (extras.timeline.isActive) {
            displayTargets.sumOf { it.quantity }
        } else {
            core.totalTargetUnits
        }

        RadarUiState(
            isSyncing = extras.base.sync.isSyncing,
            lastSyncMillis = extras.base.sync.lastSyncMillis,
            syncSummary = extras.base.sync.summary,
            autoSyncHealth = health,
            filterStats = core.filterStats,
            settings = core.settings,
            channels = core.channels,
            watchlist = core.watchlist,
            watchlistKeys = core.watchlistKeys,
            parsedMessages = core.parsedMessages,
            allTargets = displayTargets,
            filteredTargets = filtered,
            tacticalEvents = displayEvents,
            disputedMessages = core.disputedMessages,
            needsReviewMessages = core.needsReviewMessages,
            manualTargets = core.manualTargets,
            analyticsSnapshot = core.analyticsSnapshot,
            heatmapPoints = core.analyticsSnapshot.heatmapPoints,
            targetCountsByType = activeCountsByType,
            cityTargetCounts = core.cityTargetCounts,
            regionStatuses = core.regionStatuses,
            raionStatuses = core.raionStatuses,
            activeAlertRegionsCount = core.activeAlertRegionsCount,
            activeAlertRaionsCount = core.activeAlertRaionsCount,
            totalTargetUnits = activeUnits,
            homeRelevantTargets = core.homeRelevantTargets,
            homeSectorAlertState = core.homeSectorAlertState,
            nextThreatToHomeEtaMinutes = core.nextThreatToHomeEtaMinutes,
            activeThreatFilter = extras.base.filter,
            selectedTarget = resolvedTarget,
            selectedCity = resolvedCity,
            selectedRaion = resolvedRaion,
            selectedOblast = resolvedOblast,
            followedTargetId = activeFollowId,
            flashEvent = extras.flash,
            timelineState = extras.timeline,
            focusRequest = extras.base.focus,
            statusBanner = extras.base.banner,
            isOperatorUnlocked = extras.isOperatorUnlocked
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
        timelineTickerJob?.cancel()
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

    fun toggleFollowTarget(targetId: String?) {
        if (targetId == null || followTargetState.value == targetId) {
            followTargetState.value = null
            if (targetId != null) showBanner("Режим стеження за ціллю вимкнено")
        } else {
            followTargetState.value = targetId
            val tgt = uiState.value.allTargets.firstOrNull { it.id == targetId }
            if (tgt != null) {
                selectionState.value = MapSelection(targetId = tgt.id)
                showBanner("Стеження за ціллю: ${tgt.threatType.labelRu} • ${tgt.locationLabel}")
            }
        }
    }

    fun breakFollowMode() {
        if (followTargetState.value != null) {
            followTargetState.value = null
        }
    }

    fun verifyAndUnlockOperator(code: String): Boolean {
        val ok = code.trim() == OPERATOR_ACCESS_CODE
        if (ok) {
            operatorUnlockedState.value = true
            showBanner("Панель оператора активовано")
        }
        return ok
    }

    fun lockOperator() {
        operatorUnlockedState.value = false
        showBanner("Панель оператора заблоковано")
    }

    // Operator Console CRUD & Moderation actions
    fun saveManualTarget(
        target: RadarTarget,
        notes: String = "",
        isExplosion: Boolean = false,
        isAirDefense: Boolean = false
    ) {
        viewModelScope.launch {
            val operatorName = uiState.value.settings.chatNickname.ifBlank { "Оператор" }
            repository.saveManualTarget(
                target = target,
                notes = notes,
                isExplosion = isExplosion,
                isAirDefense = isAirDefense,
                operatorName = operatorName
            )
            if (isExplosion || target.isFalling) {
                val kind = if (isExplosion) TacticalEventKind.EXPLOSION_IMPACT else TacticalEventKind.FALLING_IMPACT
                coordinator.emitManualFlash(
                    FlashEffectEvent(
                        id = "op_flash_${target.id}_${System.currentTimeMillis()}",
                        kind = kind,
                        coordinate = target.coordinate,
                        locationLabel = target.locationLabel,
                        timestampMillis = System.currentTimeMillis()
                    )
                )
            }
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Оператор додав/оновив ціль: ${target.threatType.labelRu} (${target.locationLabel})")
        }
    }

    fun deleteManualTarget(id: String) {
        viewModelScope.launch {
            repository.deleteManualTarget(id)
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Ручну ціль знято з планшета")
        }
    }

    fun resolveDispute(disputeId: String, status: DisputeResolutionStatus) {
        viewModelScope.launch {
            repository.resolveDispute(disputeId, status)
            coordinator.evaluateAlertsFromLatestDb()
            val label = when (status) {
                DisputeResolutionStatus.APPROVED_A -> "Прийнято версію каналу А"
                DisputeResolutionStatus.APPROVED_B -> "Прийнято версію каналу Б"
                DisputeResolutionStatus.DISMISSED -> "Спір відхилено"
                DisputeResolutionStatus.PENDING -> "Оновлено"
            }
            showBanner("Модерація: $label")
        }
    }

    fun appendWaypointToTrack(
        targetTrackId: String,
        city: CityBoundary,
        destinationCity: CityBoundary?,
        altitudeMeters: Int?,
        notes: String
    ) {
        viewModelScope.launch {
            repository.appendWaypointToTrack(
                targetTrackId = targetTrackId,
                cityId = city.id,
                destinationCityId = destinationCity?.id,
                altitudeMeters = altitudeMeters,
                notes = notes
            )
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Точку «${city.nameUk}» додано до треку")
        }
    }

    fun mergeTracks(primaryTrackId: String, secondaryTrackId: String) {
        if (primaryTrackId == secondaryTrackId) return
        viewModelScope.launch {
            repository.mergeTracks(primaryTrackId, secondaryTrackId)
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Треки об'єднано в один маршрут")
        }
    }

    fun splitTrack(trackId: String) {
        viewModelScope.launch {
            repository.splitTrack(trackId)
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Трек розділено на дві цілі")
        }
    }

    fun confirmNeedsReview(
        messageId: String,
        city: CityBoundary,
        attachToTrackId: String?,
        threatType: ThreatType?
    ) {
        viewModelScope.launch {
            repository.resolveNeedsReview(
                messageId = messageId,
                status = ReviewStatus.CONFIRMED,
                cityId = city.id,
                attachToTrackId = attachToTrackId,
                threatType = threatType
            )
            coordinator.evaluateAlertsFromLatestDb()
            showBanner(
                if (attachToTrackId != null) "Додано до треку (${city.nameUk})"
                else "Підтверджено на мапу: ${city.nameUk}"
            )
        }
    }

    fun dismissNeedsReview(messageId: String) {
        viewModelScope.launch {
            repository.resolveNeedsReview(
                messageId = messageId,
                status = ReviewStatus.DISMISSED
            )
            showBanner("Повідомлення відхилено")
        }
    }

    // 7-day Heatmap + 24h Timeline Playback controls
    fun toggleWeeklyHeatmap(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateShowWeeklyHeatmap(enabled)
            if (enabled && !uiState.value.settings.isDemoMode && uiState.value.heatmapPoints.isEmpty()) {
                showBanner("Теплову карту увімкнено (накопичується за 7 днів)")
            } else {
                showBanner(if (enabled) "Теплова карта за 7 днів увімкнена" else "Теплову карту вимкнено")
            }
        }
    }

    fun startTimelinePlayback() {
        val now = System.currentTimeMillis()
        val windowStart = now - 24L * 60 * 60_000L
        val startCursor = now - 6L * 60 * 60_000L
        timelineFlow.value = TimelinePlaybackState(
            isActive = true,
            isPlaying = true,
            timestampMillis = startCursor,
            windowStartMillis = windowStart,
            windowEndMillis = now,
            speedMultiplier = 5
        )
        restartTimelineTicker()
    }

    fun toggleTimelinePlaying() {
        val cur = timelineFlow.value
        if (!cur.isActive) {
            startTimelinePlayback()
            return
        }
        val nextPlaying = !cur.isPlaying
        val resetCursor = if (nextPlaying && cur.timestampMillis >= cur.windowEndMillis) {
            cur.windowStartMillis
        } else {
            cur.timestampMillis
        }
        timelineFlow.update { it.copy(isPlaying = nextPlaying, timestampMillis = resetCursor) }
        if (nextPlaying) restartTimelineTicker() else timelineTickerJob?.cancel()
    }

    fun seekTimeline(timestampMillis: Long) {
        timelineFlow.update { st ->
            st.copy(timestampMillis = timestampMillis.coerceIn(st.windowStartMillis, st.windowEndMillis))
        }
    }

    fun cycleTimelineSpeed() {
        timelineFlow.update { st ->
            val next = when (st.speedMultiplier) {
                1 -> 5
                5 -> 15
                else -> 1
            }
            st.copy(speedMultiplier = next)
        }
    }

    fun stopTimelinePlayback() {
        timelineTickerJob?.cancel()
        timelineTickerJob = null
        timelineFlow.update { it.copy(isActive = false, isPlaying = false) }
    }

    private fun restartTimelineTicker() {
        timelineTickerJob?.cancel()
        timelineTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(250L)
                val st = timelineFlow.value
                if (!st.isActive || !st.isPlaying) break
                val stepMs = st.speedMultiplier * 90_000L
                val nextTs = st.timestampMillis + stepMs
                if (nextTs >= st.windowEndMillis) {
                    timelineFlow.update { it.copy(timestampMillis = it.windowEndMillis, isPlaying = false) }
                    break
                } else {
                    timelineFlow.update { it.copy(timestampMillis = nextTs) }
                }
            }
        }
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

