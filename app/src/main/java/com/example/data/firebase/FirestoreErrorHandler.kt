package com.example.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
data class ProviderInfoDto(
    val providerId: String,
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null
)

@Serializable
data class AuthInfoDto(
    val userId: String? = null,
    val email: String? = null,
    val emailVerified: Boolean? = null,
    val isAnonymous: Boolean? = null,
    val tenantId: String? = null,
    val providerInfo: List<ProviderInfoDto> = emptyList()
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
    path: String?
): Nothing {
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
    val errInfo = FirestoreErrorInfo(
        error = error.message ?: error.toString(),
        operationType = operationType.name.lowercase(),
        path = path,
        authInfo = AuthInfoDto(
            userId = user?.uid,
            email = user?.email,
            emailVerified = user?.isEmailVerified,
            isAnonymous = user?.isAnonymous,
            tenantId = user?.tenantId,
            providerInfo = user?.providerData?.map { p ->
                ProviderInfoDto(
                    providerId = p.providerId,
                    displayName = p.displayName,
                    email = p.email,
                    photoUrl = p.photoUrl?.toString()
                )
            } ?: emptyList()
        )
    )
    Log.e("FirestoreError", Json.encodeToString(errInfo))
    throw error
}
