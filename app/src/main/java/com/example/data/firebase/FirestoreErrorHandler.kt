package com.example.data.firebase

import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

@Serializable
data class AuthInfoDto(
    val userId: String? = null
)

@Serializable
data class FirestoreErrorInfo(
    val error: String,
    val operationType: String,
    val path: String?,
    val authInfo: AuthInfoDto
)

fun handleFirestoreError(
    error: Exception,
    operationType: OperationType,
    path: String?,
    senderId: String? = null
): Nothing {
    val errInfo = FirestoreErrorInfo(
        error = error.message ?: error.toString(),
        operationType = operationType.name.lowercase(),
        path = path,
        authInfo = AuthInfoDto(userId = senderId)
    )
    Log.e("FirestoreError", Json.encodeToString(errInfo))
    throw error
}
