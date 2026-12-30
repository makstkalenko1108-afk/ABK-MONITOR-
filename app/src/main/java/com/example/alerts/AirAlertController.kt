package com.example.alerts

import android.content.Context
import android.util.Log
import com.example.data.alerts.AlertMessageParser
import com.example.data.alerts.AlertParseOutcome
import com.example.data.alerts.ParsedAlertEvent
import com.example.data.firebase.CloudAlertsRepository
import com.example.data.model.ActiveRegionAlertRecord
import com.example.data.model.AirAlertConfigHistoryEntry
import com.example.data.model.AirAlertLevel
import com.example.data.model.AirAlertSystemConfig
import com.example.data.model.AlertHistoryEntry
import com.example.data.model.AlertRegionKind
import com.example.data.model.AlertReviewItem
import com.example.data.model.AlertReviewStatus
import com.example.data.model.AlertSettings
import com.example.data.model.AlertSyncHealth
import com.example.data.model.HomeLocation
import com.example.data.model.LiveRegionAlert
import com.example.data.repository.RadarRepository
import com.example.data.telegram.AlertsFeedSource
import com.example.data.telegram.LiveAlertsFetcher
import com.example.data.telegram.TelegramChannelScraper
import java.util.concurrent.ConcurrentHashMap
import com.example.ui.auth.isFirebaseConfigured
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Independent air-raid alert synchronization controller shared by UI and background service.
 * Keeps air-raid alerts strictly API-driven and completely decoupled from airborne radar targets:
 * - Targets never turn alerts ON; missing targets never turn alerts OFF.
 * - Subscribes to Firestore /alerts in real time so all devices show identical state.
 * - Fetches exclusively from official alerts.in.ua v1 API (with open UkraineAlarm/Ubilling API fallback).
 * - Never scrapes Telegram channels for air-raid alert states.
 * - Drives dual-format preloaded audio queue with strict priority, deduplication, and stale tracking.
 */
