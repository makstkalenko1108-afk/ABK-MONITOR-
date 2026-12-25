package com.example.data.telegram

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

@Serializable
data class TelegramBotInfo(
    val id: Long,
    val username: String,
    val firstName: String
)

@Serializable
data class TelegramLinkedAccount(
    val chatId: Long,
    val username: String = "",
    val firstName: String = ""
) {
    val displayLabel: String
        get() = when {
            firstName.isNotBlank() && username.isNotBlank() -> "$firstName (@$username)"
            username.isNotBlank() -> "@$username"
            firstName.isNotBlank() -> firstName
            else -> "Chat #$chatId"
        }
}

@Serializable
data class TelegramSyncWatchlistEntry(
    val kind: String,
    val refId: String,
    val displayName: String
)

@Serializable
data class TelegramSyncBackupPayload(
    val version: Int = 1,
    val savedAtMillis: Long = System.currentTimeMillis(),
    val homeOblastId: String? = null,
    val homeRaionId: String? = null,
    val homeCityId: String? = null,
    val homeDisplayLabel: String = "",
    val customAlertRadiusKm: Int = 0,
    val refreshIntervalSeconds: Int = 3,
    val alertSoundSelectedRegionsOnly: Boolean = true,
    val notifyOnAllClear: Boolean = true,
    val chatNickname: String = "",
    val savedPlaces: List<com.example.data.model.SavedPlace> = emptyList(),
    val watchlist: List<TelegramSyncWatchlistEntry> = emptyList(),
    val channels: List<String> = emptyList()
)

data class TelegramBotSyncState(
    val hasToken: Boolean = false,
    val botUsername: String = "",
    val botFirstName: String = "",
    val pairingCode: String = "",
    val linkedAccount: TelegramLinkedAccount? = null,
    val pushAlertsEnabled: Boolean = true,
    val lastSyncMillis: Long = 0L,
    val lastSyncMessage: String? = null,
    val errorMessage: String? = null,
    val isBusy: Boolean = false
) {
    val isPaired: Boolean
        get() = hasToken && linkedAccount != null

    val deepLinkUrl: String?
        get() = TelegramBotSyncManager.buildTelegramDeepLink(botUsername, pairingCode)
}

/**
 * Real Telegram Bot API client for device-to-Telegram account pairing, settings backup/restore,
 * and instant air-raid alert push notifications.
 *
 * Security notes:
 * - No bot token is ever hardcoded; the user supplies their own @BotFather token.
 * - Token is stored only in private SharedPreferences (never logged or sent outside api.telegram.org).
 * - Only HTTPS requests to api.telegram.org are performed.
 */
