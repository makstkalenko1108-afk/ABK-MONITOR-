package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.ActiveRegionAlertRecord
import com.example.data.model.AirAlertLevel
import com.example.data.model.AirAlertSystemConfig
import com.example.data.model.AlertHistoryEntry
import com.example.data.model.AlertRegionKind
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class CloudAlertsRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private const val TAG = "CloudAlertsRepo"
    }

    private suspend fun <T> safeWrite(
        operationType: OperationType,
        path: String,
        uid: String?,
        block: suspend () -> T
    ): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        val fsEx = e.unwrapFirestoreException()
        if (fsEx == null) throw e
        logIssue(fsEx, operationType, path, uid)
        Result.failure(fsEx)
    } catch (e: Exception) {
        val fsEx = e.unwrapFirestoreException() ?: e
        logIssue(fsEx, operationType, path, uid)
        Result.failure(fsEx)
    }

    private fun logIssue(error: Exception, op: OperationType, path: String?, uid: String?) {
        try {
            handleFirestoreError(error, op, path, uid)
        } catch (_: Exception) {
            // Structured error already logged
        }
    }

    fun observeSharedAlerts(): Flow<Pair<Map<String, ActiveRegionAlertRecord>, CloudSyncMeta>> {
        val query = db.collection("alerts").limit(200)
        return query.snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val map = LinkedHashMap<String, ActiveRegionAlertRecord>()
                snapshot.documents.forEach { doc ->
                    val key = doc.getString("regionKey")?.takeIf { it.isNotBlank() } ?: doc.id
                    val kindRaw = doc.getString("regionKind").orEmpty()
                    val kind = AlertRegionKind.entries.firstOrNull { it.name == kindRaw } ?: AlertRegionKind.OBLAST
                    val name = doc.getString("regionName").orEmpty().ifBlank { key }
                    val obId = doc.getString("oblastId").orEmpty().ifBlank { return@forEach }
                    val rId = doc.getString("raionId")?.takeIf { it.isNotBlank() }
                    val active = doc.getBoolean("active") ?: false
                    val levelRaw = doc.getString("alertLevel").orEmpty()
                    val alertLevel = AirAlertLevel.entries.firstOrNull { it.name == levelRaw } ?: AirAlertLevel.RED
                    val startedMs = (doc.get("startedAtMillis") as? Number)?.toLong() ?: 0L
                    val endedMs = (doc.get("endedAtMillis") as? Number)?.toLong()
                    val source = doc.getString("sourceChannel").orEmpty().ifBlank { "telegram" }
                    val msgText = doc.getString("messageText").orEmpty()
                    val pubMs = (doc.get("publishedAtMillis") as? Number)?.toLong() ?: startedMs
                    val recMs = (doc.get("receivedAtMillis") as? Number)?.toLong() ?: pubMs
                    val latMs = (doc.get("latencyMs") as? Number)?.toLong() ?: (recMs - pubMs).coerceAtLeast(0L)
                    val manual = doc.getBoolean("manualOverride") ?: false
                    val author = doc.getString("updatedByName").orEmpty()
                    map[key] = ActiveRegionAlertRecord(
                        regionKey = key,
                        regionKind = kind,
                        regionName = name,
                        oblastId = obId,
                        raionId = rId,
                        active = active,
                        alertLevel = alertLevel,
                        startedAtMillis = startedMs,
                        endedAtMillis = endedMs,
                        sourceChannel = source,
                        messageText = msgText,
                        publishedAtMillis = pubMs,
                        receivedAtMillis = recMs,
                        latencyMs = latMs,
                        manualOverride = manual,
                        updatedByName = author
                    )
                }
                val meta = CloudSyncMeta(
                    isFromCache = snapshot.metadata.isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    lastServerSyncMillis = if (!snapshot.metadata.isFromCache) System.currentTimeMillis() else 0L
                )
                map to meta
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeSharedAlerts cancelled: ${fs.message}")
                } else {
                    Log.w(TAG, "observeSharedAlerts failed: ${err.message}")
                }
            }
    }

    fun observeAlertConfig(): Flow<AirAlertSystemConfig?> {
        return db.collection("alert_config").document("global").snapshots()
            .map { snap ->
                val raw = snap.getString("configJson") ?: return@map null
                runCatching { json.decodeFromString<AirAlertSystemConfig>(raw) }.getOrNull()
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeAlertConfig cancelled: ${fs.message}")
                } else {
                    Log.w(TAG, "observeAlertConfig failed: ${err.message}")
                }
                emit(null)
            }
    }

    fun observeAlertHistory(): Flow<List<AlertHistoryEntry>> {
        return db.collection("alert_history").limit(200).snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
                    val key = doc.getString("regionKey") ?: return@mapNotNull null
                    val name = doc.getString("regionName").orEmpty().ifBlank { key }
                    val obId = doc.getString("oblastId") ?: return@mapNotNull null
                    val rId = doc.getString("raionId")?.takeIf { it.isNotBlank() }
                    val startedMs = (doc.get("startedAtMillis") as? Number)?.toLong() ?: 0L
                    val endedMs = (doc.get("endedAtMillis") as? Number)?.toLong()
                    val durMs = (doc.get("durationMillis") as? Number)?.toLong() ?: 0L
                    val src = doc.getString("sourceChannel").orEmpty().ifBlank { "telegram" }
                    val msg = doc.getString("messageText").orEmpty()
                    val manual = doc.getBoolean("manualOverride") ?: false
                    AlertHistoryEntry(
                        id = id,
                        regionKey = key,
                        regionName = name,
                        oblastId = obId,
                        raionId = rId,
                        startedAtMillis = startedMs,
                        endedAtMillis = endedMs,
                        durationMillis = durMs,
                        sourceChannel = src,
                        messageText = msg,
                        manualOverride = manual
                    )
                }.sortedByDescending { it.startedAtMillis }
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeAlertHistory cancelled: ${fs.message}")
                } else {
                    Log.w(TAG, "observeAlertHistory failed: ${err.message}")
                }
            }
    }

    suspend fun upsertAlert(
        record: ActiveRegionAlertRecord,
        uid: String
    ): Result<Unit> {
        val safeId = record.regionKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "region" }
        val payload = hashMapOf<String, Any?>(
            "regionKey" to safeId,
            "regionKind" to record.regionKind.name,
            "regionName" to record.regionName.take(100),
            "oblastId" to record.oblastId.take(64),
            "raionId" to record.raionId?.take(64),
            "active" to record.active,
            "alertLevel" to record.alertLevel.name,
            "startedAtMillis" to record.startedAtMillis.coerceAtLeast(0L),
            "endedAtMillis" to record.endedAtMillis?.coerceAtLeast(0L),
            "sourceChannel" to record.sourceChannel.take(64).ifBlank { "telegram" },
            "messageText" to record.messageText.take(500),
            "publishedAtMillis" to record.publishedAtMillis.coerceAtLeast(0L),
            "receivedAtMillis" to record.receivedAtMillis.coerceAtLeast(0L),
            "latencyMs" to record.latencyMs.coerceIn(0L, 86_400_000L),
            "manualOverride" to record.manualOverride,
            "updatedByName" to record.updatedByName.take(60),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        return safeWrite(OperationType.WRITE, "alerts/$safeId", uid) {
            db.collection("alerts").document(safeId).set(payload).await()
        }
    }

    suspend fun saveAlertConfig(
        config: AirAlertSystemConfig,
        uid: String,
        authorName: String
    ): Result<Unit> {
        val safeHex = config.fillColorHex.takeIf { it.matches(Regex("^#[0-9A-Fa-f]{6}$")) } ?: "#E11D48"
        val normalized = config.copy(fillColorHex = safeHex)
        val payload = hashMapOf<String, Any>(
            "configJson" to json.encodeToString(normalized).take(39_500),
            "fillColorHex" to safeHex,
            "fillOpacity" to normalized.fillOpacity.coerceIn(0.05f, 0.75f).toDouble(),
            "staleThresholdSeconds" to normalized.staleThresholdSeconds.coerceIn(30, 3600),
            "overdueAlertMinutes" to normalized.overdueAlertMinutes.coerceIn(15, 1440),
            "dedupWindowSeconds" to normalized.dedupWindowSeconds.coerceIn(10, 600),
            "revision" to normalized.revision.coerceAtLeast(1),
            "updatedByUid" to uid,
            "updatedByName" to authorName.take(60),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return safeWrite(OperationType.WRITE, "alert_config/global", uid) {
            db.collection("alert_config").document("global").set(payload).await()
        }
    }

    suspend fun appendAlertHistory(
        entry: AlertHistoryEntry,
        uid: String
    ): Result<Unit> {
        val safeId = entry.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "h_${System.currentTimeMillis()}" }
        val payload = hashMapOf<String, Any?>(
            "id" to safeId,
            "regionKey" to entry.regionKey.take(128),
            "regionName" to entry.regionName.take(100),
            "oblastId" to entry.oblastId.take(64),
            "raionId" to entry.raionId?.take(64),
            "startedAtMillis" to entry.startedAtMillis.coerceAtLeast(0L),
            "endedAtMillis" to entry.endedAtMillis?.coerceAtLeast(0L),
            "durationMillis" to entry.durationMillis.coerceAtLeast(0L),
            "sourceChannel" to entry.sourceChannel.take(64).ifBlank { "telegram" },
            "messageText" to entry.messageText.take(500),
            "manualOverride" to entry.manualOverride,
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        return safeWrite(OperationType.WRITE, "alert_history/$safeId", uid) {
            db.collection("alert_history").document(safeId).set(payload).await()
        }
    }
}
