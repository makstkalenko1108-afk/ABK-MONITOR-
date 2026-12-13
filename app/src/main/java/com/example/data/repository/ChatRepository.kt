package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PendingSharedTarget
import com.example.ui.auth.isFirebaseConfigured
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ChatRepository private constructor(
    private val db: FirebaseFirestore?,
    private val restClient: FirestoreRestChatClient?
) {
    val isUsingRestFallback: Boolean
        get() = db == null && restClient != null

    private val restRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 2)

    constructor(db: FirebaseFirestore) : this(db = db, restClient = null)

    constructor(context: Context) : this(
        db = resolveFirestoreOrNull(context),
        restClient = resolveRestClient(context)
    )

    private fun messagesCollection(dbInstance: FirebaseFirestore, roomId: String) =
        dbInstance.collection("chat_rooms").document(roomId).collection("messages")

    fun observeMessages(roomId: String): Flow<List<ChatMessage>> {
        val validRoom = ChatRoom.fromId(roomId)?.id ?: ChatRoom.GENERAL.id
        val firestore = db
        if (firestore != null) {
            val path = "chat_rooms/$validRoom/messages"
            return messagesCollection(firestore, validRoom)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            ChatMessage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { e ->
                    val firestoreError = generateSequence(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && e is CancellationException) throw e
                    if (firestoreError != null) {
                        handleFirestoreError(firestoreError, OperationType.LIST, path)
                    }
                    throw e
                }
        }

        val rest = restClient
            ?: return flow { throw IllegalStateException("Клієнт чату не ініціалізовано") }

        return flow {
            var lastSuccessful: List<ChatMessage>? = null
            while (currentCoroutineContext().isActive) {
                try {
                    val messages = rest.fetchMessages(validRoom)
                    lastSuccessful = messages
                    emit(messages)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Surface initial connection error; keep already-loaded stream resilient on transient poll hiccups
                    if (lastSuccessful == null) throw e
                }
                withTimeoutOrNull(3_500L) {
                    restRefreshSignal.first()
                }
            }
        }
    }

    suspend fun sendMessage(
        roomId: String,
        senderId: String,
        senderName: String,
        rawText: String,
        attachment: PendingSharedTarget? = null
    ): Result<Unit> {
        val validRoom = ChatRoom.fromId(roomId)?.id
            ?: return Result.failure(IllegalArgumentException("Невідома кімната чату"))

        val cleanSenderId = senderId.trim().take(64)
        if (!cleanSenderId.matches(Regex("^[a-zA-Z0-9_\\-]{4,64}$"))) {
            return Result.failure(IllegalArgumentException("Некоректний ідентифікатор пристрою"))
        }

        val cleanSenderName = senderName
            .trim()
            .replace(Regex("\\s+"), " ")
            .take(60)
            .ifBlank { "Спостерігач" }

        val cleanText = rawText.trim().take(600)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Повідомлення не може бути порожнім"))
        }

        val validAttachment = attachment?.takeIf {
            it.coordinate.lat in 43.0..54.0 && it.coordinate.lon in 21.0..42.0
        }

        val firestore = db
        if (firestore != null) {
            val docRef = messagesCollection(firestore, validRoom).document()
            val path = docRef.path
            val payload = buildMap<String, Any?> {
                put("senderId", cleanSenderId)
                put("senderName", cleanSenderName)
                put("roomId", validRoom)
                put("text", cleanText)
                if (validAttachment != null) {
                    val safeLabel = validAttachment.label.trim().take(100).ifBlank { "Ціль на мапі" }
                    put("attachedTargetLabel", safeLabel)
                    put("attachedThreatType", validAttachment.threatType.name)
                    put("attachedLat", validAttachment.coordinate.lat)
                    put("attachedLon", validAttachment.coordinate.lon)
                }
                put("createdAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }

            return try {
                docRef.set(payload).awaitResult()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                try {
                    handleFirestoreError(e, OperationType.CREATE, path, cleanSenderId)
                } catch (logged: Exception) {
                    Result.failure(logged)
                }
            }
        }

        val rest = restClient
            ?: return Result.failure(IllegalStateException("Сервер чату недоступний"))

        return try {
            rest.sendMessage(
                roomId = validRoom,
                senderId = cleanSenderId,
                senderName = cleanSenderName,
                text = cleanText,
                attachment = validAttachment
            )
            restRefreshSignal.tryEmit(Unit)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private fun resolveFirestoreOrNull(context: Context): FirebaseFirestore? {
            val appCtx = context.applicationContext ?: context
            if (!isFirebaseConfigured(appCtx)) return null
            return runCatching {
                FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
            }.getOrNull()
        }

        private fun resolveRestClient(context: Context): FirestoreRestChatClient {
            val appCtx = context.applicationContext ?: context
            val projectId = runCatching {
                FirebaseApp.getInstance().options.projectId
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: appCtx.getString(R.string.abk_chat_project_id)
            val databaseId = appCtx.getString(R.string.firestore_database_id)
            return FirestoreRestChatClient(projectId = projectId, databaseId = databaseId)
        }
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { ex ->
        if (cont.isActive) cont.resumeWithException(ex)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
