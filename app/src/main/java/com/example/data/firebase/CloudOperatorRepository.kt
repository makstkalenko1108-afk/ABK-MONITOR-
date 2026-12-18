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
        private const val BOOTSTRAP_ADMIN_EMAIL = "makstkalenko1108@gmail.com"
        const val OFFLINE_THRESHOLD_MS = 45_000L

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

    suspend fun ensureBootstrappedMainAdminRole(
        uid: String,
        isSuperadminClaim: Boolean,
        email: String?,
        emailVerified: Boolean,
        displayName: String?
    ): Result<Unit> = safeWrite(OperationType.WRITE, "roles/$uid", uid) {
        val isBootstrapOwner = isSuperadminClaim ||
            (emailVerified && email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true))
        if (!isBootstrapOwner) return@safeWrite
        val docRef = db.collection("roles").document(uid)
        val snap = docRef.get().await()
        val currentRole = snap.getString("role")
        if (!snap.exists() || currentRole != UserRoleKind.MAIN_ADMIN.name) {
            val payload = mapOf(
                "uid" to uid,
                "email" to email?.take(120),
                "displayName" to (displayName?.take(60) ?: "узшник"),
                "role" to UserRoleKind.MAIN_ADMIN.name,
                "protectedMainAdmin" to true,
                "updatedByUid" to uid,
                "updatedAtMillis" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
        }
    }

    fun observeMyRole(
        uid: String,
        isSuperadminClaim: Boolean,
        email: String?,
        emailVerified: Boolean
    ): Flow<UserRoleKind> {
        val docRef = db.collection("roles").document(uid)
        val fallbackRole = if (
            isSuperadminClaim ||
            (emailVerified && email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true))
        ) {
            UserRoleKind.MAIN_ADMIN
        } else {
            UserRoleKind.USER
        }
        return docRef.snapshots()
            .map { snap ->
                val rawRole = snap.getString("role")
                val parsed = rawRole?.let { r -> runCatching { UserRoleKind.valueOf(r) }.getOrNull() }
                    ?: fallbackRole
                if (isSuperadminClaim) UserRoleKind.MAIN_ADMIN else parsed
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
    ): Result<Unit> {
        if (targetRole == UserRoleKind.MAIN_ADMIN) {
            return Result.failure(IllegalArgumentException("Неможливо призначити MAIN_ADMIN"))
        }
        val cleanUid = targetUid.trim()
        if (cleanUid.isEmpty()) {
            return Result.failure(IllegalArgumentException("Некоректний UID"))
        }
        return safeWrite(OperationType.UPDATE, "roles/$cleanUid", actorUid) {
            val payload = mapOf(
                "uid" to cleanUid,
                "email" to existingEmail.takeIf { it.isNotBlank() }?.take(120),
                "displayName" to existingDisplayName.takeIf { it.isNotBlank() }?.take(60),
                "role" to targetRole.name,
                "protectedMainAdmin" to false,
                "updatedByUid" to actorUid,
                "updatedAtMillis" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("roles").document(cleanUid).set(payload).await()
            Unit
        }
    }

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
