package com.example.ui.auth

import android.content.Context
import com.google.firebase.FirebaseApp
import java.util.UUID

private const val PREFS_NAME = "abk_chat_identity"
private const val KEY_SENDER_ID = "device_sender_id"

fun isFirebaseConfigured(context: Context): Boolean = runCatching {
    val appCtx = context.applicationContext ?: context
    FirebaseApp.getApps(appCtx).isNotEmpty() || FirebaseApp.initializeApp(appCtx) != null
}.getOrDefault(false)

fun getOrCreateChatSenderId(context: Context): String {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val existing = prefs.getString(KEY_SENDER_ID, null)
        ?.takeIf { it.matches(Regex("^[a-zA-Z0-9_-]{4,64}$")) }
    if (existing != null) return existing
    val generated = "obs_" + UUID.randomUUID().toString().replace("-", "").take(12)
    prefs.edit().putString(KEY_SENDER_ID, generated).apply()
    return generated
}

fun isMainAdminNickSpoof(nickname: String, isMainAdmin: Boolean): Boolean {
    return !isMainAdmin && AdminIdentityGuard.isReservedMainAdminNickname(nickname)
}

fun resolveChatDisplayName(
    nickname: String,
    senderId: String,
    isMainAdmin: Boolean = false
): String {
    val clean = nickname.trim().replace(Regex("\\s+"), " ").take(40)
    if (clean.isNotEmpty() && !isMainAdminNickSpoof(clean, isMainAdmin)) {
        return clean
    }
    val suffix = senderId.takeLast(4).uppercase().ifBlank { "ABK" }
    return "Спостерігач-$suffix"
}
