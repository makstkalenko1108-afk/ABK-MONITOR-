package com.example.alerts

import android.content.Context
import android.util.Log
import com.example.data.alerts.AlertMessageParser
import com.example.data.alerts.AlertParseOutcome
import com.example.data.alerts.ParsedAlertEvent
import com.example.data.firebase.CloudAlertsRepository
import com.example.data.model.ActiveRegionAlertRecord
import com.example.data.model.AirAlertConfigHistoryEntry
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
import com.example.ui.auth.isFirebaseConfigured
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Independent air-raid alert synchronization controller shared by UI and background service.
 * Keeps air-raid alerts completely decoupled from airborne radar targets:
 * - Targets never turn alerts ON; missing targets never turn alerts OFF.
 * - Subscribes to Firestore /alerts in real time so all devices show identical state.
 * - Reads configured Telegram alert channels (no client tokens) and publishes to /alerts when superadmin.
 * - Drives dual-format preloaded audio queue with strict priority, deduplication, and stale tracking.
 */
class AirAlertController(
    private val appContext: Context,
    private val repository: RadarRepository
) {
    companion object {
        private const val TAG = "AirAlertController"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val scraper = TelegramChannelScraper()
    private val liveAlertsFetcher = LiveAlertsFetcher()
    val soundPlayer = AlertSoundQueuePlayer(appContext)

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
    @Volatile private var lastMeasuredLatencyMs: Long = 0L
    @Volatile private var hasAlertBaseline: Boolean = false
    @Volatile private var lastSoundContext: Triple<HomeLocation, Set<String>, AlertSettings>? = null
    private var cloudStarted = false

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
                if (remoteMap.isNotEmpty() || !meta.isFromCache) {
                    val now = System.currentTimeMillis()
                    if (!meta.isFromCache) {
                        lastSuccessfulSyncMillis = now
                    }
                    mutex.withLock {
                        val previous = _alerts.value
                        val cfg = _config.value
                        val merged = LinkedHashMap(remoteMap)
                        val flagged = AlertMessageParser.applyHealthFlags(
                            merged,
                            lastSuccessfulSyncMillis,
                            now,
                            cfg.staleThresholdSeconds,
                            cfg.overdueAlertMinutes
                        )
                        _alerts.value = flagged
                        repository.saveActiveAirAlerts(flagged, lastSuccessfulSyncMillis)
                        if (hasAlertBaseline) {
                            dispatchAudioForTransitions(previous, flagged)
                        } else {
                            hasAlertBaseline = true
                        }
                        refreshHealthState(
                            isConnected = !meta.isFromCache || lastSuccessfulSyncMillis > 0L,
                            sourceLabel = if (!meta.isFromCache) "Firestore /alerts (realtime)" else "Кеш /alerts",
                            error = null
                        )
                    }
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
     * Reads configured Telegram alert channels (using the existing public scraper, zero tokens in app),
     * parses start/clear events, deduplicates across channels, measures end-to-end latency,
     * updates local state & Firestore /alerts (if superadmin), and fires audio transitions.
     */
    suspend fun syncFromAlertChannels(
        isSuperadmin: Boolean,
        uid: String?,
        authorName: String,
        officialFallback: List<LiveRegionAlert>? = null
    ) = withContext(Dispatchers.IO) {
        val cfg = _config.value
        val enabledChannels = cfg.channels
            .filter { it.enabled && it.username.isNotBlank() }
            .sortedByDescending { it.priority }

        val receivedAt = System.currentTimeMillis()
        // 0. Primary authoritative source when BuildConfig.ALERTS_IN_UA_TOKEN is configured
        val apiSnap = if (liveAlertsFetcher.hasAlertsInUaToken()) {
            runCatching { liveAlertsFetcher.fetchAlertsSnapshot() }.getOrNull()
        } else null
        if (apiSnap != null && apiSnap.source == AlertsFeedSource.ALERTS_IN_UA_API && apiSnap.isAuthoritative) {
            reconcileAuthoritativeApiSnapshot(
                apiAlerts = apiSnap.alerts,
                sourceChannel = "alerts_in_ua",
                sourceLabel = "alerts.in.ua API",
                isSuperadmin = isSuperadmin,
                uid = uid
            )
            return@withContext
        }
        val effectiveFallback = officialFallback?.takeIf { it.isNotEmpty() } ?: apiSnap?.alerts

        val parsedEvents = mutableListOf<ParsedAlertEvent>()
        val newUnmatched = mutableListOf<String>()
        val newReviewItems = mutableListOf<AlertReviewItem>()
        var channelsOk = 0
        var lastErr: String? = apiSnap?.warning

        for (ch in enabledChannels) {
            val info = com.example.data.model.TelegramChannelInfo(
                username = ch.username,
                title = ch.title,
                category = com.example.data.model.ChannelCategory.NATIONAL,
                reliabilityWeight = ch.priority.toFloat(),
                isEnabled = true,
                isBuiltIn = false
            )
            val result = runCatching { scraper.scrapeSingle(info) }.getOrNull()
            if (result == null || result.status == com.example.data.model.ChannelSyncStatus.ERROR) {
                lastErr = "Немає зв'язку з @${ch.username}"
                continue
            }
            channelsOk++
            result.posts.sortedBy { it.timestampMillis }.forEach { post ->
                when (val outcome = AlertMessageParser.parseAlertMessage(
                    rawText = post.text,
                    channelUsername = ch.username,
                    publishedAtMillis = post.timestampMillis,
                    receivedAtMillis = receivedAt,
                    config = cfg,
                    channelPriority = ch.priority
                )) {
                    is AlertParseOutcome.Events -> {
                        parsedEvents.addAll(outcome.events)
                        newUnmatched.addAll(outcome.unmatchedNames)
                    }
                    is AlertParseOutcome.Ambiguous -> {
                        newUnmatched.addAll(outcome.unmatchedNames)
                        val dedupId = "rev_${ch.username}_${post.timestampMillis}"
                        if (_reviewQueue.value.none { it.id == dedupId }) {
                            newReviewItems.add(
                                AlertReviewItem(
                                    id = dedupId,
                                    channelUsername = ch.username,
                                    rawText = outcome.rawText.take(320),
                                    reason = outcome.reason,
                                    timestampMillis = post.timestampMillis
                                )
                            )
                        }
                    }
                    is AlertParseOutcome.IgnoredNoise -> Unit
                }
            }
        }

        val deduped = AlertMessageParser.deduplicateAlertEvents(parsedEvents, cfg.dedupWindowSeconds)
        val gotAnyData = channelsOk > 0 || !effectiveFallback.isNullOrEmpty()

        mutex.withLock {
            val now = System.currentTimeMillis()
            val prevMap = _alerts.value
            val nextMap = LinkedHashMap(prevMap)
            val updatedHistory = _history.value.toMutableList()
            val changedRecords = mutableListOf<ActiveRegionAlertRecord>()
            val newHistoryEntries = mutableListOf<AlertHistoryEntry>()

            // Apply channel-parsed alert events in chronological order
            deduped.sortedBy { it.publishedAtMillis }.forEach { ev ->
                val existing = nextMap[ev.regionKey]
                // Never override an explicit manual superadmin lock unless newer event arrives after it
                if (existing != null && existing.manualOverride && ev.publishedAtMillis <= existing.receivedAtMillis) {
                    return@forEach
                }
                if (ev.latencyMs > 0L) {
                    lastMeasuredLatencyMs = ev.latencyMs.coerceAtMost(600_000L)
                }
                if (ev.isStart) {
                    if (existing == null || !existing.active || ev.publishedAtMillis > existing.startedAtMillis) {
                        val rec = ActiveRegionAlertRecord(
                            regionKey = ev.regionKey,
                            regionKind = ev.regionKind,
                            regionName = ev.regionName,
                            oblastId = ev.oblastId,
                            raionId = ev.raionId,
                            active = true,
                            startedAtMillis = existing?.takeIf { it.active }?.startedAtMillis ?: ev.publishedAtMillis,
                            endedAtMillis = null,
                            sourceChannel = ev.sourceChannel,
                            messageText = ev.rawText,
                            publishedAtMillis = ev.publishedAtMillis,
                            receivedAtMillis = ev.receivedAtMillis,
                            latencyMs = ev.latencyMs,
                            manualOverride = false,
                            updatedByName = "@${ev.sourceChannel}"
                        )
                        nextMap[ev.regionKey] = rec
                        changedRecords.add(rec)
                    }
                } else {
                    // All-clear clears strictly by explicit clear message!
                    if (existing != null && existing.active) {
                        val dur = (ev.publishedAtMillis - existing.startedAtMillis).coerceAtLeast(0L)
                        val rec = existing.copy(
                            active = false,
                            endedAtMillis = ev.publishedAtMillis,
                            sourceChannel = ev.sourceChannel,
                            messageText = ev.rawText,
                            publishedAtMillis = ev.publishedAtMillis,
                            receivedAtMillis = ev.receivedAtMillis,
                            latencyMs = ev.latencyMs,
                            manualOverride = false,
                            updatedByName = "@${ev.sourceChannel}"
                        )
                        nextMap[ev.regionKey] = rec
                        changedRecords.add(rec)
                        val hEntry = AlertHistoryEntry(
                            id = "h_${ev.regionKey}_${existing.startedAtMillis}",
                            regionKey = ev.regionKey,
                            regionName = existing.regionName,
                            oblastId = existing.oblastId,
                            raionId = existing.raionId,
                            startedAtMillis = existing.startedAtMillis,
                            endedAtMillis = ev.publishedAtMillis,
                            durationMillis = dur,
                            sourceChannel = ev.sourceChannel,
                            messageText = ev.rawText,
                            manualOverride = false
                        )
                        updatedHistory.removeAll { it.id == hEntry.id }
                        updatedHistory.add(0, hEntry)
                        newHistoryEntries.add(hEntry)
                    }
                }
            }

            // Reconcile official fallback snapshot on reconnect (so cleared regions never stay stuck!)
            if (effectiveFallback != null && channelsOk == 0) {
                val activeKeys = HashSet<String>()
                effectiveFallback.forEach { la ->
                    val obId = la.oblastId ?: la.raionId?.let { rid ->
                        com.example.data.geo.RaionBoundariesData.findRaionById(rid)?.oblastId
                    } ?: return@forEach
                    val key = la.raionId ?: obId
                    activeKeys.add(key)
                    val existing = nextMap[key]
                    if (existing?.manualOverride == true) return@forEach
                    val rec = ActiveRegionAlertRecord(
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
                        startedAtMillis = existing?.takeIf { it.active }?.startedAtMillis ?: la.startedAtMillis,
                        endedAtMillis = null,
                        sourceChannel = "official_feed",
                        messageText = "Повітряна тривога: ${la.regionName}",
                        publishedAtMillis = la.startedAtMillis,
                        receivedAtMillis = now,
                        latencyMs = (now - la.startedAtMillis).coerceIn(0L, 600_000L),
                        manualOverride = false,
                        updatedByName = "Офіційна карта"
                    )
                    nextMap[key] = rec
                    if (existing?.active != true) changedRecords.add(rec)
                }
                // Clear stale non-manual entries absent from authoritative fallback snapshot
                prevMap.forEach { (k, prev) ->
                    if (prev.active && !prev.manualOverride && k !in activeKeys) {
                        val cleared = prev.copy(active = false, endedAtMillis = now, sourceChannel = "official_feed")
                        nextMap[k] = cleared
                        changedRecords.add(cleared)
                    }
                }
            }

            if (gotAnyData) {
                lastSuccessfulSyncMillis = now
            }

            val flagged = AlertMessageParser.applyHealthFlags(
                nextMap,
                lastSuccessfulSyncMillis,
                now,
                cfg.staleThresholdSeconds,
                cfg.overdueAlertMinutes
            )
            _alerts.value = flagged
            repository.saveActiveAirAlerts(flagged, lastSuccessfulSyncMillis)

            if (newHistoryEntries.isNotEmpty()) {
                val trimmed = updatedHistory.take(300)
                _history.value = trimmed
                repository.saveAlertHistory(trimmed)
            }
            if (newUnmatched.isNotEmpty()) {
                val mergedUnmatched = (_unmatchedRegions.value + newUnmatched).distinct().take(80)
                _unmatchedRegions.value = mergedUnmatched
                repository.saveUnmatchedAlertRegions(mergedUnmatched)
            }
            if (newReviewItems.isNotEmpty()) {
                val mergedRev = (newReviewItems + _reviewQueue.value).take(80)
                _reviewQueue.value = mergedRev
                repository.saveAlertReviewQueue(mergedRev)
            }

            if (hasAlertBaseline) {
                dispatchAudioForTransitions(prevMap, flagged)
            } else if (gotAnyData) {
                hasAlertBaseline = true
            }

            val srcLabel = when {
                channelsOk > 0 -> "Telegram ($channelsOk/${enabledChannels.size})"
                !effectiveFallback.isNullOrEmpty() -> "Резерв: офіційна карта"
                else -> "Немає зв'язку з джерелом"
            }
            refreshHealthState(isConnected = gotAnyData, sourceLabel = srcLabel, error = if (gotAnyData) apiSnap?.warning else lastErr)

            // Sync updates to Firestore /alerts when superadmin is signed in
            if (isSuperadmin && !uid.isNullOrBlank() && cloudRepo != null) {
                changedRecords.forEach { rec ->
                    cloudRepo.upsertAlert(rec, uid)
                }
                newHistoryEntries.forEach { h ->
                    cloudRepo.appendAlertHistory(h, uid)
                }
            }
        }
    }

    private suspend fun reconcileAuthoritativeApiSnapshot(
        apiAlerts: List<LiveRegionAlert>,
        sourceChannel: String,
        sourceLabel: String,
        isSuperadmin: Boolean,
        uid: String?
    ) = mutex.withLock {
        val now = System.currentTimeMillis()
        val cfg = _config.value
        val prevMap = _alerts.value
        val nextMap = LinkedHashMap(prevMap)
        val activeKeys = HashSet<String>()
        val changedRecords = mutableListOf<ActiveRegionAlertRecord>()
        val newHistoryEntries = mutableListOf<AlertHistoryEntry>()
        val updatedHistory = _history.value.toMutableList()
        var freshestLatencyMs = lastMeasuredLatencyMs

        apiAlerts.forEach { la ->
            val obId = la.oblastId ?: la.raionId?.let { rid ->
                com.example.data.geo.RaionBoundariesData.findRaionById(rid)?.oblastId
            } ?: return@forEach
            val key = la.raionId ?: obId
            activeKeys.add(key)
            val existing = nextMap[key]
            if (existing?.manualOverride == true) return@forEach
            val wasActive = existing?.active == true
            val lat = if (!wasActive && la.startedAtMillis in (now - 600_000L)..now) {
                (now - la.startedAtMillis).coerceAtLeast(0L)
            } else {
                existing?.latencyMs ?: 0L
            }
            if (!wasActive && lat > 0L) freshestLatencyMs = lat
            val rec = ActiveRegionAlertRecord(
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
                startedAtMillis = existing?.takeIf { it.active }?.startedAtMillis ?: la.startedAtMillis,
                endedAtMillis = null,
                sourceChannel = sourceChannel,
                messageText = "Повітряна тривога: ${la.regionName}",
                publishedAtMillis = la.startedAtMillis,
                receivedAtMillis = now,
                latencyMs = lat,
                manualOverride = false,
                updatedByName = sourceLabel
            )
            nextMap[key] = rec
            if (!wasActive) changedRecords.add(rec)
        }

        // Authoritative snapshot: any non-manual active record absent from activeKeys is now cleared
        prevMap.forEach { (k, prev) ->
            if (prev.active && !prev.manualOverride && k !in activeKeys) {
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

        lastSuccessfulSyncMillis = now
        lastMeasuredLatencyMs = freshestLatencyMs

        val flagged = AlertMessageParser.applyHealthFlags(
            nextMap,
            lastSuccessfulSyncMillis,
            now,
            cfg.staleThresholdSeconds,
            cfg.overdueAlertMinutes
        )
        _alerts.value = flagged
        repository.saveActiveAirAlerts(flagged, lastSuccessfulSyncMillis)

        if (newHistoryEntries.isNotEmpty()) {
            val trimmed = updatedHistory.take(300)
            _history.value = trimmed
            repository.saveAlertHistory(trimmed)
        }

        if (hasAlertBaseline) {
            dispatchAudioForTransitions(prevMap, flagged)
        } else {
            hasAlertBaseline = true
        }

        refreshHealthState(isConnected = true, sourceLabel = sourceLabel, error = null)

        if (isSuperadmin && !uid.isNullOrBlank() && cloudRepo != null) {
            changedRecords.forEach { rec ->
                cloudRepo.upsertAlert(rec, uid)
            }
            newHistoryEntries.forEach { h ->
                cloudRepo.appendAlertHistory(h, uid)
            }
        }
    }

    fun refreshHealthTick(nowMillis: Long = System.currentTimeMillis()) {
        val cfg = _config.value
        val flagged = AlertMessageParser.applyHealthFlags(
            _alerts.value,
            lastSuccessfulSyncMillis,
            nowMillis,
            cfg.staleThresholdSeconds,
            cfg.overdueAlertMinutes
        )
        _alerts.value = flagged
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
        authorName: String
    ): Result<Unit> = mutex.withLock {
        val now = System.currentTimeMillis()
        val prev = _alerts.value[regionKey]
        val started = if (active) (prev?.takeIf { it.active }?.startedAtMillis ?: now) else (prev?.startedAtMillis ?: now)
        val rec = ActiveRegionAlertRecord(
            regionKey = regionKey,
            regionKind = regionKind,
            regionName = regionName,
            oblastId = oblastId,
            raionId = raionId,
            active = active,
            startedAtMillis = started,
            endedAtMillis = if (active) null else now,
            sourceChannel = "manual_admin",
            messageText = if (active) "Ручне увімкнення тривоги ($authorName)" else "Ручний відбій ($authorName)",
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
            val updatedHist = (listOf(historyEntry) + _history.value).take(300)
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
        soundPlayer.enqueueAlertStart(
            eventKey = "test_start_${System.currentTimeMillis()}",
            volumePercent = volumePercent.coerceIn(0, 100),
            customUrl = _config.value.alertSoundUrl,
            isTest = true
        )
    }

    fun testAlertClearSound(volumePercent: Int) {
        soundPlayer.enqueueAlertClear(
            eventKey = "test_clear_${System.currentTimeMillis()}",
            volumePercent = volumePercent.coerceIn(0, 100),
            customUrl = _config.value.clearSoundUrl,
            isTest = true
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
            val prev = previous[key]
            val wasActive = prev?.active == true
            if (!wasActive && curr.active && matchesScope(curr)) {
                soundPlayer.enqueueAlertStart(
                    eventKey = "start_${key}_${curr.startedAtMillis}",
                    volumePercent = settings.alertVolumePercent,
                    customUrl = cfg.alertSoundUrl
                )
            } else if (wasActive && !curr.active && matchesScope(curr) && settings.notifyOnAllClear) {
                soundPlayer.enqueueAlertClear(
                    eventKey = "clear_${key}_${curr.endedAtMillis ?: curr.receivedAtMillis}",
                    volumePercent = settings.alertVolumePercent,
                    customUrl = cfg.clearSoundUrl
                )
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
        _syncHealth.value = AlertSyncHealth(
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
    }

    fun release() {
        soundPlayer.release()
    }
}