class TelegramBotSyncManager private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val httpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private val _state = MutableStateFlow(loadStateFromPrefs())
    val state: StateFlow<TelegramBotSyncState> = _state.asStateFlow()

    @Volatile
    private var lastAlertPushKey: String? = null

    private fun getBuildConfigToken(): String {
        val raw = runCatching { com.example.BuildConfig.TELEGRAM_BOT_TOKEN }.getOrDefault("").trim()
        if (raw.contains("DEFAULT_VALUE") || raw.contains("YOUR_")) return ""
        return if (isValidBotTokenFormat(raw)) raw else ""
    }

    private fun loadStateFromPrefs(): TelegramBotSyncState {
        val token = prefs.getString(KEY_BOT_TOKEN, "").orEmpty().ifBlank { getBuildConfigToken() }
        val botUsername = prefs.getString(KEY_BOT_USERNAME, "").orEmpty()
        val botFirstName = prefs.getString(KEY_BOT_FIRST_NAME, "").orEmpty()
        val pairingCode = prefs.getString(KEY_PAIRING_CODE, "").orEmpty().ifBlank {
            if (token.isNotBlank() && isValidBotTokenFormat(token)) generatePairingCode() else ""
        }
        val chatId = prefs.getLong(KEY_CHAT_ID, 0L)
        val linked = if (chatId != 0L) {
            TelegramLinkedAccount(
                chatId = chatId,
                username = prefs.getString(KEY_CHAT_USERNAME, "").orEmpty(),
                firstName = prefs.getString(KEY_CHAT_FIRST_NAME, "").orEmpty()
            )
        } else null
        return TelegramBotSyncState(
            hasToken = token.isNotBlank() && isValidBotTokenFormat(token),
            botUsername = botUsername,
            botFirstName = botFirstName,
            pairingCode = pairingCode,
            linkedAccount = linked,
            pushAlertsEnabled = prefs.getBoolean(KEY_PUSH_ALERTS, true),
            lastSyncMillis = prefs.getLong(KEY_LAST_SYNC_MILLIS, 0L),
            lastSyncMessage = prefs.getString(KEY_LAST_SYNC_MESSAGE, null)
        )
    }

    private fun getToken(): String = prefs.getString(KEY_BOT_TOKEN, "").orEmpty().trim().ifBlank { getBuildConfigToken() }

    /**
     * Automatically resolves bot metadata (username & pairing code) when a token
     * is supplied via AI Studio Secrets (BuildConfig.TELEGRAM_BOT_TOKEN) and no manual
     * override is stored in SharedPreferences.
     */
    suspend fun autoInitializeFromBuildConfigIfNeeded() = withContext(Dispatchers.IO) {
        val manualToken = prefs.getString(KEY_BOT_TOKEN, "").orEmpty().trim()
        if (manualToken.isNotBlank()) return@withContext
        val envToken = getBuildConfigToken()
        if (envToken.isBlank()) return@withContext
        if (_state.value.botUsername.isNotBlank() && _state.value.pairingCode.isNotBlank()) return@withContext
        resolveAndSaveBotInfo(envToken, updateError = false)
    }

    private fun resolveAndSaveBotInfo(token: String, updateError: Boolean): Result<TelegramBotInfo> {
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/getMe")
            .get()
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 401 || resp.code == 404) {
                    throw IllegalStateException("Telegram відхилив токен. Перевірте його у @BotFather.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Помилка Telegram API (HTTP ${resp.code})")
                }
                parseBotInfoJson(body)
                    ?: throw IllegalStateException("Не вдалося прочитати дані бота з відповіді Telegram")
            }
        }.onSuccess { info ->
            val code = prefs.getString(KEY_PAIRING_CODE, "").orEmpty().ifBlank { generatePairingCode() }
            prefs.edit()
                .putString(KEY_BOT_USERNAME, info.username)
                .putString(KEY_BOT_FIRST_NAME, info.firstName)
                .putString(KEY_PAIRING_CODE, code)
                .apply()
            _state.value = _state.value.copy(
                hasToken = true,
                botUsername = info.username,
                botFirstName = info.firstName,
                pairingCode = code,
                errorMessage = null,
                lastSyncMessage = _state.value.lastSyncMessage
                    ?: "Бот @${info.username} готовий. Натисніть «Відкрити в Telegram» і Start."
            )
        }.onFailure { t ->
            if (updateError) {
                _state.value = _state.value.copy(
                    isBusy = false,
                    errorMessage = sanitizeTelegramError(t.message)
                )
            }
        }
    }

    suspend fun validateAndSaveToken(rawToken: String): Result<TelegramBotInfo> = withContext(Dispatchers.IO) {
        val clean = rawToken.trim()
        if (!isValidBotTokenFormat(clean)) {
            val err = "Невірний формат токена. Скопіюйте токен з @BotFather (формат 123456:ABC...)"
            _state.value = _state.value.copy(errorMessage = err, isBusy = false)
            return@withContext Result.failure(IllegalArgumentException(err))
        }

        _state.value = _state.value.copy(isBusy = true, errorMessage = null)
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$clean/getMe")
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 401 || resp.code == 404) {
                    throw IllegalStateException("Telegram відхилив токен. Перевірте його у @BotFather.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Помилка Telegram API (HTTP ${resp.code})")
                }
                parseBotInfoJson(body)
                    ?: throw IllegalStateException("Не вдалося прочитати дані бота з відповіді Telegram")
            }
        }.onSuccess { info ->
            val newCode = generatePairingCode()
            prefs.edit()
                .putString(KEY_BOT_TOKEN, clean)
                .putString(KEY_BOT_USERNAME, info.username)
                .putString(KEY_BOT_FIRST_NAME, info.firstName)
                .putString(KEY_PAIRING_CODE, newCode)
                .remove(KEY_CHAT_ID)
                .remove(KEY_CHAT_USERNAME)
                .remove(KEY_CHAT_FIRST_NAME)
                .apply()
            _state.value = TelegramBotSyncState(
                hasToken = true,
                botUsername = info.username,
                botFirstName = info.firstName,
                pairingCode = newCode,
                linkedAccount = null,
                pushAlertsEnabled = prefs.getBoolean(KEY_PUSH_ALERTS, true),
                lastSyncMessage = "Бот @${info.username} готовий. Натисніть «Відкрити в Telegram» і Start."
            )
        }.onFailure { t ->
            _state.value = _state.value.copy(
                isBusy = false,
                errorMessage = sanitizeTelegramError(t.message)
            )
        }
    }

    fun regeneratePairingCode(): String {
        val code = generatePairingCode()
        prefs.edit().putString(KEY_PAIRING_CODE, code).apply()
        _state.value = _state.value.copy(
            pairingCode = code,
            errorMessage = null,
            lastSyncMessage = "Новий код прив'язки: $code"
        )
        return code
    }

    suspend fun checkPairing(): Result<TelegramLinkedAccount?> = withContext(Dispatchers.IO) {
        val token = getToken()
        val expectedCode = _state.value.pairingCode.ifBlank { regeneratePairingCode() }
        if (!isValidBotTokenFormat(token)) {
            return@withContext Result.failure(IllegalStateException("Спочатку підключіть токен бота"))
        }

        _state.value = _state.value.copy(isBusy = true, errorMessage = null)
        if (_state.value.botUsername.isBlank()) {
            val infoRes = resolveAndSaveBotInfo(token, updateError = true)
            if (infoRes.isFailure) {
                return@withContext Result.failure(infoRes.exceptionOrNull() ?: IllegalStateException("Помилка Telegram API"))
            }
        }
        val url = "https://api.telegram.org/bot$token/getUpdates?limit=50"
        val req = Request.Builder().url(url).get().build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 409) {
                    throw IllegalStateException("У бота активний webhook. Видаліть його або створіть нового бота у @BotFather.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Не вдалося перевірити повідомлення (HTTP ${resp.code})")
                }
                findPairingMatch(body, expectedCode)
            }
        }.onSuccess { matched ->
            if (matched != null) {
                prefs.edit()
                    .putLong(KEY_CHAT_ID, matched.chatId)
                    .putString(KEY_CHAT_USERNAME, matched.username)
                    .putString(KEY_CHAT_FIRST_NAME, matched.firstName)
                    .apply()
                _state.value = _state.value.copy(
                    linkedAccount = matched,
                    isBusy = false,
                    errorMessage = null,
                    lastSyncMessage = "Підключено: ${matched.displayLabel}"
                )
                sendRawMessage(
                    token = token,
                    chatId = matched.chatId,
                    text = "✅ ABK_MONITOR успішно синхронізовано з цим чатом Telegram.\n\nТут зберігатимуться ваші резервні копії налаштувань та (за бажанням) миттєві тривоги."
                )
            } else {
                _state.value = _state.value.copy(
                    isBusy = false,
                    lastSyncMessage = "Поки не знайдено /start $expectedCode. Відкрийте бота, натисніть Start і повторіть перевірку."
                )
            }
        }.onFailure { t ->
            _state.value = _state.value.copy(
                isBusy = false,
                errorMessage = sanitizeTelegramError(t.message)
            )
        }
    }

    suspend fun pushSettingsBackup(payload: TelegramSyncBackupPayload): Result<Long> = withContext(Dispatchers.IO) {
        val token = getToken()
        val chatId = _state.value.linkedAccount?.chatId ?: 0L
        if (!isValidBotTokenFormat(token) || chatId == 0L) {
            return@withContext Result.failure(IllegalStateException("Спершу підключіть Telegram-бота"))
        }

        _state.value = _state.value.copy(isBusy = true, errorMessage = null)
        val encoded = json.encodeToString(payload)
        val messageText = buildString {
            append(SYNC_HEADER)
            append('\n')
            append(encoded)
        }
        if (messageText.length > TELEGRAM_MAX_MESSAGE_LEN) {
            // Trim channel list first to stay well inside Telegram's 4096-character limit
            val compactPayload = payload.copy(channels = payload.channels.take(25))
            val compactText = "$SYNC_HEADER\n${json.encodeToString(compactPayload)}"
            if (compactText.length > TELEGRAM_MAX_MESSAGE_LEN) {
                val err = "Резервна копія перевищує ліміт Telegram (4096 символів)"
                _state.value = _state.value.copy(isBusy = false, errorMessage = err)
                return@withContext Result.failure(IllegalStateException(err))
            }
            return@withContext finalizeBackupPush(token, chatId, compactText)
        }
        finalizeBackupPush(token, chatId, messageText)
    }

    private fun finalizeBackupPush(token: String, chatId: Long, text: String): Result<Long> {
        return sendRawMessage(token, chatId, text).map {
            val now = System.currentTimeMillis()
            prefs.edit()
                .putLong(KEY_LAST_SYNC_MILLIS, now)
                .putString(KEY_LAST_SYNC_MESSAGE, "Налаштування збережено в Telegram")
                .apply()
            _state.value = _state.value.copy(
                isBusy = false,
                lastSyncMillis = now,
                errorMessage = null,
                lastSyncMessage = "Налаштування збережено в Telegram"
            )
            now
        }.onFailure { t ->
            _state.value = _state.value.copy(
                isBusy = false,
                errorMessage = sanitizeTelegramError(t.message)
            )
        }
    }

    suspend fun pullLatestBackup(): Result<TelegramSyncBackupPayload?> = withContext(Dispatchers.IO) {
        val token = getToken()
        val chatId = _state.value.linkedAccount?.chatId ?: 0L
        if (!isValidBotTokenFormat(token) || chatId == 0L) {
            return@withContext Result.failure(IllegalStateException("Спершу підключіть Telegram-бота"))
        }

        _state.value = _state.value.copy(isBusy = true, errorMessage = null)
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/getUpdates?limit=100")
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Не вдалося завантажити копію з Telegram (HTTP ${resp.code})")
                }
                val rawJson = extractLatestSyncPayload(body, chatId) ?: return@use null
                json.decodeFromString<TelegramSyncBackupPayload>(rawJson)
            }
        }.onSuccess { payload ->
            val now = System.currentTimeMillis()
            val msg = if (payload != null) {
                "Налаштування відновлено з Telegram"
            } else {
                "Свіжу копію $SYNC_HEADER не знайдено (Telegram зберігає оновлення до 24 год). Ви можете вставити повідомлення вручну."
            }
            if (payload != null) {
                prefs.edit()
                    .putLong(KEY_LAST_SYNC_MILLIS, now)
                    .putString(KEY_LAST_SYNC_MESSAGE, msg)
                    .apply()
            }
            _state.value = _state.value.copy(
                isBusy = false,
                lastSyncMillis = if (payload != null) now else _state.value.lastSyncMillis,
                errorMessage = null,
                lastSyncMessage = msg
            )
        }.onFailure { t ->
            _state.value = _state.value.copy(
                isBusy = false,
                errorMessage = sanitizeTelegramError(t.message)
            )
        }
    }

    fun parseManualBackupText(rawText: String): Result<TelegramSyncBackupPayload> {
        val extracted = extractSyncPayloadFromText(rawText)
            ?: return Result.failure(IllegalArgumentException("Не знайдено коректний блок JSON у повідомленні"))
        return runCatching {
            json.decodeFromString<TelegramSyncBackupPayload>(extracted)
        }
    }

    suspend fun sendAlertNotification(eventKey: String, text: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cur = _state.value
        if (!cur.isPaired || !cur.pushAlertsEnabled) return@withContext Result.success(Unit)
        if (eventKey.isNotBlank() && eventKey == lastAlertPushKey) return@withContext Result.success(Unit)
        val token = getToken()
        val chatId = cur.linkedAccount?.chatId ?: return@withContext Result.success(Unit)
        if (!isValidBotTokenFormat(token) || chatId == 0L) return@withContext Result.success(Unit)
        lastAlertPushKey = eventKey
        sendRawMessage(token, chatId, text.take(TELEGRAM_MAX_MESSAGE_LEN))
    }

    private fun sendRawMessage(token: String, chatId: Long, text: String): Result<Unit> {
        val bodyJson = buildJsonObject {
            put("chat_id", JsonPrimitive(chatId))
            put("text", JsonPrimitive(text))
            put("disable_web_page_preview", JsonPrimitive(true))
        }.toString()

        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendMessage")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Telegram не прийняв повідомлення (HTTP ${resp.code})")
                }
            }
        }
    }

    fun setPushAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PUSH_ALERTS, enabled).apply()
        _state.value = _state.value.copy(pushAlertsEnabled = enabled)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun disconnect(clearToken: Boolean = true) {
        val editor = prefs.edit()
            .remove(KEY_CHAT_ID)
            .remove(KEY_CHAT_USERNAME)
            .remove(KEY_CHAT_FIRST_NAME)
            .remove(KEY_LAST_SYNC_MILLIS)
            .remove(KEY_LAST_SYNC_MESSAGE)
        if (clearToken) {
            editor
                .remove(KEY_BOT_TOKEN)
                .remove(KEY_BOT_USERNAME)
                .remove(KEY_BOT_FIRST_NAME)
                .remove(KEY_PAIRING_CODE)
        } else {
            editor.putString(KEY_PAIRING_CODE, generatePairingCode())
        }
        editor.apply()
        lastAlertPushKey = null
        _state.value = loadStateFromPrefs()
    }

    companion object {
        const val SYNC_HEADER = "#ABK_SYNC"
        private const val TELEGRAM_MAX_MESSAGE_LEN = 4096
        private const val PREFS_NAME = "abk_telegram_sync"
        private const val KEY_BOT_TOKEN = "bot_token"
        private const val KEY_BOT_USERNAME = "bot_username"
        private const val KEY_BOT_FIRST_NAME = "bot_first_name"
        private const val KEY_PAIRING_CODE = "pairing_code"
        private const val KEY_CHAT_ID = "chat_id"
        private const val KEY_CHAT_USERNAME = "chat_username"
        private const val KEY_CHAT_FIRST_NAME = "chat_first_name"
        private const val KEY_PUSH_ALERTS = "push_alerts"
        private const val KEY_LAST_SYNC_MILLIS = "last_sync_millis"
        private const val KEY_LAST_SYNC_MESSAGE = "last_sync_message"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val BOT_TOKEN_REGEX = Regex("^\\d{6,15}:[A-Za-z0-9_-]{30,80}$")
        private val BOT_USERNAME_REGEX = Regex("^[A-Za-z0-9_]{5,32}$")
        private val PAIRING_CODE_REGEX = Regex("^[A-Z0-9-]{4,24}$")
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val secureRandom = SecureRandom()
        private val parserJson = Json { ignoreUnknownKeys = true }

        @Volatile
        private var INSTANCE: TelegramBotSyncManager? = null

        fun getInstance(context: Context): TelegramBotSyncManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TelegramBotSyncManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        internal fun isValidBotTokenFormat(token: String): Boolean {
            return BOT_TOKEN_REGEX.matches(token.trim())
        }

        internal fun buildTelegramDeepLink(username: String, pairingCode: String): String? {
            val cleanUser = username.trim().removePrefix("@")
            val cleanCode = pairingCode.trim().uppercase()
            if (!BOT_USERNAME_REGEX.matches(cleanUser)) return null
            if (!PAIRING_CODE_REGEX.matches(cleanCode)) return null
            return "https://t.me/$cleanUser?start=$cleanCode"
        }

        internal fun generatePairingCode(): String {
            val chars = CharArray(6) { CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)] }
            return "ABK-${String(chars)}"
        }

        internal fun parseBotInfoJson(body: String): TelegramBotInfo? {
            return runCatching {
                val root = parserJson.parseToJsonElement(body).jsonObject
                if (root["ok"]?.jsonPrimitive?.booleanOrNull != true) return null
                val result = root["result"]?.jsonObject ?: return null
                val id = result["id"]?.jsonPrimitive?.longOrNull ?: return null
                val username = result["username"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val firstName = result["first_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (username.isEmpty()) return null
                TelegramBotInfo(id = id, username = username, firstName = firstName.ifBlank { username })
            }.getOrNull()
        }

        internal fun findPairingMatch(updatesBody: String, expectedCode: String): TelegramLinkedAccount? {
            val target = expectedCode.trim().uppercase()
            if (target.isEmpty()) return null
            return runCatching {
                val root = parserJson.parseToJsonElement(updatesBody).jsonObject
                if (root["ok"]?.jsonPrimitive?.booleanOrNull != true) return null
                val results = root["result"]?.jsonArray ?: return null
                for (item in results.asReversed()) {
                    val obj = item.jsonObject
                    val message = (obj["message"] ?: obj["edited_message"])?.jsonObject ?: continue
                    val text = message["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                    val upperText = text.uppercase()
                    val matched = upperText == "/START $target" ||
                        upperText.startsWith("/START@$target") ||
                        (upperText.startsWith("/START ") && upperText.substringAfter(" ").trim().split(" ").firstOrNull() == target) ||
                        upperText == target
                    if (!matched) continue
                    val chat = message["chat"]?.jsonObject ?: continue
                    val chatId = chat["id"]?.jsonPrimitive?.longOrNull ?: continue
                    val from = message["from"]?.jsonObject
                    val username = (chat["username"]?.jsonPrimitive?.contentOrNull
                        ?: from?.get("username")?.jsonPrimitive?.contentOrNull).orEmpty()
                    val firstName = (chat["first_name"]?.jsonPrimitive?.contentOrNull
                        ?: from?.get("first_name")?.jsonPrimitive?.contentOrNull).orEmpty()
                    return TelegramLinkedAccount(
                        chatId = chatId,
                        username = username,
                        firstName = firstName
                    )
                }
                null
            }.getOrNull()
        }

        internal fun extractLatestSyncPayload(updatesBody: String, pairedChatId: Long): String? {
            if (pairedChatId == 0L) return null
            return runCatching {
                val root = parserJson.parseToJsonElement(updatesBody).jsonObject
                if (root["ok"]?.jsonPrimitive?.booleanOrNull != true) return null
                val results = root["result"]?.jsonArray ?: return null
                for (item in results.asReversed()) {
                    val obj = item.jsonObject
                    val message = (obj["message"] ?: obj["edited_message"] ?: obj["channel_post"])?.jsonObject ?: continue
                    val chatId = message["chat"]?.jsonObject?.get("id")?.jsonPrimitive?.longOrNull ?: continue
                    if (chatId != pairedChatId) continue
                    val text = message["text"]?.jsonPrimitive?.contentOrNull ?: continue
                    val payload = extractSyncPayloadFromText(text)
                    if (payload != null) return payload
                }
                null
            }.getOrNull()
        }

        internal fun extractSyncPayloadFromText(rawText: String): String? {
            val trimmed = rawText.trim()
            if (trimmed.isEmpty()) return null
            val candidate = if (trimmed.startsWith(SYNC_HEADER, ignoreCase = true)) {
                trimmed.substring(SYNC_HEADER.length).trim()
            } else {
                val startIdx = trimmed.indexOf('{')
                if (startIdx < 0) return null
                trimmed.substring(startIdx).trim()
            }
            if (!candidate.startsWith("{") || !candidate.endsWith("}")) return null
            return runCatching {
                val parsed = parserJson.parseToJsonElement(candidate)
                if (parsed is JsonObject) candidate else null
            }.getOrNull()
        }

        private fun sanitizeTelegramError(message: String?): String {
            if (message.isNullOrBlank()) return "Помилка з'єднання з Telegram"
            return message.replace(Regex("\\d{6,15}:[A-Za-z0-9_-]{20,}"), "[TOKEN]")
        }
    }
}
