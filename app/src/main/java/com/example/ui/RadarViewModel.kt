package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiMergeSuggestion
import com.example.ai.AiParsedMessageSuggestion
import com.example.ai.AiRadarAssistant
import com.example.ai.AiTextUiState
import com.example.data.firebase.UserRoleKind
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.NearbySheltersClient
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.OsmShelterPoint
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.local.HistoricalEventEntity
import com.example.data.local.WatchlistEntity
import com.example.data.model.AlertScopeMode
import com.example.data.model.AlertSettings
import com.example.data.model.AnalyticsSnapshot
import com.example.data.model.AppLanguage
import com.example.data.model.AutoSyncHealth
import com.example.data.model.AutonomousFilterStats
import com.example.data.model.DisputeResolutionStatus
import com.example.data.model.DisputedMessageItem
import com.example.data.model.FlashEffectEvent
import com.example.data.model.HeatmapPoint
import com.example.data.model.HomeLocation
import com.example.data.model.LiveRegionAlert
import com.example.data.model.ManagedUserRole
import com.example.data.model.MapErrorReport
import com.example.data.model.MapLayersConfig
import com.example.data.model.MapThemeMode
import com.example.data.model.NeedsReviewMessageItem
import com.example.data.model.OperatorAuditEntry
import com.example.data.model.OperatorPresenceInfo
import com.example.data.model.OperatorTrackMutation
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarSettings
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.RejectedMessageItem
import com.example.data.model.ReviewDecisionRecord
import com.example.data.model.ReviewStatus
import com.example.data.model.SavedPlace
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
import com.example.ui.auth.AdminIdentityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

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

sealed interface NearbySheltersUiState {
    data object Idle : NearbySheltersUiState
    data object Loading : NearbySheltersUiState
    data class Success(val shelters: List<OsmShelterPoint>, val centerLabel: String) : NearbySheltersUiState
    data class Error(val message: String) : NearbySheltersUiState
}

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
    val rejectedMessages: List<RejectedMessageItem> = emptyList(),
    val manualTargets: List<RadarTarget> = emptyList(),
    val softDeletedTrackIds: Set<String> = emptySet(),
    val lastDeletedTrackId: String? = null,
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
    val isOperatorUnlocked: Boolean = false,
    val currentUserRole: UserRoleKind = UserRoleKind.USER,
    val onlineOperators: List<OperatorPresenceInfo> = emptyList(),
    val auditLog: List<OperatorAuditEntry> = emptyList(),
    val managedRoles: List<ManagedUserRole> = emptyList(),
    val mapErrorReports: List<MapErrorReport> = emptyList(),
    val onlineVisitorsCount: Int = 1,
    val nightSummaryAiState: AiTextUiState = AiTextUiState.Idle,
    val aiMergeSuggestion: AiMergeSuggestion? = null,
    val aiParsedSuggestions: Map<String, AiParsedMessageSuggestion> = emptyMap(),
    val aiParsingMessageId: String? = null,
    val aiDestinationForecasts: Map<String, List<String>> = emptyMap(),
    val aiForecastingTargetId: String? = null,
    val nearbySheltersState: NearbySheltersUiState = NearbySheltersUiState.Idle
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

    val pendingMapReportsCount: Int
        get() = mapErrorReports.count { it.status == "PENDING" }
}

