package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PendingSharedTarget
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
    )

    private fun messagesCollection(roomId: String) =
        db.collection("chat_rooms").document(roomId).collection("messages")

    fun observeMessages(roomId: String): Flow<List<ChatMessage>> {
        val validRoom = ChatRoom.fromId(roomId)?.id ?: ChatRoom.GENERAL.id
        val path = "chat_rooms/$validRoom/messages"
        return messagesCollection(validRoom)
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

    suspend fun sendMessage(
        roomId: String,
        rawText: String,
        attachment: PendingSharedTarget? = null
    ): Result<Unit> {
        val validRoom = ChatRoom.fromId(roomId)?.id
            ?: return Result.failure(IllegalArgumentException("Невідома кімната чату"))
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Потрібна авторизація через Google"))

        val cleanText = rawText.trim().take(600)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Повідомлення не може бути порожнім"))
        }

        val senderName = user.displayName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(60)
            ?: user.email?.substringBefore('@')?.take(60)?.takeIf { it.isNotEmpty() }
            ?: "Спостерігач ABK"

        val docRef = messagesCollection(validRoom).document()
        val path = docRef.path

        val validAttachment = attachment?.takeIf {
            it.coordinate.lat in 43.0..54.0 && it.coordinate.lon in 21.0..42.0
        }

        val payload = buildMap<String, Any?> {
            put("senderId", user.uid)
            put("senderName", senderName)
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
                handleFirestoreError(e, OperationType.CREATE, path)
            } catch (logged: Exception) {
                Result.failure(logged)
            }
        }
    }

    suspend fun deleteMessage(roomId: String, messageId: String): Result<Unit> {
        val validRoom = ChatRoom.fromId(roomId)?.id
            ?: return Result.failure(IllegalArgumentException("Невідома кімната"))
        if (auth.currentUser == null) {
            return Result.failure(IllegalStateException("Потрібна авторизація"))
        }
        if (!messageId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            return Result.failure(IllegalArgumentException("Некоректний ідентифікатор повідомлення"))
        }
        val docRef = messagesCollection(validRoom).document(messageId)
        return try {
            docRef.delete().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            try {
                handleFirestoreError(e, OperationType.DELETE, docRef.path)
            } catch (logged: Exception) {
                Result.failure(logged)
            }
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
