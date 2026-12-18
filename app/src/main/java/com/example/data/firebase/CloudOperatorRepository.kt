package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.ManagedUserRole
import com.example.data.model.OperatorPresenceInfo
import com.example.data.model.PresenceLogEntry
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import com.example.data.geo.LatLon
import com.example.data.model.MotionCue
import com.example.data.model.RadarTarget
import com.example.data.model.TargetSourceKind
import com.example.data.model.ThreatType
import java.util.UUID

enum class UserRoleKind(val level: Int, val labelUk: String) {
    USER(0, "Глядач"),
    OPERATOR(1, "Оператор"),
    ADMIN(2, "Адмін"),
    MAIN_ADMIN(3, "Головний адмін («узшник»)")
}

data class PresenceSyncMeta(
    val isFromCache: Boolean = true,
    val hasPendingWrites: Boolean = false,
    val lastServerSyncMillis: Long = 0L
)

class CloudOperatorRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        private const val TAG = "CloudOperatorRepo"
        const val OFFLINE_THRESHOLD_MS = 45_000L

        fun parseRoleKind(raw: String?): UserRoleKind = when (raw?.trim()?.lowercase()) {
            "superadmin", "main_admin" -> UserRoleKind.MAIN_ADMIN
            "admin" -> UserRoleKind.ADMIN
            "operator" -> UserRoleKind.OPERATOR
            else -> UserRoleKind.USER
        }

        fun isPresenceActive(op: OperatorPresenceInfo, nowMillis: Long): Boolean {
            return op.online && op.lastSeenMillis > 0L && (nowMillis - op.lastSeenMillis) <= OFFLINE_THRESHOLD_MS
        }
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
        logFirestoreIssue(fsEx, operationType, path, uid)
        Result.failure(fsEx)
    } catch (e: Exception) {
        val fsEx = e.unwrapFirestoreException() ?: e
        logFirestoreIssue(fsEx, operationType, path, uid)
        Result.failure(fsEx)
    }

    private fun logFirestoreIssue(
        error: Exception,
        operationType: OperationType,
        path: String?,
        uid: String?
    ) {
        try {
            handleFirestoreError(error, operationType, path, uid)
        } catch (_: Exception) {
            // Structured error already logged inside handleFirestoreError
        }
    }

    fun observeMyRole(
        uid: String,
        isSuperadminClaim: Boolean
    ): Flow<UserRoleKind> {
        val docRef = db.collection("roles").document(uid)
        val fallbackRole = if (isSuperadminClaim) UserRoleKind.MAIN_ADMIN else UserRoleKind.USER
        return docRef.snapshots()
            .map { snap ->
                if (isSuperadminClaim) {
                    UserRoleKind.MAIN_ADMIN
                } else {
                    parseRoleKind(snap.getString("role"))
                }
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeMyRole cancelled with Firestore error: ${fs.message}")
                } else {
                    Log.w(TAG, "observeMyRole failed: ${err.message}")
                }
                emit(fallbackRole)
            }
    }

    fun observeSharedTargets(): Flow<Pair<List<RadarTarget>, PresenceSyncMeta>> {
        val query = db.collection("targets").limit(200)
        return query.snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
                    val lat = (doc.get("lat") as? Number)?.toDouble() ?: return@mapNotNull null
                    val lng = (doc.get("lng") as? Number)?.toDouble() ?: return@mapNotNull null
                    if (lat !in 43.0..54.0 || lng !in 21.0..42.0) return@mapNotNull null
                    val typeName = doc.getString("type") ?: return@mapNotNull null
                    val threatType = ThreatType.entries.firstOrNull { it.name == typeName } ?: ThreatType.UAV
                    val operatorName = doc.getString("operatorName").orEmpty().ifBlank { "Оператор" }
                    val locationLabel = doc.getString("locationLabel").orEmpty().ifBlank {
                        "%.3f, %.3f".format(lat, lng)
                    }
                    val destLabel = doc.getString("destinationLabel")?.takeIf { it.isNotBlank() }
                    val headingDeg = (doc.get("headingDegrees") as? Number)?.toFloat()
                    val altMeters = (doc.get("altitudeMeters") as? Number)?.toInt()
                    val speedKmh = (doc.get("speedKmh") as? Number)?.toInt() ?: threatType.estimatedSpeedKmh
                    val quantity = ((doc.get("quantity") as? Number)?.toInt() ?: 1).coerceIn(1, 99)
                    val notes = doc.getString("notes").orEmpty()
                    val isDowned = doc.getBoolean("isDowned") ?: false
                    val isFalling = doc.getBoolean("isFalling") ?: false
                    val expiresAtMillis = (doc.get("expiresAtMillis") as? Number)?.toLong()?.takeIf { it > 0L }
                    val createdMs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDate()?.time ?: System.currentTimeMillis()
                    val updatedMs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDate()?.time ?: createdMs
                    val coord = LatLon(lat, lng)
                    RadarTarget(
                        id = id,
                        threatType = threatType,
                        quantity = quantity,
                        coordinate = coord,
                        oblastId = null,
                        raionId = null,
                        cityId = doc.getString("cityId")?.takeIf { it.isNotBlank() },
                        targetCityId = doc.getString("destinationCityId")?.takeIf { it.isNotBlank() },
                        locationLabel = locationLabel,
                        destinationLabel = destLabel,
                        headingDegrees = headingDeg,
                        headingLabel = destLabel?.let { "→ $it" },
                        waypoints = listOf(coord),
                        waypointLabels = listOf(locationLabel),
                        waypointTimestampsMillis = listOf(updatedMs),
                        firstSeenMillis = createdMs,
                        lastSeenMillis = updatedMs,
                        confidence = 1.0f,
                        corroboratingChannels = listOf("Оператор: $operatorName"),
                        latestSummary = notes.ifBlank { "${threatType.labelRu}: $locationLabel" },
                        isDowned = isDowned,
                        downedAtMillis = if (isDowned) updatedMs else null,
                        calculatedSpeedKmh = speedKmh,
                        sourceKind = TargetSourceKind.OPERATOR_HUMAN,
                        altitudeMeters = altMeters,
                        isFalling = isFalling,
                        fallingAtMillis = if (isFalling) updatedMs else null,
                        motionCue = if (isFalling) MotionCue.FALLING else MotionCue.STATIC,
                        editedByOperatorAtMillis = updatedMs,
                        editedByOperatorName = operatorName,
                        expiresAtMillis = expiresAtMillis
                    )
                }
                val isFromCache = snapshot.metadata.isFromCache
                list to PresenceSyncMeta(
                    isFromCache = isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    lastServerSyncMillis = if (!isFromCache) System.currentTimeMillis() else 0L
                )
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeSharedTargets error: ${fs.message}")
                } else {
                    Log.w(TAG, "observeSharedTargets failed: ${err.message}")
                }
                emit(emptyList<RadarTarget>() to PresenceSyncMeta(isFromCache = true))
            }
    }

    suspend fun upsertSharedTarget(
        target: RadarTarget,
        operatorUid: String,
        operatorName: String,
        notes: String = ""
    ): Result<Unit> {
        val cleanId = target.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty target id"))
        val cleanUid = operatorUid.trim()
        if (cleanUid.isEmpty()) return Result.failure(IllegalArgumentException("Sign in required"))
        return safeWrite(OperationType.WRITE, "targets/$cleanId", cleanUid) {
            val docRef = db.collection("targets").document(cleanId)
            val existing = runCatching { docRef.get().await() }.getOrNull()
            val createdAtValue: Any = existing?.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "id" to cleanId,
                "type" to target.threatType.name,
                "lat" to target.coordinate.lat.coerceIn(43.0, 54.0),
                "lng" to target.coordinate.lon.coerceIn(21.0, 42.0),
                "source" to "operator",
                "operatorId" to cleanUid,
                "operatorName" to operatorName.trim().ifBlank { "Оператор" }.take(60),
                "locationLabel" to target.locationLabel.trim().take(80),
                "quantity" to target.quantity.coerceIn(1, 99),
                "speedKmh" to target.calculatedSpeedKmh.coerceIn(0, 12000),
                "isDowned" to target.isDowned,
                "isFalling" to target.isFalling,
                "createdAt" to createdAtValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            target.cityId?.takeIf { it.isNotBlank() }?.let { payload["cityId"] = it.take(64) }
            target.targetCityId?.takeIf { it.isNotBlank() }?.let { payload["destinationCityId"] = it.take(64) }
            target.destinationLabel?.takeIf { it.isNotBlank() }?.let { payload["destinationLabel"] = it.take(80) }
            target.headingDegrees?.let { h ->
                val norm = ((h.toDouble() % 360.0) + 360.0) % 360.0
                payload["headingDegrees"] = norm
            }
            target.altitudeMeters?.let { payload["altitudeMeters"] = it.coerceIn(0, 30000) }
            notes.trim().ifBlank { target.latestSummary.trim() }.take(240).takeIf { it.isNotBlank() }?.let {
                payload["notes"] = it
            }
            target.expiresAtMillis?.takeIf { it > 0L }?.let { payload["expiresAtMillis"] = it }
            docRef.set(payload).await()
            Unit
        }
    }

    suspend fun deleteSharedTarget(targetId: String, operatorUid: String): Result<Unit> {
        val cleanId = targetId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty target id"))
        return safeWrite(OperationType.DELETE, "targets/$cleanId", operatorUid) {
            db.collection("targets").document(cleanId).delete().await()
            Unit
        }
    }

    suspend fun setPresenceOnline(
        uid: String,
        name: String,
        role: UserRoleKind,
        activeScreen: String,
        isNewSession: Boolean,
        connectedAtMillis: Long
    ): Result<Long> {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return Result.failure(IllegalArgumentException("Empty uid"))
        val cleanName = name.trim().ifBlank { "Користувач" }.take(60)
        val cleanScreen = activeScreen.trim().ifBlank { "radar" }.take(40)
        val nowMs = System.currentTimeMillis()
        val connMs = if (connectedAtMillis > 0L) connectedAtMillis else nowMs

        return safeWrite(OperationType.WRITE, "presence/$cleanUid", cleanUid) {
            val presencePayload = mapOf(
                "uid" to cleanUid,
                "online" to true,
                "name" to cleanName,
                "role" to role.name,
                "activeScreen" to cleanScreen,
                "connectedAtMillis" to connMs,
                "connectedAt" to FieldValue.serverTimestamp(),
                "lastSeenMillis" to nowMs,
                "lastSeen" to FieldValue.serverTimestamp()
            )
            db.collection("presence").document(cleanUid).set(presencePayload).await()

            runCatching {
                db.collection("visitor_presence").document(cleanUid).set(
                    mapOf(
                        "uid" to cleanUid,
                        "lastSeenMillis" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (isNewSession) {
                val entryId = "log_${cleanUid}_${nowMs}_${UUID.randomUUID().toString().take(6)}"
                db.collection("presenceLog").document(entryId).set(
                    mapOf(
                        "uid" to cleanUid,
                        "name" to cleanName,
                        "role" to role.name,
                        "event" to "ONLINE",
                        "screen" to cleanScreen,
                        "timestampMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            nowMs
        }
    }

    suspend fun heartbeatPresence(
        uid: String,
        name: String,
        role: UserRoleKind,
        activeScreen: String,
        connectedAtMillis: Long
    ): Result<Long> {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return Result.failure(IllegalArgumentException("Empty uid"))
        val cleanName = name.trim().ifBlank { "Користувач" }.take(60)
        val cleanScreen = activeScreen.trim().ifBlank { "radar" }.take(40)
        val nowMs = System.currentTimeMillis()
        val connMs = if (connectedAtMillis > 0L) connectedAtMillis else nowMs

        return safeWrite(OperationType.UPDATE, "presence/$cleanUid", cleanUid) {
            val docRef = db.collection("presence").document(cleanUid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existingConn = snap.getTimestamp("connectedAt") ?: FieldValue.serverTimestamp()
                val existingConnMs = (snap.get("connectedAtMillis") as? Number)?.toLong() ?: connMs
                docRef.set(
                    mapOf(
                        "uid" to cleanUid,
                        "online" to true,
                        "name" to cleanName,
                        "role" to role.name,
                        "activeScreen" to cleanScreen,
                        "connectedAtMillis" to existingConnMs,
                        "connectedAt" to existingConn,
                        "lastSeenMillis" to nowMs,
                        "lastSeen" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "uid" to cleanUid,
                        "online" to true,
                        "name" to cleanName,
                        "role" to role.name,
                        "activeScreen" to cleanScreen,
                        "connectedAtMillis" to connMs,
                        "connectedAt" to FieldValue.serverTimestamp(),
                        "lastSeenMillis" to nowMs,
                        "lastSeen" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            runCatching {
                db.collection("visitor_presence").document(cleanUid).set(
                    mapOf(
                        "uid" to cleanUid,
                        "lastSeenMillis" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            nowMs
        }
    }

    suspend fun setPresenceOffline(
        uid: String,
        name: String,
        role: UserRoleKind,
        activeScreen: String,
        connectedAtMillis: Long
    ): Result<Unit> = withContext(NonCancellable) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return@withContext Result.success(Unit)
        val cleanName = name.trim().ifBlank { "Користувач" }.take(60)
        val cleanScreen = activeScreen.trim().ifBlank { "radar" }.take(40)
        val nowMs = System.currentTimeMillis()
        val connMs = if (connectedAtMillis > 0L) connectedAtMillis else nowMs

        safeWrite(OperationType.UPDATE, "presence/$cleanUid", cleanUid) {
            val docRef = db.collection("presence").document(cleanUid)
            val existing = runCatching { docRef.get().await() }.getOrNull()
            val existingConn = existing?.getTimestamp("connectedAt") ?: FieldValue.serverTimestamp()
            val existingConnMs = (existing?.get("connectedAtMillis") as? Number)?.toLong() ?: connMs
            docRef.set(
                mapOf(
                    "uid" to cleanUid,
                    "online" to false,
                    "name" to cleanName,
                    "role" to role.name,
                    "activeScreen" to cleanScreen,
                    "connectedAtMillis" to existingConnMs,
                    "connectedAt" to existingConn,
                    "lastSeenMillis" to nowMs,
                    "lastSeen" to FieldValue.serverTimestamp()
                )
            ).await()

            val entryId = "log_off_${cleanUid}_${nowMs}_${UUID.randomUUID().toString().take(6)}"
            runCatching {
                db.collection("presenceLog").document(entryId).set(
                    mapOf(
                        "uid" to cleanUid,
                        "name" to cleanName,
                        "role" to role.name,
                        "event" to "OFFLINE",
                        "screen" to cleanScreen,
                        "timestampMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Unit
        }
    }

    fun observeAllPresence(): Flow<Pair<List<OperatorPresenceInfo>, PresenceSyncMeta>> {
        val query = db.collection("presence")
            .orderBy("lastSeenMillis", Query.Direction.DESCENDING)
            .limit(100)
        return query.snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    val uid = doc.getString("uid") ?: doc.id
                    val displayName = doc.getString("name")?.takeIf { it.isNotBlank() } ?: "Користувач"
                    val role = doc.getString("role") ?: "USER"
                    val online = doc.getBoolean("online") ?: false
                    val lastSeenMillis = (doc.get("lastSeenMillis") as? Number)?.toLong()
                        ?: doc.getTimestamp("lastSeen", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.toDate()?.time
                        ?: 0L
                    val connectedAtMillis = (doc.get("connectedAtMillis") as? Number)?.toLong()
                        ?: doc.getTimestamp("connectedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.toDate()?.time
                        ?: lastSeenMillis
                    val activeScreen = doc.getString("activeScreen").orEmpty()
                    OperatorPresenceInfo(
                        uid = uid,
                        displayName = displayName,
                        role = role,
                        online = online,
                        connectedAtMillis = connectedAtMillis,
                        lastSeenMillis = lastSeenMillis,
                        activeScreen = activeScreen
                    )
                }
                val isFromCache = snapshot.metadata.isFromCache
                val meta = PresenceSyncMeta(
                    isFromCache = isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    lastServerSyncMillis = if (!isFromCache) System.currentTimeMillis() else 0L
                )
                list to meta
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeAllPresence error: ${fs.message}")
                } else {
                    Log.w(TAG, "observeAllPresence failed: ${err.message}")
                }
                emit(emptyList<OperatorPresenceInfo>() to PresenceSyncMeta(isFromCache = true))
            }
    }

    fun observePresenceLog(): Flow<List<PresenceLogEntry>> {
        val query = db.collection("presenceLog")
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .limit(100)
        return query.snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val uid = doc.getString("uid") ?: return@mapNotNull null
                    val name = doc.getString("name") ?: "Користувач"
                    val role = doc.getString("role") ?: "USER"
                    val event = doc.getString("event") ?: "ONLINE"
                    val screen = doc.getString("screen").orEmpty()
                    val ts = (doc.get("timestampMillis") as? Number)?.toLong()
                        ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.toDate()?.time
                        ?: 0L
                    PresenceLogEntry(
                        id = doc.id,
                        uid = uid,
                        name = name,
                        role = role,
                        event = event,
                        screen = screen,
                        timestampMillis = ts
                    )
                }
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observePresenceLog error: ${fs.message}")
                } else {
                    Log.w(TAG, "observePresenceLog failed: ${err.message}")
                }
                emit(emptyList())
            }
    }

    fun observeManagedRoles(): Flow<List<ManagedUserRole>> {
        val query = db.collection("roles").limit(100)
        return query.snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val uid = doc.getString("uid") ?: doc.id
                    ManagedUserRole(
                        uid = uid,
                        email = doc.getString("email").orEmpty(),
                        displayName = doc.getString("displayName").orEmpty(),
                        role = doc.getString("role") ?: "USER",
                        updatedAtMillis = (doc.get("updatedAtMillis") as? Number)?.toLong() ?: 0L,
                        updatedByUid = doc.getString("updatedByUid").orEmpty()
                    )
                }.sortedByDescending { it.updatedAtMillis }
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeManagedRoles error: ${fs.message}")
                } else {
                    Log.w(TAG, "observeManagedRoles failed: ${err.message}")
                }
                emit(emptyList())
            }
    }

    suspend fun assignUserRole(
        targetUid: String,
        targetRole: UserRoleKind,
        actorUid: String,
        existingEmail: String = "",
        existingDisplayName: String = ""
    ): Result<Unit> = Result.failure(
        IllegalStateException("Ролі змінюються лише в консолі Firebase (/roles/$targetUid) або через Admin SDK")
    )

    fun observeOnlineVisitorsCount(): Flow<Int> {
        val cutoffMs = System.currentTimeMillis() - 180_000L
        val query = db.collection("visitor_presence")
            .whereGreaterThanOrEqualTo("lastSeenMillis", cutoffMs)
            .limit(250)
        return query.snapshots()
            .map { snapshot ->
                val threshold = System.currentTimeMillis() - 120_000L
                snapshot.documents.count { doc ->
                    val seen = (doc.get("lastSeenMillis") as? Number)?.toLong() ?: 0L
                    seen >= threshold
                }.coerceAtLeast(1)
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeOnlineVisitorsCount error: ${fs.message}")
                } else {
                    Log.w(TAG, "observeOnlineVisitorsCount failed: ${err.message}")
                }
                emit(1)
            }
    }
}