@OptIn(ExperimentalCoroutinesApi::class)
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
    private val lastDeletedTrackState = MutableStateFlow<String?>(null)

    private val adminCodeHashState = repository.adminCodeHashFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val nightSummaryAiStateFlow = MutableStateFlow<AiTextUiState>(AiTextUiState.Idle)
    private val aiMergeSuggestionFlow = MutableStateFlow<AiMergeSuggestion?>(null)
    private val aiParsedSuggestionsFlow = MutableStateFlow<Map<String, AiParsedMessageSuggestion>>(emptyMap())
    private val aiParsingMessageIdFlow = MutableStateFlow<String?>(null)
    private val aiDestinationForecastsFlow = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    private val aiForecastingTargetIdFlow = MutableStateFlow<String?>(null)
    private val nearbySheltersFlow = MutableStateFlow<NearbySheltersUiState>(NearbySheltersUiState.Idle)

    companion object {
        const val OPERATOR_ACCESS_CODE = "abk4308_tyv"
        const val CURRENT_CHANGELOG_VERSION = 3
    }

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var timelineTickerJob: Job? = null
    private var nightSummaryJob: Job? = null
    private var deepLinkConsumedKey: String? = null
    private val latestEvents24hRef = java.util.concurrent.atomic.AtomicReference<List<HistoricalEventEntity>>(emptyList())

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
        val reviewDecisions: Map<String, ReviewDecisionRecord>,
        val softDeletedIds: Set<String>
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
        val rejectedMessages: List<RejectedMessageItem>,
        val manualTargets: List<RadarTarget>,
        val softDeletedIds: Set<String>,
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

    private val myRoleFlow = combine(
        repository.mainAdminClaimedFlow,
        operatorUnlockedState
    ) { mainAdminClaimed, unlocked ->
        when {
            mainAdminClaimed -> UserRoleKind.MAIN_ADMIN
            unlocked -> UserRoleKind.OPERATOR
            else -> UserRoleKind.USER
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UserRoleKind.USER)

    private val onlineOperatorsFlow = combine(
        myRoleFlow,
        repository.settingsFlow.map { it.chatNickname }.distinctUntilChanged()
    ) { role, nick ->
        if (role != UserRoleKind.MAIN_ADMIN) emptyList()
        else listOf(
            OperatorPresenceInfo(
                uid = "local_main_admin",
                displayName = nick.ifBlank { AdminIdentityGuard.MAIN_ADMIN_NICKNAME },
                role = role.name,
                online = true,
                lastSeenMillis = System.currentTimeMillis(),
                activeScreen = "operator"
            )
        )
    }

    private val auditLogFlow = myRoleFlow.flatMapLatest { role ->
        if (role != UserRoleKind.MAIN_ADMIN) flowOf(emptyList())
        else repository.operatorAuditLogFlow
    }

    private val managedRolesFlow = flowOf(emptyList<ManagedUserRole>())
    private val mapErrorReportsFlow = repository.mapErrorReportsFlow
    private val onlineVisitorsCountFlow = flowOf(1)

    private data class AdminSnapshot(
        val role: UserRoleKind,
        val onlineOperators: List<OperatorPresenceInfo>,
        val auditLog: List<OperatorAuditEntry>,
        val managedRoles: List<ManagedUserRole>,
        val mapReports: List<MapErrorReport>,
        val visitorsCount: Int
    )

    private val adminPart1 = combine(
        myRoleFlow,
        onlineOperatorsFlow,
        auditLogFlow
    ) { role, ops, audit -> Triple(role, ops, audit) }

    private val adminPart2 = combine(
        managedRolesFlow,
        mapErrorReportsFlow,
        onlineVisitorsCountFlow
    ) { roles, reports, visitors -> Triple(roles, reports, visitors) }

    private val cloudSnapshotFlow = combine(adminPart1, adminPart2) { p1, p2 ->
        AdminSnapshot(
            role = p1.first,
            onlineOperators = p1.second,
            auditLog = p1.third,
            managedRoles = p2.first,
            mapReports = p2.second,
            visitorsCount = p2.third
        )
    }

    private data class AiAndSheltersBundle(
        val nightSummary: AiTextUiState,
        val mergeSuggestion: AiMergeSuggestion?,
        val parsedSuggestions: Map<String, AiParsedMessageSuggestion>,
        val parsingMsgId: String?,
        val destinationForecasts: Map<String, List<String>>,
        val forecastingTargetId: String?,
        val shelters: NearbySheltersUiState
    )

    private val aiPart1 = combine(
        nightSummaryAiStateFlow,
        aiMergeSuggestionFlow,
        aiParsedSuggestionsFlow,
        aiParsingMessageIdFlow
    ) { sum, merge, parsed, parsingId -> Pair(sum to merge, parsed to parsingId) }

    private val aiPart2 = combine(
        aiDestinationForecastsFlow,
        aiForecastingTargetIdFlow,
        nearbySheltersFlow
    ) { forecasts, forecastingId, shelters -> Triple(forecasts, forecastingId, shelters) }

    private val aiBundleFlow = combine(aiPart1, aiPart2) { a1, a2 ->
        AiAndSheltersBundle(
            nightSummary = a1.first.first,
            mergeSuggestion = a1.first.second,
            parsedSuggestions = a1.second.first,
            parsingMsgId = a1.second.second,
            destinationForecasts = a2.first,
            forecastingTargetId = a2.second,
            shelters = a2.third
        )
    }

    private val sourcesBundleFlow = combine(
        repository.settingsFlow,
        repository.channelsFlow,
        repository.watchlistFlow,
        repository.cachedPostsFlow,
        repository.liveAlertsFlow
    ) { settings, channels, watchlist, cachedPosts, liveAlerts ->
        SourcesBundle(settings, channels, watchlist, cachedPosts, liveAlerts)
    }

    private val operatorBaseBundleFlow = combine(
        repository.manualTargetsFlow,
        repository.disputedMessagesFlow,
        repository.historicalEvents7dFlow,
        repository.operatorTrackMutationsFlow,
        repository.reviewDecisionsFlow
    ) { manualTargets, disputes, historical7d, trackMutations, reviewDecisions ->
        OperatorAndHistoryBundle(
            manualTargets = manualTargets,
            disputes = disputes,
            historical7d = historical7d,
            trackMutations = trackMutations,
            reviewDecisions = reviewDecisions,
            softDeletedIds = emptySet()
        )
    }

    private val operatorBundleFlow = combine(
        operatorBaseBundleFlow,
        repository.softDeletedTrackIdsFlow
    ) { base, deletedIds ->
        base.copy(softDeletedIds = deletedIds)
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
        val combinedMessages = filterResult.parsedMessages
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
            operatorTrackMutations = op.trackMutations,
            softDeletedTrackIds = op.softDeletedIds
        )

        val mergedDisputes = (op.disputes + fusion.disputedMessages)
            .distinctBy { it.id }
            .sortedByDescending { it.timestampMillis }

        val effectiveHistory = op.historical7d
        latestEvents24hRef.set(effectiveHistory.filter { it.timestampMillis >= now - 24L * 3_600_000L })
        val analyticsSnapshot = AnalyticsEngine.computeAnalyticsSnapshot(
            rawEvents = effectiveHistory,
            nowMillis = now,
            channels = channels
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
                val eval = TargetGeoParser.evaluateHomeRelevance(
                    target = t,
                    home = home,
                    customRadiusKm = settings.customAlertRadiusKm
                )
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
            rejectedMessages = filterResult.rejectedMessages,
            manualTargets = op.manualTargets,
            softDeletedIds = op.softDeletedIds,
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

    private val extrasMidFlow = combine(
        extrasBaseFlow,
        followTargetState,
        timelineFlow,
        flashFlow,
        operatorUnlockedState
    ) { base, followedId, timeline, flash, unlocked ->
        ExtrasSnapshot(base, followedId, timeline, flash, unlocked, null)
    }

    private val extrasFlow = combine(
        extrasMidFlow,
        lastDeletedTrackState
    ) { mid, lastDeleted ->
        mid.copy(lastDeletedTrackId = lastDeleted)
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
        val isOperatorUnlocked: Boolean,
        val lastDeletedTrackId: String?
    )

    val uiState: StateFlow<RadarUiState> = combine(
        coreSnapshotFlow,
        extrasFlow,
        cloudSnapshotFlow,
        aiBundleFlow
    ) { core, extras, cloud, ai ->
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

        val forecastMergedTargets = filtered.map { t ->
            val aiForecast = ai.destinationForecasts[t.id]
            if (aiForecast != null && aiForecast.isNotEmpty()) {
                t.copy(predictedDestinations = aiForecast)
            } else {
                t
            }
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
            filteredTargets = forecastMergedTargets,
            tacticalEvents = displayEvents,
            disputedMessages = core.disputedMessages,
            needsReviewMessages = core.needsReviewMessages,
            rejectedMessages = core.rejectedMessages,
            manualTargets = core.manualTargets,
            softDeletedTrackIds = core.softDeletedIds,
            lastDeletedTrackId = extras.lastDeletedTrackId,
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
            isOperatorUnlocked = extras.isOperatorUnlocked || cloud.role.level >= UserRoleKind.OPERATOR.level,
            currentUserRole = cloud.role,
            onlineOperators = cloud.onlineOperators,
            auditLog = cloud.auditLog,
            managedRoles = cloud.managedRoles,
            mapErrorReports = cloud.mapReports,
            onlineVisitorsCount = cloud.visitorsCount,
            nightSummaryAiState = ai.nightSummary,
            aiMergeSuggestion = ai.mergeSuggestion,
            aiParsedSuggestions = ai.parsedSuggestions,
            aiParsingMessageId = ai.parsingMsgId,
            aiDestinationForecasts = ai.destinationForecasts,
            aiForecastingTargetId = ai.forecastingTargetId,
            nearbySheltersState = ai.shelters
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
                .map { it.refreshIntervalSeconds to it.economyModeEnabled }
                .distinctUntilChanged()
                .collectLatest { (intervalSec, economyMode) ->
                    if (intervalSec <= 0) return@collectLatest
                    while (isActive) {
                        val effectiveIntervalSec = if (economyMode) {
                            maxOf(intervalSec * 2, 18)
                        } else {
                            intervalSec.coerceAtLeast(4)
                        }
                        val backoffSec = if (syncState.value.hadSyncError) 6 else effectiveIntervalSec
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
        nightSummaryJob?.cancel()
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

    fun consumeDeepLink(lat: Double?, lon: Double?, zoom: Float?) {
        if (lat == null || lon == null) return
        if (lat !in 43.0..53.5 || lon !in 21.0..41.5) return
        val z = (zoom ?: 2.8f).coerceIn(0.8f, 10.0f)
        val key = String.format(Locale.US, "%.4f,%.4f,%.2f", lat, lon, z)
        if (deepLinkConsumedKey == key) return
        deepLinkConsumedKey = key
        focusOnCoordinate(LatLon(lat, lon), z)
        showBanner("Відкрито точку за посиланням")
    }

    fun buildShareViewUri(centerLat: Double? = null, centerLon: Double? = null, zoom: Float? = null): String {
        val sel = uiState.value.selectedTarget
        val coord = sel?.coordinate
            ?: if (centerLat != null && centerLon != null) LatLon(centerLat, centerLon)
            else TargetGeoParser.resolveHomeCoordinate(uiState.value.settings.homeLocation)
            ?: LatLon(48.65, 31.2)
        val z = zoom ?: if (sel != null) 2.8f else 1.5f
        return String.format(Locale.US, "abkmonitor://view?lat=%.4f&lon=%.4f&z=%.2f", coord.lat, coord.lon, z)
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
        val clean = code.trim()
        val storedAdminHash = adminCodeHashState.value
        val ok = clean == OPERATOR_ACCESS_CODE ||
            (storedAdminHash != null && clean.isNotEmpty() && AdminIdentityGuard.sha256Hex(clean) == storedAdminHash)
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

    // Operator Console CRUD, Local Audit & Moderation actions
    fun saveManualTarget(
        target: RadarTarget,
        notes: String = "",
        isExplosion: Boolean = false,
        isAirDefense: Boolean = false
    ) {
        viewModelScope.launch {
            val operatorName = resolveOperatorActorName()
            repository.saveManualTarget(
                target = target,
                notes = notes,
                isExplosion = isExplosion,
                isAirDefense = isAirDefense,
                operatorName = operatorName
            )
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_manual_${target.id}_${System.currentTimeMillis()}",
                    actorUid = "local_operator",
                    actorName = operatorName,
                    action = "MANUAL_TARGET",
                    targetId = target.id,
                    summary = "${target.threatType.labelRu} • ${target.locationLabel}",
                    timestampMillis = System.currentTimeMillis()
                )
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

    fun softDeleteTrack(trackId: String) {
        viewModelScope.launch {
            repository.softDeleteTrack(trackId)
            lastDeletedTrackState.value = trackId
            if (selectionState.value.targetId == trackId) {
                selectionState.value = MapSelection()
            }
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_del_${trackId}_${System.currentTimeMillis()}",
                    actorUid = "local_operator",
                    actorName = resolveOperatorActorName(),
                    action = "SOFT_DELETE",
                    targetId = trackId,
                    summary = "Прибрано трек $trackId з активної карти",
                    timestampMillis = System.currentTimeMillis()
                )
            )
            showBanner("Ціль прибрано з планшета")
        }
    }

    fun undoSoftDeleteTrack() {
        val trackId = lastDeletedTrackState.value ?: return
        viewModelScope.launch {
            repository.restoreTrack(trackId)
            lastDeletedTrackState.value = null
            showBanner("Видалення цілі скасовано")
        }
    }

    fun clearLastDeletedUndoPrompt() {
        lastDeletedTrackState.value = null
    }

    fun markTargetAsNotTarget(target: RadarTarget) {
        viewModelScope.launch {
            repository.softDeleteTrack(target.id)
            lastDeletedTrackState.value = target.id
            if (selectionState.value.targetId == target.id) {
                selectionState.value = MapSelection()
            }
            val actor = if (uiState.value.isOperatorUnlocked) {
                resolveOperatorActorName()
            } else {
                uiState.value.settings.chatNickname.trim()
                    .takeIf { it.isNotBlank() && !AdminIdentityGuard.isReservedMainAdminNickname(it) }
                    ?: "Спостерігач"
            }
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_not_target_${target.id}_${System.currentTimeMillis()}",
                    actorUid = if (uiState.value.isOperatorUnlocked) "local_operator" else "local_user",
                    actorName = actor,
                    action = "MARK_NOT_TARGET",
                    targetId = target.id,
                    summary = "Позначено як не-ціль: ${target.threatType.labelRu} (${target.locationLabel})",
                    timestampMillis = System.currentTimeMillis()
                )
            )
            showBanner("Позначено як не-ціль і прибрано з мапи")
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
            val actor = resolveOperatorActorName()
            repository.appendWaypointToTrack(
                targetTrackId = targetTrackId,
                cityId = city.id,
                destinationCityId = destinationCity?.id,
                altitudeMeters = altitudeMeters,
                notes = notes,
                operatorName = actor
            )
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_wp_${targetTrackId}_${System.currentTimeMillis()}",
                    actorUid = "local_operator",
                    actorName = actor,
                    action = "APPEND_WAYPOINT",
                    targetId = targetTrackId,
                    summary = "Додано точку «${city.nameUk}»",
                    timestampMillis = System.currentTimeMillis()
                )
            )
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Точку «${city.nameUk}» додано до треку")
        }
    }

    fun mergeTracks(primaryTrackId: String, secondaryTrackId: String) {
        if (primaryTrackId == secondaryTrackId) return
        viewModelScope.launch {
            val actor = resolveOperatorActorName()
            repository.mergeTracks(primaryTrackId, secondaryTrackId, operatorName = actor)
            aiMergeSuggestionFlow.value = null
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_mrg_${primaryTrackId}_${System.currentTimeMillis()}",
                    actorUid = "local_operator",
                    actorName = actor,
                    action = "MERGE_TRACKS",
                    targetId = primaryTrackId,
                    summary = "Об'єднано $primaryTrackId + $secondaryTrackId",
                    timestampMillis = System.currentTimeMillis()
                )
            )
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Треки об'єднано в один маршрут")
        }
    }

    fun splitTrack(trackId: String) {
        viewModelScope.launch {
            val actor = resolveOperatorActorName()
            repository.splitTrack(trackId, operatorName = actor)
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_spl_${trackId}_${System.currentTimeMillis()}",
                    actorUid = "local_operator",
                    actorName = actor,
                    action = "SPLIT_TRACK",
                    targetId = trackId,
                    summary = "Розділено трек $trackId",
                    timestampMillis = System.currentTimeMillis()
                )
            )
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

    fun forcePromoteRejectedMessage(item: RejectedMessageItem) {
        viewModelScope.launch {
            val parsed = item.parsedCandidate ?: TargetGeoParser.parseMessage(
                id = item.id,
                channelUsername = item.channelUsername,
                channelTitle = item.channelTitle,
                regionHint = null,
                rawText = item.rawText,
                timestampMillis = item.timestampMillis
            )
            val fallbackCity = CityGazetteerData.findCityById("kyiv")
                ?: CityGazetteerData.cities.firstOrNull()
            val resolvedCoord = parsed.coordinate ?: fallbackCity?.center ?: LatLon(50.4501, 30.5234)
            val resolvedCity = parsed.cityId?.let { CityGazetteerData.findCityById(it) }
                ?: CityGazetteerData.cities.minByOrNull { GeoMath.distanceKm(it.center, resolvedCoord) }
                ?: fallbackCity
            val resolvedThreat = parsed.threatType.takeIf {
                it != ThreatType.INFO && it != ThreatType.AIR_ALERT && it != ThreatType.ALL_CLEAR
            } ?: ThreatType.UAV
            val now = System.currentTimeMillis()
            val actor = resolveOperatorActorName()
            val targetId = "promoted_${item.id}"
            val label = parsed.cityNameRu ?: resolvedCity?.nameUk ?: "Україна"
            val target = RadarTarget(
                id = targetId,
                threatType = resolvedThreat,
                quantity = parsed.quantity.coerceIn(1, 50),
                coordinate = resolvedCoord,
                oblastId = parsed.oblastId ?: resolvedCity?.oblastId,
                raionId = parsed.raionId ?: resolvedCity?.raionId,
                cityId = parsed.cityId ?: resolvedCity?.id,
                targetCityId = parsed.targetCityId,
                locationLabel = label,
                destinationLabel = parsed.targetCityNameRu,
                headingDegrees = parsed.headingDegrees,
                headingLabel = parsed.headingLabel,
                waypoints = listOf(resolvedCoord),
                waypointLabels = listOf(label),
                waypointTimestampsMillis = listOf(now),
                firstSeenMillis = item.timestampMillis,
                lastSeenMillis = now,
                confidence = 0.92f,
                corroboratingChannels = listOf(item.channelTitle.ifBlank { "@${item.channelUsername}" }, actor),
                latestSummary = item.rawText.take(180),
                calculatedSpeedKmh = resolvedThreat.estimatedSpeedKmh,
                sourceKind = TargetSourceKind.OPERATOR_HUMAN,
                altitudeMeters = parsed.parsedAltitudeMeters ?: resolvedThreat.defaultAltitudeMeters
            )
            repository.saveManualTarget(
                target = target,
                notes = item.rawText.take(180),
                operatorName = actor
            )
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_promote_${item.id}_$now",
                    actorUid = "local_operator",
                    actorName = actor,
                    action = "FORCE_PROMOTE_REJECTED",
                    targetId = targetId,
                    summary = "Повернуто з відхилених на мапу: $label (${resolvedThreat.labelRu})",
                    timestampMillis = now
                )
            )
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Повідомлення повернуто на мапу: $label")
        }
    }

    // Community Map Error Reports & Nearby Shelters
    fun submitMapErrorReport(
        targetId: String?,
        locationLabel: String,
        comment: String,
        lat: Double? = null,
        lon: Double? = null
    ) {
        val cleanComment = comment.trim()
        if (cleanComment.isEmpty()) {
            showBanner("Опишіть неточність на карті")
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val nick = uiState.value.settings.chatNickname.trim()
                .takeIf { it.isNotBlank() && !AdminIdentityGuard.isReservedMainAdminNickname(it) }
                ?: "Спостерігач"
            repository.addMapErrorReport(
                MapErrorReport(
                    id = "rep_$now",
                    targetId = targetId,
                    locationLabel = locationLabel,
                    comment = cleanComment.take(300),
                    lat = lat,
                    lon = lon,
                    reportedByUid = "local_user",
                    reportedByName = nick,
                    status = "PENDING",
                    createdAtMillis = now
                )
            )
            showBanner("Повідомлення про неточність передано в панель оператора")
        }
    }

    fun resolveMapErrorReport(reportId: String, status: String) {
        viewModelScope.launch {
            repository.updateMapErrorReportStatus(reportId, status)
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_rep_${reportId}_${System.currentTimeMillis()}",
                    actorUid = "local_operator",
                    actorName = resolveOperatorActorName(),
                    action = "MAP_REPORT_$status",
                    targetId = reportId,
                    summary = "Звернення $reportId → $status",
                    timestampMillis = System.currentTimeMillis()
                )
            )
            showBanner("Статус звернення оновлено")
        }
    }

    fun fetchNearbySheltersAroundHome() {
        val home = uiState.value.settings.homeLocation
        val center = TargetGeoParser.resolveHomeCoordinate(home) ?: LatLon(50.4501, 30.5234)
        val label = home.displayLabel.ifBlank { "Київ (центр)" }
        nearbySheltersFlow.value = NearbySheltersUiState.Loading
        viewModelScope.launch {
            val res = NearbySheltersClient.fetchNearbyShelters(center, radiusMeters = 3500)
            res.onSuccess { list ->
                nearbySheltersFlow.value = NearbySheltersUiState.Success(list, label)
            }.onFailure { err ->
                nearbySheltersFlow.value = NearbySheltersUiState.Error(
                    err.message ?: "Не вдалося завантажити укриття OpenStreetMap"
                )
            }
        }
    }

    fun dismissNearbyShelters() {
        nearbySheltersFlow.value = NearbySheltersUiState.Idle
    }

    // AI Radar Assistant (Firebase AI Logic)
    fun generateAiNightSummary() {
        nightSummaryJob?.cancel()
        val snap = uiState.value.analyticsSnapshot
        nightSummaryJob = viewModelScope.launch {
            AiRadarAssistant.streamNightSummary(snap).collect { st ->
                nightSummaryAiStateFlow.value = st
            }
        }
    }

    fun parseNeedsReviewWithAi(item: NeedsReviewMessageItem) {
        aiParsingMessageIdFlow.value = item.id
        viewModelScope.launch {
            val res = AiRadarAssistant.parseAmbiguousMessage(
                rawText = item.rawText,
                activeTracks = uiState.value.allTargets.filter { !it.isSimulated }
            )
            aiParsingMessageIdFlow.value = null
            res.onSuccess { suggestion ->
                aiParsedSuggestionsFlow.update { it + (item.id to suggestion) }
                showBanner("ІІ підказав локацію: ${suggestion.cityNameUk ?: "не визначено"}")
            }.onFailure { err ->
                showBanner(err.message ?: "ІІ-розбір недоступний")
            }
        }
    }

    fun checkAiMergeSuggestion() {
        val active = uiState.value.allTargets.filter { !it.isSimulated && !it.isDowned }
        viewModelScope.launch {
            val res = AiRadarAssistant.evaluateMergeCandidate(active)
            res.onSuccess { suggestion ->
                aiMergeSuggestionFlow.value = suggestion
                if (suggestion == null) {
                    showBanner("Схожих пар для об'єднання не виявлено")
                }
            }.onFailure { err ->
                showBanner(err.message ?: "Помилка ІІ-перевірки злиття")
            }
        }
    }

    fun dismissAiMergeSuggestion() {
        aiMergeSuggestionFlow.value = null
    }

    fun forecastTargetDestinationsWithAi(target: RadarTarget) {
        aiForecastingTargetIdFlow.value = target.id
        viewModelScope.launch {
            val res = AiRadarAssistant.forecastDestinations(target)
            aiForecastingTargetIdFlow.value = null
            res.onSuccess { towns ->
                if (towns.isNotEmpty()) {
                    aiDestinationForecastsFlow.update { it + (target.id to towns) }
                    showBanner("ІІ-курс: ${towns.joinToString(" → ")}")
                } else {
                    showBanner("ІІ не визначив додаткових міст попереду")
                }
            }.onFailure { err ->
                showBanner(err.message ?: "Помилка ІІ-прогнозу курсу")
            }
        }
    }

    // Main Admin ("узшник") Code & Local Audit
    fun claimMainAdmin(code: String) {
        viewModelScope.launch {
            val ok = repository.claimMainAdmin(code, OPERATOR_ACCESS_CODE)
            if (ok) {
                operatorUnlockedState.value = true
                repository.appendOperatorAudit(
                    OperatorAuditEntry(
                        id = "audit_claim_${System.currentTimeMillis()}",
                        actorUid = "local_main_admin",
                        actorName = AdminIdentityGuard.MAIN_ADMIN_NICKNAME,
                        action = "CLAIM_MAIN_ADMIN",
                        summary = "Підтверджено статус Головного адміна («узшник»)",
                        timestampMillis = System.currentTimeMillis()
                    )
                )
                showBanner("Статус Головного адміна («узшник») активовано")
            } else {
                showBanner("Невірний секретний код Головного адміна")
            }
        }
    }

    fun updateAdminCode(newCode: String) {
        val clean = newCode.trim()
        if (clean.length < 6) {
            showBanner("Код доступу має містити щонайменше 6 символів")
            return
        }
        viewModelScope.launch {
            repository.updateAdminCode(clean)
            repository.appendOperatorAudit(
                OperatorAuditEntry(
                    id = "audit_code_${System.currentTimeMillis()}",
                    actorUid = "local_main_admin",
                    actorName = AdminIdentityGuard.MAIN_ADMIN_NICKNAME,
                    action = "UPDATE_ADMIN_CODE",
                    summary = "Секретний код доступу оновлено",
                    timestampMillis = System.currentTimeMillis()
                )
            )
            showBanner("Код доступу Головного адміна оновлено")
        }
    }

    private fun resolveOperatorActorName(): String {
        if (myRoleFlow.value == UserRoleKind.MAIN_ADMIN) return AdminIdentityGuard.MAIN_ADMIN_NICKNAME
        val nick = uiState.value.settings.chatNickname.trim()
        if (nick.isNotBlank() && !AdminIdentityGuard.isReservedMainAdminNickname(nick)) return nick
        return "Оператор"
    }

    // 7-day Heatmap + 24h Timeline Playback controls
    fun toggleWeeklyHeatmap(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateShowWeeklyHeatmap(enabled)
            if (enabled && uiState.value.heatmapPoints.isEmpty()) {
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

    // Multi-place manager & new user settings
    fun updateCustomAlertRadiusKm(radiusKm: Int) {
        viewModelScope.launch {
            repository.updateCustomAlertRadiusKm(radiusKm)
        }
    }

    fun addSavedPlace(place: SavedPlace) {
        viewModelScope.launch {
            repository.addOrUpdateSavedPlace(place)
            showBanner("Точку «${place.label}» збережено")
        }
    }

    fun removeSavedPlace(placeId: String) {
        viewModelScope.launch {
            repository.removeSavedPlace(placeId)
            showBanner("Збережену точку видалено")
        }
    }

    fun setMapThemeMode(mode: MapThemeMode) {
        viewModelScope.launch {
            repository.updateMapThemeMode(mode)
            showBanner("Тему карти змінено: ${mode.labelUk}")
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.updateAppLanguage(language)
            showBanner("Мова інтерфейсу: ${language.labelNative}")
        }
    }

    fun toggleEconomyMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateEconomyMode(enabled)
            showBanner(
                if (enabled) "Режим економії заряду та трафіку увімкнено"
                else "Стандартний режим частоти оновлення"
            )
        }
    }

    fun markSafeCheckIn() {
        viewModelScope.launch {
            val ts = System.currentTimeMillis()
            repository.recordSafeCheckIn(ts)
            showBanner("Позначку «Я в безпеці» збережено")
        }
    }

    fun markChangelogSeen() {
        viewModelScope.launch {
            repository.markChangelogSeen(CURRENT_CHANGELOG_VERSION)
        }
    }

    fun exportAnalyticsCsv(): String {
        return AnalyticsEngine.exportAnalyticsCsv(
            snapshot = uiState.value.analyticsSnapshot,
            rawEvents24h = latestEvents24hRef.get(),
            channels = uiState.value.channels
        )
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
        val isMainAdmin = myRoleFlow.value == UserRoleKind.MAIN_ADMIN
        if (clean.isNotEmpty() && !isMainAdmin && AdminIdentityGuard.isReservedMainAdminNickname(clean)) {
            showBanner("Нік «узшник» зарезервовано виключно за головним адміном")
            return
        }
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

    fun updateHudCollapsed(collapsed: Boolean) {
        viewModelScope.launch { repository.updateHudCollapsed(collapsed) }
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
