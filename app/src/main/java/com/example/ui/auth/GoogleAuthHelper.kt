package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialOption
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val AUTH_TAG = "GoogleAuthHelper"

fun isFirebaseConfigured(context: Context): Boolean = runCatching {
    val appCtx = context.applicationContext ?: context
    FirebaseApp.getApps(appCtx).isNotEmpty() || FirebaseApp.initializeApp(appCtx) != null
}.getOrDefault(false)

fun resolveDefaultWebClientId(context: Context): String? =
    runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    trySend(currentUser)
    awaitClose { removeAuthStateListener(listener) }
}

sealed class GoogleSignInOutcome {
    data class Success(val user: FirebaseUser) : GoogleSignInOutcome()
    data object Cancelled : GoogleSignInOutcome()
    data class Failed(val messageUk: String) : GoogleSignInOutcome()
}

suspend fun attemptAutoSignIn(context: Context): Boolean {
    if (!isFirebaseConfigured(context)) return false
    val activity = context.findActivity() ?: return false
    val clientId = resolveDefaultWebClientId(context) ?: return false
    if (Firebase.auth.currentUser != null) return true
    return try {
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            Firebase.auth.signInWithCredential(firebaseCred).awaitAuthResult()
            true
        } else {
            false
        }
    } catch (_: NoCredentialException) {
        false
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.d(AUTH_TAG, "Silent sign-in skipped: ${e.message}")
        false
    }
}

suspend fun onGoogleSignInClicked(context: Context): GoogleSignInOutcome {
    if (!isFirebaseConfigured(context)) {
        return GoogleSignInOutcome.Failed(
            "Сервіс авторизації недоступний: відсутній google-services.json у цій збірці."
        )
    }
    val activity = context.findActivity()
        ?: return GoogleSignInOutcome.Failed(
            "Не вдалося відкрити вікно входу без активного екрану."
        )
    val clientId = resolveDefaultWebClientId(context)
        ?: return GoogleSignInOutcome.Failed(
            "У конфігурації збірки не знайдено Google Web Client ID (google-services.json)."
        )

    return try {
        val credentialManager = CredentialManager.create(context)
        val primaryOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        try {
            signInWithOption(activity, credentialManager, primaryOption)
        } catch (primaryErr: Exception) {
            when (primaryErr) {
                is NoCredentialException,
                is GetCredentialUnsupportedException,
                is GetCredentialProviderConfigurationException -> {
                    Log.w(AUTH_TAG, "Primary SignInWithGoogle failed (${primaryErr.javaClass.simpleName}), trying GetGoogleIdOption fallback")
                    val fallbackOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(clientId)
                        .setAutoSelectEnabled(false)
                        .build()
                    signInWithOption(activity, credentialManager, fallbackOption)
                }
                else -> throw primaryErr
            }
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
        GoogleSignInOutcome.Cancelled
    } catch (e: NoCredentialException) {
        Log.w(AUTH_TAG, "No Google credential found on device", e)
        GoogleSignInOutcome.Failed(
            "На пристрої не знайдено Google-акаунта. Додайте обліковий запис Google у налаштуваннях пристрою."
        )
    } catch (e: GetCredentialUnsupportedException) {
        Log.e(AUTH_TAG, "CredentialManager unsupported on device", e)
        GoogleSignInOutcome.Failed(
            "Вхід через Google не підтримується на цьому пристрої або застарілі Google Play Services."
        )
    } catch (e: GetCredentialProviderConfigurationException) {
        Log.e(AUTH_TAG, "Credential provider configuration error: ${e.message}", e)
        GoogleSignInOutcome.Failed(
            "Оновіть Google Play Services або перевірте підключення Google-акаунта на пристрої."
        )
    } catch (e: GetCredentialException) {
        Log.e(AUTH_TAG, "CredentialManager sign-in failed (${e.type}): ${e.message}", e)
        GoogleSignInOutcome.Failed(
            "Помилка входу через Google: ${e.localizedMessage ?: "перевірте обліковий запис та інтернет."}"
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Firebase sign-in failed", e)
        GoogleSignInOutcome.Failed(e.localizedMessage ?: "Помилка авторизації Firebase")
    }
}

private suspend fun signInWithOption(
    activity: Activity,
    credentialManager: CredentialManager,
    option: CredentialOption
): GoogleSignInOutcome {
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()
    val result = credentialManager.getCredential(activity, request)
    val credential = result.credential

    return if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
        val authResult = Firebase.auth.signInWithCredential(firebaseCred).awaitAuthResult()
        val user = authResult.user
        if (user != null) {
            GoogleSignInOutcome.Success(user)
        } else {
            GoogleSignInOutcome.Failed("Не вдалося отримати профіль користувача")
        }
    } else {
        GoogleSignInOutcome.Failed("Непідтримуваний тип облікових даних Google")
    }
}

suspend fun signOutGoogle(context: Context) {
    withContext(NonCancellable) {
        try {
            val credentialManager = CredentialManager.create(context)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Failed to clear credential state", e)
        } finally {
            if (isFirebaseConfigured(context)) {
                Firebase.auth.signOut()
            }
        }
    }
}

private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitAuthResult(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { res ->
            if (cont.isActive) cont.resume(res)
        }
        addOnFailureListener { ex ->
            if (cont.isActive) cont.resumeWithException(ex)
        }
        addOnCanceledListener {
            cont.cancel()
        }
    }

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