class AirAlertController(
    private val appContext: Context,
    private val repository: RadarRepository
) {
    data class FastAlertPost(
        val channelUsername: String,
        val rawText: String,
        val timestampMillis: Long
    )

    companion object {
        private const val TAG = "AirAlertController"
        val STANDING_ALERT_OBLAST_IDS: Set<String> = setOf("luhansk", "crimea")
        const val STANDING_CLEAR_GRACE_MS: Long = 15 * 60_000L
        const val FALLBACK_CLEAR_CONFIRM_POLLS: Int = 2
        const val SOURCE_SWITCH_GRACE_MS: Long = 15_000L

        internal fun isStandingAlertRegion(regionKey: String, oblastId: String): Boolean {
            return oblastId in STANDING_ALERT_OBLAST_IDS ||
                regionKey in STANDING_ALERT_OBLAST_IDS ||
                regionKey.startsWith("r_luh_") ||
                regionKey.startsWith("r_crm_")
        }

        internal fun shouldSuppressAutoClear(
            regionKey: String,
            oblastId: String,
            isAuthoritativeSource: Boolean,
            sourceSwitched: Boolean,
            missingDurationMs: Long,
            consecutiveMissingPolls: Int
        ): Boolean {
            if (isStandingAlertRegion(regionKey, oblastId)) {
                if (!isAuthoritativeSource) return true
                return missingDurationMs < STANDING_CLEAR_GRACE_MS
            }
            if (sourceSwitched && missingDurationMs < SOURCE_SWITCH_GRACE_MS) {
                return true
            }
            if (!isAuthoritativeSource && consecutiveMissingPolls < FALLBACK_CLEAR_CONFIRM_POLLS) {
                return true
            }
            return false
        }

        const val EARLY_SOURCE_CHANNEL = "tg_early"
        const val UBILLING_LEAD_SOURCE_CHANNEL = "ubilling_lead"
        const val UBILLING_LEAD_TTL_MS = 90_000L
        const val EARLY_ALERT_MAX_POST_AGE_MS = 90_000L
        const val EARLY_ALERT_TTL_MS = 60_000L
        const val EARLY_ALERT_POLL_INTERVAL_MS = 2_500L
        private const val EARLY_DEDUP_RETENTION_MS = 10 * 60_000L
        const val API_CLEAR_SUPPRESS_EARLY_GRACE_MS = 10_000L

        internal fun isPreConfirmSource(sourceChannel: String): Boolean {
            return sourceChannel == EARLY_SOURCE_CHANNEL || sourceChannel == UBILLING_LEAD_SOURCE_CHANNEL
        }

        internal fun shouldApplyUbillingLeadAlert(
            regionKey: String,
            oblastId: String,
            raionId: String?,
            startedAtMillis: Long,
            currentAlerts: Map<String, ActiveRegionAlertRecord>,
            lastApiClearedAtMillis: Long?
        ): Boolean {
            if (isStandingAlertRegion(regionKey, oblastId)) return false
            if (lastApiClearedAtMillis != null &&
                startedAtMillis <= lastApiClearedAtMillis + API_CLEAR_SUPPRESS_EARLY_GRACE_MS
            ) {
                return false
            }
            val existing = currentAlerts[regionKey]
            if (existing?.manualOverride == true) return false
            if (existing?.active == true && existing.sourceChannel != EARLY_SOURCE_CHANNEL) return false
            if (raionId != null) {
                val parent = currentAlerts[oblastId]
                if (parent?.active == true && !isPreConfirmSource(parent.sourceChannel)) return false
            }
            return true
        }

        /**
         * Guarantees official API always outranks early Telegram pre-alerts:
         * - Rejects TG posts that are not strictly newer than a recent official API all-clear.
         * - Rejects TG hints when the exact region or its parent oblast is already active from API.
         */
        internal fun shouldIgnoreEarlyHintForOfficialPriority(
            ev: ParsedAlertEvent,
            currentAlerts: Map<String, ActiveRegionAlertRecord>,
            lastApiClearedAtMillis: Long?
        ): Boolean {
            if (lastApiClearedAtMillis != null &&
                ev.publishedAtMillis <= lastApiClearedAtMillis + API_CLEAR_SUPPRESS_EARLY_GRACE_MS
            ) {
                return true
            }
            val existing = currentAlerts[ev.regionKey]
            if (existing?.manualOverride == true) return true
            if (existing?.active == true) return true
            if (ev.raionId == null) {
                // Do not add a broad oblast TG hint if any raion inside that oblast is already active.
                if (currentAlerts.values.any { it.active && it.oblastId == ev.oblastId }) return true
            } else {
                // Do not layer a raion TG hint when the parent oblast is already active from official API.
                val parentOblast = currentAlerts[ev.oblastId]
                if (parentOblast?.active == true && parentOblast.sourceChannel != EARLY_SOURCE_CHANNEL) {
                    return true
                }
            }
            return false
        }

        /**
         * Dedicated Ukrainian air-raid alert mirror channels that publish to t.me/s/
         * ~15–35 seconds before official REST API polling catches up.
         */
        val EARLY_ALERT_CHANNELS: Set<String> = setOf(
            "ukrainealarmsignal",
            "etryvoga",
            "air_alert_ua",
            "povitryana_tryvoga_ua",
            "povitryanatrivogaaa"
        )

        /**
         * Decides whether a 304 / not-modified snapshot can safely bypass full reconciliation.
         * Never skips when a region is awaiting a second confirmation poll to clear
         * (otherwise HTTP 304 leaves cleared alerts stuck active until another region changes).
         */
        internal fun shouldSkipNotModifiedReconcile(
            notModified: Boolean,
            fromNetwork: Boolean,
            hasAlertBaseline: Boolean,
            missingLocalAlerts: Boolean,
            hasExpiredEarly: Boolean,
            hasPendingClears: Boolean
        ): Boolean {
            if (!notModified || !hasAlertBaseline) return false
            if (missingLocalAlerts || hasExpiredEarly) return false
            // A real network 304 while awaiting clear confirmation must advance missingPollsByKey.
            if (fromNetwork && hasPendingClears) return false
            return true
        }

        /**
         * Computes a truthful latency metric for an alert entry without ever mistaking the age
         * of an already-active siren (e.g., 518s old on cold start or after source switching)
         * for polling delay.
         */
        internal fun computeRegionLatencyMs(
            wasActive: Boolean,
            wasOblastAlreadyActive: Boolean,
            hasAlertBaseline: Boolean,
            sourceSwitched: Boolean,
            startedAtMillis: Long,
            nowMillis: Long,
            existingLatencyMs: Long,
            lastRoundTripMs: Long
        ): Long {
            val ageMs = nowMillis - startedAtMillis
            val isGenuineFreshTransition = hasAlertBaseline &&
                !sourceSwitched &&
                !wasActive &&
                !wasOblastAlreadyActive &&
                ageMs in 0L..120_000L
            return when {
                isGenuineFreshTransition -> ageMs
                existingLatencyMs in 1L..120_000L -> existingLatencyMs
                else -> lastRoundTripMs.coerceAtLeast(0L)
            }
        }

        /**
         * Safely merges Firestore /alerts documents into local state without ever allowing an empty
         * or lagging cloud snapshot to wipe live official API-driven air-raid alerts.
         */
        internal fun mergeRemoteAlertsWithLocal(
            local: Map<String, ActiveRegionAlertRecord>,
            remote: Map<String, ActiveRegionAlertRecord>,
            hasLocalApiBaseline: Boolean
        ): Map<String, ActiveRegionAlertRecord> {
            if (remote.isEmpty()) return local
            val merged = LinkedHashMap(local)
            remote.forEach { (key, remoteRec) ->
                val localRec = merged[key]
                val isLocalFreshApi = localRec != null &&
                    localRec.sourceChannel in setOf("alerts_in_ua", "ubilling_raw_api", "ubilling_api", UBILLING_LEAD_SOURCE_CHANNEL) &&
                    !localRec.manualOverride
                when {
                    remoteRec.manualOverride -> merged[key] = remoteRec
                    !hasLocalApiBaseline -> merged[key] = remoteRec
                    localRec == null -> merged[key] = remoteRec
                    !isLocalFreshApi && remoteRec.receivedAtMillis >= localRec.receivedAtMillis ->
                        merged[key] = remoteRec
                }
            }
            return merged
        }

        internal fun extractEarlyDistrictAlertEvents(
            messages: List<com.example.data.model.ParsedTelegramMessage>,
            nowMillis: Long = System.currentTimeMillis()
        ): List<ParsedAlertEvent> {
            return extractEarlyAlertEventsFromPosts(
                posts = messages.map { FastAlertPost(it.channelUsername, it.rawText, it.timestampMillis) },
                nowMillis = nowMillis,
                allowOblastFromAlertChannels = false
            )
        }

        internal fun extractEarlyAlertEventsFromPosts(
            posts: List<FastAlertPost>,
            nowMillis: Long = System.currentTimeMillis(),
            allowOblastFromAlertChannels: Boolean = true
        ): List<ParsedAlertEvent> {
            val freshEvents = mutableListOf<ParsedAlertEvent>()
            val seenKeys = HashSet<String>()
            for (post in posts) {
                val ageMs = nowMillis - post.timestampMillis
                if (ageMs < -15_000L || ageMs > EARLY_ALERT_MAX_POST_AGE_MS) continue
                val cleanChannel = post.channelUsername.lowercase().removePrefix("@").trim()
                val isDedicatedAlertChannel = cleanChannel in EARLY_ALERT_CHANNELS
                val outcome = AlertMessageParser.parseAlertMessage(
                    rawText = post.rawText,
                    channelUsername = cleanChannel,
                    publishedAtMillis = post.timestampMillis,
                    receivedAtMillis = nowMillis,
                    channelPriority = if (isDedicatedAlertChannel) 95 else 85
                )
                if (outcome !is AlertParseOutcome.Events) continue
                for (ev in outcome.events) {
                    if (!ev.isStart) continue
                    val isRaionOrKyivCity = ev.raionId != null || ev.oblastId == "kyiv_city"
                    val isAllowedOblast = allowOblastFromAlertChannels && isDedicatedAlertChannel
                    if (!isRaionOrKyivCity && !isAllowedOblast) continue
                    if (isStandingAlertRegion(ev.regionKey, ev.oblastId)) continue
                    if (seenKeys.add(ev.regionKey)) {
                        freshEvents.add(ev)
                    }
                }
            }
            return freshEvents
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val liveAlertsFetcher = LiveAlertsFetcher()
    val soundPlayer = AlertSoundQueuePlayer(appContext)
    private val telegramSyncManager = com.example.data.telegram.TelegramBotSyncManager.getInstance(appContext)
    private val channelBroadcastBot = com.example.data.telegram.ChannelBroadcastBotManager.getInstance(appContext)

    private val cloudRepo: CloudAlertsRepository? = if (isFirebaseConfigured(appContext)) {
        runCatching { CloudAlertsRepository(appContext) }.getOrNull()
    } else null

    private val _config = MutableStateFlow(AirAlertSystemConfig())
    val config: StateFlow<AirAlertSystemConfig> = _config.asStateFlow()

    private val _configHistory = MutableStateFlow<List<AirAlertConfigHistoryEntry>>(emptyList())
    val configHistory: StateFlow<List<AirAlertConfigHistoryEntry>> = _configHistory.asStateFlow()

    private val _alerts = MutableStateFlow<Map<String, ActiveRegionAlertRecord>>(emptyMap())
    val alerts: StateFlow<Map<String, ActiveRegionAlertRecord>> = _alerts.asStateFlow()

    private val _history = MutableStateFlow<List<AlertHistoryEntry>>(emptyList())
    val history: StateFlow<List<AlertHistoryEntry>> = _history.asStateFlow()

    private val _reviewQueue = MutableStateFlow<List<AlertReviewItem>>(emptyList())
    val reviewQueue: StateFlow<List<AlertReviewItem>> = _reviewQueue.asStateFlow()

    private val _unmatchedRegions = MutableStateFlow<List<String>>(emptyList())
    val unmatchedRegions: StateFlow<List<String>> = _unmatchedRegions.asStateFlow()

    private val _syncHealth = MutableStateFlow(AlertSyncHealth())
    val syncHealth: StateFlow<AlertSyncHealth> = _syncHealth.asStateFlow()

    @Volatile private var lastSuccessfulSyncMillis: Long = 0L
    @Volatile private var lastDiskSaveMillis: Long = 0L
    @Volatile private var lastMeasuredLatencyMs: Long = 0L
    @Volatile private var lastRoundTripMs: Long = 0L
    @Volatile private var hasAlertBaseline: Boolean = false
    @Volatile private var lastSoundContext: Triple<HomeLocation, Set<String>, AlertSettings>? = null
    private val apiFetchInFlight = AtomicBoolean(false)
    private val fastAlertFetchInFlight = AtomicBoolean(false)
    private val earlyScraper = TelegramChannelScraper()
    private val appliedEarlySignatures = ConcurrentHashMap<String, Long>()
    private val lastApiClearedAtByKey = ConcurrentHashMap<String, Long>()
    private val missingSinceByKey = HashMap<String, Long>()
    private val missingPollsByKey = HashMap<String, Int>()
    private var lastReconciledSource: String? = null
    private var lastSourceSwitchMillis: Long = 0L
    private var cloudStarted = false
    private var realtimeLoopStarted = false
    private var earlyLoopStarted = false

    init {
        scope.launch {
            repository.markAlertFillsMigrationV9Done()
            val storedCfg = repository.airAlertConfigFlow.first()
            _config.value = storedCfg
            _configHistory.value = repository.airAlertConfigHistoryFlow.first()
            val storedAlerts = repository.activeAirAlertsFlow.first()
            val storedSyncMs = repository.airAlertLastSyncMillisFlow.first()
            lastSuccessfulSyncMillis = storedSyncMs
            _alerts.value = AlertMessageParser.applyHealthFlags(
                storedAlerts,
                storedSyncMs,
                System.currentTimeMillis(),
                storedCfg.staleThresholdSeconds,
                storedCfg.overdueAlertMinutes
            )
            _history.value = repository.alertHistoryFlow.first()
            _reviewQueue.value = repository.alertReviewQueueFlow.first()
            _unmatchedRegions.value = repository.unmatchedAlertRegionsFlow.first()
            if (storedCfg.alertSoundUrl.isNotBlank() || storedCfg.clearSoundUrl.isNotBlank()) {
                soundPlayer.preloadAll(storedCfg.alertSoundUrl, storedCfg.clearSoundUrl)
            }
            refreshHealthState(isConnected = true, sourceLabel = "Локальний кеш", error = null)
            startCloudObservers()
            startRealtimePollingLoop()
            startEarlyTelegramSignalLoop()
        }
    }

    /**
     * Triggers an immediate non-blocking API check (e.g., when background service starts
     * or network connectivity is restored) without waiting for Telegram channel scraping.
     */
    fun triggerImmediatePoll(authorName: String = "immediate_wakeup") {
        scope.launch {
            runCatching {
                syncFromApi(isSuperadmin = false, uid = null, authorName = authorName)
            }
        }
        scope.launch {
            runCatching {
                pollEarlyTelegramAlertChannels()
            }
        }
    }

    /**
     * Independent API polling loop paced strictly to devs.alerts.in.ua official limits
     * (7.5s = 8 req/min soft limit) when primary token is healthy, or 2.5s on the open
     * UkraineAlarm/Ubilling fallback feed with uncached periodic refreshes.
     */
    private fun startRealtimePollingLoop() {
        if (realtimeLoopStarted) return
        realtimeLoopStarted = true
        scope.launch {
            while (isActive) {
                val executed = runCatching {
                    syncFromApiAndReport(isSuperadmin = false, uid = null, authorName = "realtime_poll")
                }.getOrDefault(false)
                val intervalMs = if (executed) {
                    liveAlertsFetcher.recommendedPollDelayMs()
                } else {
                    // Another caller already had an HTTP fetch in flight — retry soon instead of sleeping a full cycle.
                    800L
                }
                delay(intervalMs)
            }
        }
    }

    /**
     * Independent fast-lane loop checking page 1 of dedicated air-raid alert channels
     * every 2.5s so sirens and map highlights arrive seconds ahead of REST API polling.
     */
    private fun startEarlyTelegramSignalLoop() {
        if (earlyLoopStarted) return
        earlyLoopStarted = true
        scope.launch {
            while (isActive) {
                runCatching { pollEarlyTelegramAlertChannels() }
                delay(EARLY_ALERT_POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun pollEarlyTelegramAlertChannels() = withContext(Dispatchers.IO) {
        if (!fastAlertFetchInFlight.compareAndSet(false, true)) return@withContext
        try {
            val posts = earlyScraper.fetchFastAlertChannels(
                usernames = EARLY_ALERT_CHANNELS.toList(),
                maxPostsPerChannel = 12
            )
            if (posts.isEmpty()) return@withContext
            val now = System.currentTimeMillis()
            val events = extractEarlyAlertEventsFromPosts(
                posts = posts.map { FastAlertPost(it.channelUsername, it.text, it.timestampMillis) },
                nowMillis = now,
                allowOblastFromAlertChannels = true
            )
            if (events.isNotEmpty()) {
                applyEarlyTelegramAlertHints(events)
            }
        } finally {
            fastAlertFetchInFlight.set(false)
        }
    }

    /**
     * Applies fresh air-raid alerts parsed from real Telegram monitoring posts
     * seconds before the official REST API updates. Promotes seamlessly to authoritative once
     * the API confirms without double-firing the siren, and expires after 75s if unconfirmed.
     */
    suspend fun applyEarlyTelegramAlertHints(events: List<ParsedAlertEvent>) {
        if (events.isEmpty()) return
        mutex.withLock {
            val now = System.currentTimeMillis()
            appliedEarlySignatures.entries.removeIf { now - it.value > EARLY_DEDUP_RETENTION_MS }
            lastApiClearedAtByKey.entries.removeIf { now - it.value > EARLY_DEDUP_RETENTION_MS }
            val prevMap = _alerts.value
            val nextMap = LinkedHashMap(prevMap)
            var changed = false
            for (ev in events) {
                if (!ev.isStart) continue
                if (isStandingAlertRegion(ev.regionKey, ev.oblastId)) continue
                val sigKey = "${ev.regionKey}_${ev.publishedAtMillis / 15_000L}"
                if (appliedEarlySignatures.containsKey(sigKey)) continue
                if (shouldIgnoreEarlyHintForOfficialPriority(
                        ev = ev,
                        currentAlerts = nextMap,
                        lastApiClearedAtMillis = lastApiClearedAtByKey[ev.regionKey]
                    )
                ) {
                    appliedEarlySignatures[sigKey] = now
                    continue
                }
                appliedEarlySignatures[sigKey] = now
                nextMap[ev.regionKey] = ActiveRegionAlertRecord(
                    regionKey = ev.regionKey,
                    regionKind = ev.regionKind,
                    regionName = ev.regionName,
                    oblastId = ev.oblastId,
                    raionId = ev.raionId,
                    active = true,
                    alertLevel = ev.alertLevel,
                    startedAtMillis = ev.publishedAtMillis.coerceAtMost(now),
                    endedAtMillis = null,
                    sourceChannel = EARLY_SOURCE_CHANNEL,
                    messageText = if (ev.alertLevel == AirAlertLevel.YELLOW) {
                        "Ранній сигнал TG (очікує API, жовтий): ${ev.regionName}"
                    } else {
                        "Ранній сигнал TG (очікує API): ${ev.regionName}"
                    },
                    publishedAtMillis = ev.publishedAtMillis,
                    receivedAtMillis = now,
                    latencyMs = (now - ev.publishedAtMillis).coerceAtLeast(0L),
                    manualOverride = false,
                    updatedByName = "Ранній сигнал TG"
                )
                changed = true
            }
            if (changed) {
                _alerts.value = nextMap
                if (hasAlertBaseline) {
                    dispatchAudioForTransitions(prevMap, nextMap)
                }
                val baseLabel = _syncHealth.value.sourceLabel
                    .removeSuffix(" (ранній сигнал TG)")
                    .ifBlank { "alerts.in.ua API" }
                refreshHealthState(
                    isConnected = true,
                    sourceLabel = "$baseLabel (ранній сигнал TG)",
                    error = null
                )
            }
        }
    }

    fun updateSoundContext(
        homeLocation: HomeLocation,
        watchlistRegionIds: Set<String>,
        alertSettings: AlertSettings
    ) {
        lastSoundContext = Triple(homeLocation, watchlistRegionIds, alertSettings)
    }

    private fun startCloudObservers() {
        val repo = cloudRepo ?: return
        if (cloudStarted) return
        cloudStarted = true

        scope.launch {
            repo.observeAlertConfig().collect { remoteCfg ->
                if (remoteCfg != null && remoteCfg.revision >= _config.value.revision) {
                    val urlsChanged = remoteCfg.alertSoundUrl != _config.value.alertSoundUrl ||
                        remoteCfg.clearSoundUrl != _config.value.clearSoundUrl
                    _config.value = remoteCfg
                    repository.saveAirAlertConfig(remoteCfg)
                    if (urlsChanged) {
                        soundPlayer.preloadAll(remoteCfg.alertSoundUrl, remoteCfg.clearSoundUrl)
                    }
                }
            }
        }

        scope.launch {
            repo.observeSharedAlerts().collect { (remoteMap, meta) ->
                // Never wipe live official API alerts with an empty Firestore /alerts collection
                if (remoteMap.isEmpty()) return@collect
                val now = System.currentTimeMillis()
                mutex.withLock {
                    val previous = _alerts.value
                    val cfg = _config.value
                    val hasLocalApiBaseline = lastReconciledSource != null ||
                        previous.values.any { it.sourceChannel in setOf("alerts_in_ua", "ubilling_raw_api", "ubilling_api") }
                    val merged = mergeRemoteAlertsWithLocal(
                        local = previous,
                        remote = remoteMap,
                        hasLocalApiBaseline = hasLocalApiBaseline
                    )
                    if (merged == previous) return@withLock
                    if (!meta.isFromCache && lastSuccessfulSyncMillis <= 0L) {
                        lastSuccessfulSyncMillis = now
                    }
                    val flagged = AlertMessageParser.applyHealthFlags(
                        merged,
                        if (lastSuccessfulSyncMillis > 0L) lastSuccessfulSyncMillis else now,
                        now,
                        cfg.staleThresholdSeconds,
                        cfg.overdueAlertMinutes
                    )
                    _alerts.value = flagged
                    repository.saveActiveAirAlerts(flagged, lastSuccessfulSyncMillis)
                    if (hasAlertBaseline) {
                        dispatchAudioForTransitions(previous, flagged)
                    } else if (flagged.isNotEmpty()) {
                        hasAlertBaseline = true
                    }
                    refreshHealthState(
                        isConnected = !meta.isFromCache || lastSuccessfulSyncMillis > 0L,
                        sourceLabel = if (hasLocalApiBaseline) {
                            _syncHealth.value.sourceLabel.ifBlank { "alerts.in.ua API" }
                        } else if (!meta.isFromCache) {
                            "Firestore /alerts (realtime)"
                        } else {
                            "Кеш /alerts"
                        },
                        error = null
                    )
                }
            }
        }

        scope.launch {
            repo.observeAlertHistory().collect { remoteHistory ->
                if (remoteHistory.isNotEmpty()) {
                    _history.value = remoteHistory
                    repository.saveAlertHistory(remoteHistory)
                }
            }
        }
    }

    /**
     * Strictly API-only air-raid alert synchronization.
     * Uses official alerts.in.ua v1 API when BuildConfig.ALERTS_IN_UA_TOKEN is set,
     * with automatic fallback to open UkraineAlarm/Ubilling API endpoints.
     * Telegram channels are never scraped for air-raid alert states.
     */
    suspend fun syncFromApi(
        isSuperadmin: Boolean,
        uid: String?,
        authorName: String
    ) {
        syncFromApiAndReport(isSuperadmin = isSuperadmin, uid = uid, authorName = authorName)
    }

    private suspend fun applyUbillingLeadAlerts(
        ubillingAlerts: List<LiveRegionAlert>,
        ubillingLabel: String
    ) {
        if (ubillingAlerts.isEmpty()) return
        mutex.withLock {
            val now = System.currentTimeMillis()
            val prevMap = _alerts.value
            val nextMap = LinkedHashMap(prevMap)
            var changed = false
            for (la in ubillingAlerts) {
                val obId = la.oblastId ?: la.raionId?.let { rid ->
                    com.example.data.geo.RaionBoundariesData.findRaionById(rid)?.oblastId
                } ?: continue
                val key = la.raionId ?: obId
                if (!shouldApplyUbillingLeadAlert(
                        regionKey = key,
                        oblastId = obId,
                        raionId = la.raionId,
                        startedAtMillis = la.startedAtMillis,
                        currentAlerts = nextMap,
                        lastApiClearedAtMillis = lastApiClearedAtByKey[key]
                    )
                ) continue
                nextMap[key] = ActiveRegionAlertRecord(
                    regionKey = key,
                    regionKind = when {
                        la.raionId != null -> AlertRegionKind.RAION
                        obId == "kyiv_city" -> AlertRegionKind.CITY
                        else -> AlertRegionKind.OBLAST
                    },
                    regionName = la.regionName,
                    oblastId = obId,
                    raionId = la.raionId,
                    active = true,
                    alertLevel = la.alertLevel,
                    startedAtMillis = la.startedAtMillis.coerceAtMost(now),
                    endedAtMillis = null,
                    sourceChannel = UBILLING_LEAD_SOURCE_CHANNEL,
                    messageText = if (la.alertLevel == AirAlertLevel.YELLOW) {
                        "Ubilling (очікує підтвердження API, жовта): ${la.regionName}"
                    } else {
                        "Ubilling (очікує підтвердження API): ${la.regionName}"
                    },
                    publishedAtMillis = la.startedAtMillis,
                    receivedAtMillis = now,
                    latencyMs = (now - la.startedAtMillis).coerceIn(0L, 120_000L),
                    manualOverride = false,
                    updatedByName = ubillingLabel
                )
                changed = true
            }
            if (changed) {
                _alerts.value = nextMap
                if (hasAlertBaseline) {
                    dispatchAudioForTransitions(prevMap, nextMap)
                    dispatchChannelBroadcasts(prevMap, nextMap)
                }
                refreshHealthState(
                    isConnected = true,
                    sourceLabel = "$ubillingLabel → підтвердження alerts.in.ua",
                    error = null
                )
            }
        }
    }

    private suspend fun syncFromApiAndReport(
        isSuperadmin: Boolean,
        uid: String?,
        authorName: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!apiFetchInFlight.compareAndSet(false, true)) return@withContext false
        val primaryEligible = liveAlertsFetcher.isPrimaryEligible(System.currentTimeMillis())
        val ubillingSnap: com.example.data.telegram.AlertsFeedSnapshot?
        val officialSnap: com.example.data.telegram.AlertsFeedSnapshot?
        try {
            // Stage 1: ALWAYS poll Ubilling first so alerts arrive earlier than the 7.5s official window.
            ubillingSnap = runCatching { liveAlertsFetcher.fetchUbillingFastSnapshot() }.getOrNull()
            if (ubillingSnap != null && ubillingSnap.fromNetwork && ubillingSnap.roundTripMs > 0L) {
                lastRoundTripMs = ubillingSnap.roundTripMs
                lastMeasuredLatencyMs = ubillingSnap.roundTripMs
            }
            if (primaryEligible && ubillingSnap != null && ubillingSnap.alerts.isNotEmpty() && hasAlertBaseline) {
                val leadLabel = if (ubillingSnap.source == AlertsFeedSource.UBILLING_RAW) {
                    "Ubilling RAW"
                } else {
                    "Ubilling API"
                }
                applyUbillingLeadAlerts(ubillingSnap.alerts, leadLabel)
            }
            // Stage 2: Confirm authoritatively via official alerts.in.ua API when its soft-limit window permits.
            officialSnap = if (liveAlertsFetcher.shouldPollOfficialNow()) {
                runCatching { liveAlertsFetcher.fetchOfficialConfirmationSnapshot() }.getOrNull()
            } else {
                null
            }
        } finally {
            apiFetchInFlight.set(false)
        }

        val apiSnap = officialSnap ?: if (!primaryEligible || !hasAlertBaseline) ubillingSnap else null
        if (apiSnap == null) {
            if (primaryEligible && ubillingSnap != null) {
                // We already applied any fresh Ubilling lead alerts; wait quietly for official confirmation window.
                return@withContext true
            }
            mutex.withLock {
                refreshHealthState(
                    isConnected = false,
                    sourceLabel = if (liveAlertsFetcher.hasAlertsInUaToken()) {
                        "API тривог (немає зв'язку)"
                    } else {
                        "API тривог (без ключа)"
                    },
                    error = "Не вдалося отримати дані від Ubilling та alerts.in.ua"
                )
            }
            return@withContext true
        }

        if (apiSnap.fromNetwork && apiSnap.roundTripMs > 0L) {
            lastRoundTripMs = apiSnap.roundTripMs
            lastMeasuredLatencyMs = apiSnap.roundTripMs
        }

        val (sourceChannel, sourceLabel) = when (apiSnap.source) {
            AlertsFeedSource.ALERTS_IN_UA_API -> "alerts_in_ua" to "Ubilling → alerts.in.ua API"
            AlertsFeedSource.UBILLING_RAW -> "ubilling_raw_api" to "UkraineAlarm API (Ubilling)"
            AlertsFeedSource.UBILLING_STATES -> "ubilling_api" to "Ubilling API"
        }

        // Fast path for HTTP 304 Not Modified / rate-limit cached hits:
        // Never skip when a pending all-clear awaits a second confirmation poll from the network.
        val missingLocalAlerts = apiSnap.alerts.isNotEmpty() && _alerts.value.values.none { it.active }
        val now = System.currentTimeMillis()
        val hasExpiredEarly = _alerts.value.values.any {
            it.active && !it.manualOverride &&
                ((it.sourceChannel == EARLY_SOURCE_CHANNEL && (now - it.receivedAtMillis) >= EARLY_ALERT_TTL_MS) ||
                    (it.sourceChannel == UBILLING_LEAD_SOURCE_CHANNEL && (now - it.receivedAtMillis) >= UBILLING_LEAD_TTL_MS))
        }
        val hasPendingClears = mutex.withLock { missingPollsByKey.isNotEmpty() }
        if (shouldSkipNotModifiedReconcile(
                notModified = apiSnap.notModified,
                fromNetwork = apiSnap.fromNetwork,
                hasAlertBaseline = hasAlertBaseline,
                missingLocalAlerts = missingLocalAlerts,
                hasExpiredEarly = hasExpiredEarly,
                hasPendingClears = hasPendingClears
            )
        ) {
            if (apiSnap.fromNetwork && apiSnap.fetchedAtMillis > lastSuccessfulSyncMillis) {
                lastSuccessfulSyncMillis = apiSnap.fetchedAtMillis
            }
            mutex.withLock {
                refreshHealthState(isConnected = true, sourceLabel = sourceLabel, error = apiSnap.warning)
            }
            return@withContext true
        }

        reconcileAuthoritativeApiSnapshot(
            apiAlerts = apiSnap.alerts,
            sourceChannel = sourceChannel,
            sourceLabel = sourceLabel,
            isSuperadmin = isSuperadmin,
            uid = uid,
            warning = apiSnap.warning,
            fromNetwork = apiSnap.fromNetwork
        )
        true
    }

    suspend fun syncFromAlertChannels(
        isSuperadmin: Boolean,
        uid: String?,
        authorName: String,
        officialFallback: List<LiveRegionAlert>? = null
    ) = syncFromApi(
        isSuperadmin = isSuperadmin,
        uid = uid,
        authorName = authorName
    )

    private suspend fun reconcileAuthoritativeApiSnapshot(
        apiAlerts: List<LiveRegionAlert>,
        sourceChannel: String,
        sourceLabel: String,
        isSuperadmin: Boolean,
        uid: String?,
        warning: String? = null,
        fromNetwork: Boolean = true
    ) {
        var cloudChangedRecords: List<ActiveRegionAlertRecord> = emptyList()
        var cloudNewHistory: List<AlertHistoryEntry> = emptyList()
        mutex.withLock {
        val now = System.currentTimeMillis()
        val cfg = _config.value
        val prevMap = _alerts.value
        val nextMap = LinkedHashMap(prevMap)
        val activeKeys = HashSet<String>()
        val changedRecords = mutableListOf<ActiveRegionAlertRecord>()
        val newHistoryEntries = mutableListOf<AlertHistoryEntry>()
        val updatedHistory = _history.value.toMutableList()
        val isAuthoritativeSource = sourceChannel == "alerts_in_ua"
        val sourceSwitched = lastReconciledSource != null && lastReconciledSource != sourceChannel
        val prevActiveOblastIds = prevMap.values.filter { it.active }.map { it.oblastId }.toSet()
        var freshestTransitionLatencyMs = 0L

        apiAlerts.forEach { la ->
            val obId = la.oblastId ?: la.raionId?.let { rid ->
                com.example.data.geo.RaionBoundariesData.findRaionById(rid)?.oblastId
            } ?: return@forEach
            val key = la.raionId ?: obId
            activeKeys.add(key)
            val existing = nextMap[key]
            if (existing?.manualOverride == true) return@forEach
            val wasActive = existing?.active == true
            val wasOblastAlreadyActive = obId in prevActiveOblastIds
            val lat = computeRegionLatencyMs(
                wasActive = wasActive,
                wasOblastAlreadyActive = wasOblastAlreadyActive,
                hasAlertBaseline = hasAlertBaseline,
                sourceSwitched = sourceSwitched,
                startedAtMillis = la.startedAtMillis,
                nowMillis = now,
                existingLatencyMs = existing?.latencyMs ?: 0L,
                lastRoundTripMs = lastRoundTripMs
            )
            if (hasAlertBaseline && !sourceSwitched && !wasActive && !wasOblastAlreadyActive &&
                (now - la.startedAtMillis) in 0L..120_000L
            ) {
                freshestTransitionLatencyMs = if (freshestTransitionLatencyMs == 0L) lat
                else minOf(freshestTransitionLatencyMs, lat)
            }
            val unchanged = existing != null &&
                wasActive &&
                existing.alertLevel == la.alertLevel &&
                existing.sourceChannel == sourceChannel &&
                existing.regionName == la.regionName &&
                existing.latencyMs in 0L..120_000L
            val rec = if (unchanged) {
                existing!!
            } else {
                ActiveRegionAlertRecord(
                    regionKey = key,
                    regionKind = when {
                        la.raionId != null -> AlertRegionKind.RAION
                        obId == "kyiv_city" -> AlertRegionKind.CITY
                        else -> AlertRegionKind.OBLAST
                    },
                    regionName = la.regionName,
                    oblastId = obId,
                    raionId = la.raionId,
                    active = true,
                    alertLevel = la.alertLevel,
                    startedAtMillis = existing?.takeIf { it.active && !isPreConfirmSource(it.sourceChannel) }?.startedAtMillis ?: la.startedAtMillis,
                    endedAtMillis = null,
                    sourceChannel = sourceChannel,
                    messageText = if (la.alertLevel == AirAlertLevel.YELLOW) {
                        "Жовта тривога (дрони): ${la.regionName}"
                    } else {
                        "Червона тривога: ${la.regionName}"
                    },
                    publishedAtMillis = la.startedAtMillis,
                    receivedAtMillis = now,
                    latencyMs = lat,
                    manualOverride = false,
                    updatedByName = sourceLabel
                )
            }
            nextMap[key] = rec
            val promotedFromEarly = existing != null && isPreConfirmSource(existing.sourceChannel)
            if (!wasActive || promotedFromEarly || existing.alertLevel != la.alertLevel) changedRecords.add(rec)
        }

        if (sourceSwitched) {
            lastSourceSwitchMillis = now
        }
        lastReconciledSource = sourceChannel
        val inSourceSwitchWindow = (now - lastSourceSwitchMillis) < SOURCE_SWITCH_GRACE_MS

        // Reset anti-flap counters for all currently active keys
        activeKeys.forEach { k ->
            missingSinceByKey.remove(k)
            missingPollsByKey.remove(k)
        }

        // Anti-flap reconciliation: never instantly clear standing alerts (Luhansk/Crimea) or transient API blips
        prevMap.forEach { (k, prev) ->
            if (prev.active && !prev.manualOverride && k !in activeKeys) {
                // Early TG and Ubilling-lead pre-alerts expire cleanly after TTL if unconfirmed,
                // or immediately once the official API confirms any raion inside that oblast.
                val wasEarlyHint = isPreConfirmSource(prev.sourceChannel)
                val leadTtlMs = if (prev.sourceChannel == UBILLING_LEAD_SOURCE_CHANNEL) {
                    UBILLING_LEAD_TTL_MS
                } else {
                    EARLY_ALERT_TTL_MS
                }
                if (wasEarlyHint) {
                    val oblastConfirmedByRaions = prev.raionId == null &&
                        nextMap.values.any {
                            it.active &&
                                !isPreConfirmSource(it.sourceChannel) &&
                                it.oblastId == prev.oblastId &&
                                it.regionKey in activeKeys
                        }
                    if (!oblastConfirmedByRaions && (now - prev.receivedAtMillis) < leadTtlMs) return@forEach
                    missingSinceByKey.remove(k)
                    missingPollsByKey.remove(k)
                    nextMap.remove(k)
                    return@forEach
                } else {
                    if (!fromNetwork) return@forEach
                    val firstMissing = missingSinceByKey.getOrPut(k) { now }
                    val polls = (missingPollsByKey[k] ?: 0) + 1
                    missingPollsByKey[k] = polls
                    val missingDurMs = (now - firstMissing).coerceAtLeast(0L)
                    val suppress = shouldSuppressAutoClear(
                        regionKey = k,
                        oblastId = prev.oblastId,
                        isAuthoritativeSource = isAuthoritativeSource,
                        sourceSwitched = inSourceSwitchWindow,
                        missingDurationMs = missingDurMs,
                        consecutiveMissingPolls = polls
                    )
                    if (suppress) return@forEach
                }

                missingSinceByKey.remove(k)
                missingPollsByKey.remove(k)
                lastApiClearedAtByKey[k] = now
                val dur = (now - prev.startedAtMillis).coerceAtLeast(0L)
                val cleared = prev.copy(
                    active = false,
                    endedAtMillis = now,
                    sourceChannel = sourceChannel,
                    messageText = "Відбій повітряної тривоги: ${prev.regionName}",
                    publishedAtMillis = now,
                    receivedAtMillis = now,
                    updatedByName = sourceLabel
                )
                nextMap[k] = cleared
                changedRecords.add(cleared)
                val hEntry = AlertHistoryEntry(
                    id = "h_${k}_${prev.startedAtMillis}",
                    regionKey = k,
                    regionName = prev.regionName,
                    oblastId = prev.oblastId,
                    raionId = prev.raionId,
                    startedAtMillis = prev.startedAtMillis,
                    endedAtMillis = now,
                    durationMillis = dur,
                    sourceChannel = sourceChannel,
                    messageText = "Відбій повітряної тривоги: ${prev.regionName}",
                    manualOverride = false
                )
                updatedHistory.removeAll { it.id == hEntry.id }
                updatedHistory.add(0, hEntry)
                newHistoryEntries.add(hEntry)
            }
        }

        if (fromNetwork || lastSuccessfulSyncMillis <= 0L) {
            lastSuccessfulSyncMillis = now
        }
        // Always report actual API round-trip latency (or a genuine fresh transition lag <= 120s),
        // never locking onto an old active alert's age like 518s.
        lastMeasuredLatencyMs = if (lastRoundTripMs > 0L) lastRoundTripMs else freshestTransitionLatencyMs

        val flagged = AlertMessageParser.applyHealthFlags(
            nextMap,
            lastSuccessfulSyncMillis,
            now,
            cfg.staleThresholdSeconds,
            cfg.overdueAlertMinutes
        )
        val alertsChanged = flagged != prevMap
        if (alertsChanged || !hasAlertBaseline) {
            _alerts.value = flagged
        }
        if (alertsChanged || !hasAlertBaseline || (now - lastDiskSaveMillis) >= 60_000L) {
            lastDiskSaveMillis = now
            repository.saveActiveAirAlerts(flagged, lastSuccessfulSyncMillis)
        }

        if (newHistoryEntries.isNotEmpty()) {
            val trimmed = updatedHistory.take(1000)
            _history.value = trimmed
            repository.saveAlertHistory(trimmed)
        }

        if (hasAlertBaseline) {
            dispatchAudioForTransitions(prevMap, flagged)
            dispatchChannelBroadcasts(prevMap, flagged)
        } else {
            hasAlertBaseline = true
        }

        refreshHealthState(isConnected = true, sourceLabel = sourceLabel, error = warning)
        cloudChangedRecords = changedRecords
        cloudNewHistory = newHistoryEntries
        }

        // Release mutex before Firestore writes so slow cloud I/O never stalls alert polling or early TG hints.
        if (isSuperadmin && !uid.isNullOrBlank() && cloudRepo != null &&
            (cloudChangedRecords.isNotEmpty() || cloudNewHistory.isNotEmpty())
        ) {
            val recordsToPush = cloudChangedRecords
            val historyToPush = cloudNewHistory
            scope.launch {
                recordsToPush.forEach { rec ->
                    runCatching { cloudRepo.upsertAlert(rec, uid) }
                }
                historyToPush.forEach { h ->
                    runCatching { cloudRepo.appendAlertHistory(h, uid) }
                }
            }
        }
    }

    fun refreshHealthTick(nowMillis: Long = System.currentTimeMillis()) {
        val cfg = _config.value
        val prev = _alerts.value
        val flagged = AlertMessageParser.applyHealthFlags(
            prev,
            lastSuccessfulSyncMillis,
            nowMillis,
            cfg.staleThresholdSeconds,
            cfg.overdueAlertMinutes
        )
        if (flagged != prev) {
            _alerts.value = flagged
        }
        refreshHealthState(
            isConnected = !flagged.values.any { it.isStale } && lastSuccessfulSyncMillis > 0L,
            sourceLabel = _syncHealth.value.sourceLabel,
            error = _syncHealth.value.lastError
        )
    }

    suspend fun manualSetRegionAlert(
        regionKey: String,
        regionKind: AlertRegionKind,
        regionName: String,
        oblastId: String,
        raionId: String?,
        active: Boolean,
        uid: String,
        authorName: String,
        alertLevel: AirAlertLevel = AirAlertLevel.RED
    ): Result<Unit> = mutex.withLock {
        val now = System.currentTimeMillis()
        val prev = _alerts.value[regionKey]
        val started = if (active) (prev?.takeIf { it.active }?.startedAtMillis ?: now) else (prev?.startedAtMillis ?: now)
        val levelLabel = if (alertLevel == AirAlertLevel.YELLOW) "Жовта тривога (дрони)" else "Червона тривога (ракетна)"
        val rec = ActiveRegionAlertRecord(
            regionKey = regionKey,
            regionKind = regionKind,
            regionName = regionName,
            oblastId = oblastId,
            raionId = raionId,
            active = active,
            alertLevel = if (active) alertLevel else (prev?.alertLevel ?: alertLevel),
            startedAtMillis = started,
            endedAtMillis = if (active) null else now,
            sourceChannel = "manual_admin",
            messageText = if (active) "Ручне увімкнення: $levelLabel ($authorName)" else "Ручний відбій ($authorName)",
            publishedAtMillis = now,
            receivedAtMillis = now,
            latencyMs = 0L,
            manualOverride = true,
            updatedByName = authorName
        )
        val prevMap = _alerts.value
        val nextMap = prevMap + (regionKey to rec)
        lastSuccessfulSyncMillis = now
        _alerts.value = AlertMessageParser.applyHealthFlags(
            nextMap, now, now, _config.value.staleThresholdSeconds, _config.value.overdueAlertMinutes
        )
        repository.saveActiveAirAlerts(_alerts.value, now)
        dispatchAudioForTransitions(prevMap, _alerts.value)

        var historyEntry: AlertHistoryEntry? = null
        if (!active && prev?.active == true) {
            historyEntry = AlertHistoryEntry(
                id = "mh_${regionKey}_$now",
                regionKey = regionKey,
                regionName = regionName,
                oblastId = oblastId,
                raionId = raionId,
                startedAtMillis = prev.startedAtMillis,
                endedAtMillis = now,
                durationMillis = (now - prev.startedAtMillis).coerceAtLeast(0L),
                sourceChannel = "manual_admin",
                messageText = "Ручний відбій ($authorName)",
                manualOverride = true
            )
            val updatedHist = (listOf(historyEntry) + _history.value).take(1000)
            _history.value = updatedHist
            repository.saveAlertHistory(updatedHist)
        }

        refreshHealthState(isConnected = true, sourceLabel = "Ручне керування адміна", error = null)

        val cloudRes = cloudRepo?.upsertAlert(rec, uid) ?: Result.success(Unit)
        if (historyEntry != null) cloudRepo?.appendAlertHistory(historyEntry, uid)
        cloudRes
    }

    suspend fun updateConfig(
        nextConfig: AirAlertSystemConfig,
        summary: String,
        uid: String,
        authorName: String
    ): Result<Unit> {
        val now = System.currentTimeMillis()
        val prev = _config.value
        val histEntry = AirAlertConfigHistoryEntry(
            version = prev.revision,
            summary = summary,
            timestampMillis = now,
            authorName = authorName,
            config = prev
        )
        val bumped = nextConfig.copy(
            revision = prev.revision + 1,
            updatedAtMillis = now,
            updatedByName = authorName
        )
        _config.value = bumped
        _configHistory.value = (listOf(histEntry) + _configHistory.value).take(30)
        repository.saveAirAlertConfig(bumped, histEntry)
        if (bumped.alertSoundUrl != prev.alertSoundUrl || bumped.clearSoundUrl != prev.clearSoundUrl) {
            soundPlayer.preloadAll(bumped.alertSoundUrl, bumped.clearSoundUrl)
        }
        refreshHealthTick(now)
        return cloudRepo?.saveAlertConfig(bumped, uid, authorName) ?: Result.success(Unit)
    }

    suspend fun rollbackConfig(
        entry: AirAlertConfigHistoryEntry,
        uid: String,
        authorName: String
    ): Result<Unit> {
        return updateConfig(
            nextConfig = entry.config,
            summary = "Відкат до версії v${entry.version}",
            uid = uid,
            authorName = authorName
        )
    }

    suspend fun resolveReviewItem(id: String, status: AlertReviewStatus) {
        val updated = _reviewQueue.value.map { if (it.id == id) it.copy(status = status) else it }
        _reviewQueue.value = updated
        repository.saveAlertReviewQueue(updated)
    }

    suspend fun removeUnmatchedRegion(name: String) {
        val updated = _unmatchedRegions.value.filterNot { it == name }
        _unmatchedRegions.value = updated
        repository.saveUnmatchedAlertRegions(updated)
    }

    fun testAlertStartSound(volumePercent: Int) {
        val sampleRegion = lastSoundContext?.first?.displayLabel?.takeIf { it.isNotBlank() } ?: "Київ"
        soundPlayer.enqueueAlertStart(
            eventKey = "test_start_${System.currentTimeMillis()}",
            volumePercent = volumePercent.coerceIn(0, 100),
            customUrl = _config.value.alertSoundUrl,
            isTest = true,
            regionName = sampleRegion
        )
    }

    fun testAlertYellowSound(volumePercent: Int) {
        val sampleRegion = lastSoundContext?.first?.displayLabel?.takeIf { it.isNotBlank() } ?: "Київ"
        soundPlayer.enqueueAlertYellow(
            eventKey = "test_yellow_${System.currentTimeMillis()}",
            volumePercent = volumePercent.coerceIn(0, 100),
            customUrl = "",
            isTest = true,
            regionName = sampleRegion
        )
    }

    fun testAlertClearSound(volumePercent: Int) {
        val sampleRegion = lastSoundContext?.first?.displayLabel?.takeIf { it.isNotBlank() } ?: "Київ"
        soundPlayer.enqueueAlertClear(
            eventKey = "test_clear_${System.currentTimeMillis()}",
            volumePercent = volumePercent.coerceIn(0, 100),
            customUrl = _config.value.clearSoundUrl,
            isTest = true,
            regionName = sampleRegion
        )
    }

    private fun dispatchAudioForTransitions(
        previous: Map<String, ActiveRegionAlertRecord>,
        current: Map<String, ActiveRegionAlertRecord>
    ) {
        val ctx = lastSoundContext ?: return
        val (home, watchlistIds, settings) = ctx
        if (!settings.soundAlertsEnabled || !settings.soundOptInCompleted) return
        if (settings.respectSilentMode && soundPlayer.isSystemSoundMuted()) return

        val quietBlock = RadarAlertEngine.isWithinQuietHours(settings, isCritical = true)
        if (quietBlock) return

        fun matchesScope(rec: ActiveRegionAlertRecord): Boolean {
            return AlertMessageParser.shouldPlayAlertSoundForRegion(
                record = rec,
                home = home,
                selectedRegionsOnly = settings.alertSoundSelectedRegionsOnly
            )
        }

        val cfg = _config.value
        current.forEach { (key, curr) ->
            // Never spam audio flaps for standing permanent-alert regions unless user explicitly chose that region as home
            val isStanding = isStandingAlertRegion(key, curr.oblastId)
            val isHomeStanding = home.oblastId == curr.oblastId || home.raionId == key
            if (isStanding && !isHomeStanding) return@forEach

            val prev = previous[key]
            val wasActive = prev?.active == true
            val escalatedToRed = wasActive && curr.active &&
                prev?.alertLevel == AirAlertLevel.YELLOW && curr.alertLevel == AirAlertLevel.RED
            if ((!wasActive && curr.active || escalatedToRed) && matchesScope(curr)) {
                val tgEventKey: String
                val tgText: String
                if (curr.alertLevel == AirAlertLevel.YELLOW && !escalatedToRed) {
                    tgEventKey = "yellow_${key}_${curr.startedAtMillis}"
                    tgText = "🟡 Увага! Повітряна тривога (жовтий рівень)\nРегіон: ${curr.regionName}"
                    soundPlayer.enqueueAlertYellow(
                        eventKey = tgEventKey,
                        volumePercent = settings.alertVolumePercent,
                        customUrl = "",
                        regionName = curr.regionName
                    )
                } else {
                    tgEventKey = if (escalatedToRed) {
                        "escalate_red_${key}_${curr.receivedAtMillis}"
                    } else {
                        "start_${key}_${curr.startedAtMillis}"
                    }
                    tgText = "🔴 Увага! Повітряна тривога (червоний рівень)\nРегіон: ${curr.regionName}"
                    soundPlayer.enqueueAlertStart(
                        eventKey = tgEventKey,
                        volumePercent = settings.alertVolumePercent,
                        customUrl = cfg.alertSoundUrl,
                        regionName = curr.regionName
                    )
                }
                scope.launch {
                    telegramSyncManager.sendAlertNotification(tgEventKey, tgText)
                }
            } else if (wasActive && prev?.sourceChannel != EARLY_SOURCE_CHANNEL && !curr.active && matchesScope(curr) && settings.notifyOnAllClear) {
                val clearKey = "clear_${key}_${curr.endedAtMillis ?: curr.receivedAtMillis}"
                soundPlayer.enqueueAlertClear(
                    eventKey = clearKey,
                    volumePercent = settings.alertVolumePercent,
                    customUrl = cfg.clearSoundUrl,
                    regionName = curr.regionName
                )
                scope.launch {
                    telegramSyncManager.sendAlertNotification(
                        clearKey,
                        "🟢 Відбій повітряної тривоги\nРегіон: ${curr.regionName}"
                    )
                }
            }
        }
    }

    private fun dispatchChannelBroadcasts(
        previous: Map<String, ActiveRegionAlertRecord>,
        current: Map<String, ActiveRegionAlertRecord>
    ) {
        if (!channelBroadcastBot.state.value.hasToken || !channelBroadcastBot.state.value.autoBroadcastEnabled) return
        current.forEach { (key, curr) ->
            // Skip standing permanent-alert regions unless explicitly switched
            if (isStandingAlertRegion(key, curr.oblastId)) return@forEach
            val prev = previous[key]
            val wasActive = prev?.active == true
            val escalatedToRed = wasActive && curr.active &&
                prev?.alertLevel == AirAlertLevel.YELLOW && curr.alertLevel == AirAlertLevel.RED
            when {
                (!wasActive && curr.active) || escalatedToRed -> {
                    val eventKey = if (escalatedToRed) {
                        "bc_esc_${key}_${curr.receivedAtMillis}"
                    } else {
                        "bc_start_${key}_${curr.alertLevel.name}_${curr.startedAtMillis}"
                    }
                    scope.launch {
                        channelBroadcastBot.broadcastAlertTransition(
                            eventKey = eventKey,
                            oblastId = curr.oblastId,
                            raionId = curr.raionId,
                            regionName = curr.regionName,
                            isStart = true,
                            alertLevel = curr.alertLevel
                        )
                    }
                }
                wasActive && !curr.active -> {
                    val clearKey = "bc_clear_${key}_${curr.endedAtMillis ?: curr.receivedAtMillis}"
                    scope.launch {
                        channelBroadcastBot.broadcastAlertTransition(
                            eventKey = clearKey,
                            oblastId = curr.oblastId,
                            raionId = curr.raionId,
                            regionName = curr.regionName,
                            isStart = false,
                            alertLevel = curr.alertLevel
                        )
                    }
                }
            }
        }
    }

    private fun refreshHealthState(isConnected: Boolean, sourceLabel: String, error: String?) {
        val cfg = _config.value
        val now = System.currentTimeMillis()
        val activeList = _alerts.value.values.filter { it.active }
        val activeOblasts = activeList.map { it.oblastId }.toSet().size
        val activeRaions = activeList.count { it.raionId != null }
        val overdue = activeList.count { it.isOverdue }
        val stale = lastSuccessfulSyncMillis <= 0L ||
            (now - lastSuccessfulSyncMillis) > cfg.staleThresholdSeconds.coerceAtLeast(30) * 1000L
        val next = AlertSyncHealth(
            isConnected = isConnected && !stale,
            isStale = stale,
            lastUpdateMillis = lastSuccessfulSyncMillis,
            lastError = error,
            measuredLatencyMs = lastMeasuredLatencyMs,
            expectedLatencyMs = cfg.expectedLatencyMs,
            activeOblastsCount = activeOblasts,
            activeRaionsCount = activeRaions,
            overdueAlertsCount = overdue,
            sourceLabel = sourceLabel
        )
        val prev = _syncHealth.value
        val semanticSame = prev.isConnected == next.isConnected &&
            prev.isStale == next.isStale &&
            prev.lastError == next.lastError &&
            prev.measuredLatencyMs == next.measuredLatencyMs &&
            prev.activeOblastsCount == next.activeOblastsCount &&
            prev.activeRaionsCount == next.activeRaionsCount &&
            prev.overdueAlertsCount == next.overdueAlertsCount &&
            prev.sourceLabel == next.sourceLabel
        if (!semanticSame || (next.lastUpdateMillis - prev.lastUpdateMillis) >= 2_000L) {
            _syncHealth.value = next
        }
    }

    fun release() {
        soundPlayer.release()
    }
}
