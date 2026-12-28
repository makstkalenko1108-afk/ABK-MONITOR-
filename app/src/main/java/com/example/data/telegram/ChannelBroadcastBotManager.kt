package com.example.data.telegram

import android.content.Context
import com.example.data.model.AirAlertLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.concurrent.ConcurrentHashMap
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Separate Telegram Bot manager for commercial/paid air-raid alert broadcasting to Telegram channels
 * (e.g., 15 UAH/month per channel with manual card payment).
 *
 * Completely independent from [TelegramBotSyncManager] (personal pairing bot):
 * - Own @BotFather token stored solely in private SharedPreferences.
 * - Strict owner Telegram User ID check for admin commands (/new, /extend, /block, /unblock, /link, /regions, /list, /info, /del).
 * - Anti-hijack channel binding (/bind <ID>): verifies expected @username / link and locks numeric chat_id.
 * - Broadcasts live API air-raid alert transitions (RED/YELLOW starts and all-clears) to active, unblocked, unexpired channels matching each channel's region filter.
 */
class ChannelBroadcastBotManager private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private val pollMutex = Mutex()
    private val pollingLock = Any()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val httpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<ChannelBroadcastBotState> = _state.asStateFlow()

    @Volatile
    private var pollingJob: Job? = null
    @Volatile
    private var nextPollDelayMs: Long = 3_000L
    private val sentEventKeys = LinkedHashSet<String>()
    private val adminWizardByChat = ConcurrentHashMap<Long, AdminWizardState>()
    private val pendingClientBindByChat = ConcurrentHashMap<Long, String>()

    @Volatile
    private var webhookDeleteAttemptedForToken: String = ""

    init {
        autoInitializeFromSecretsIfNeeded()
        startPollingIfEnabled()
    }

    private fun getBuildConfigToken(): String {
        val raw = runCatching { com.example.BuildConfig.TELEGRAM_BOT_1_TOKEN }.getOrDefault("")
        val clean = sanitizeTokenInput(raw)
        if (clean.contains("DEFAULT_VALUE") || clean.contains("YOUR_")) return ""
        return if (isValidBotToken(clean)) clean else ""
    }

    private fun loadInitialState(): ChannelBroadcastBotState {
        val manualToken = sanitizeTokenInput(prefs.getString(KEY_TOKEN, "").orEmpty())
        val envToken = getBuildConfigToken()
        val effectiveToken = manualToken.ifBlank { envToken }
        val subsRaw = prefs.getString(KEY_SUBS_JSON, "").orEmpty()
        val subs = if (subsRaw.isNotBlank()) {
            runCatching { json.decodeFromString<List<ChannelSubscription>>(subsRaw) }.getOrDefault(emptyList())
        } else emptyList()
        return ChannelBroadcastBotState(
            hasToken = effectiveToken.isNotBlank() && isValidBotToken(effectiveToken),
            usingSecretsToken = manualToken.isBlank() && envToken.isNotBlank(),
            botUsername = prefs.getString(KEY_BOT_USERNAME, "").orEmpty(),
            botFirstName = prefs.getString(KEY_BOT_FIRST_NAME, "").orEmpty(),
            allowedAdminUsername = ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME,
            adminTelegramUserId = prefs.getLong(KEY_ADMIN_USER_ID, 0L),
            autoBroadcastEnabled = prefs.getBoolean(KEY_AUTO_BROADCAST, true),
            commandPollingEnabled = prefs.getBoolean(KEY_CMD_POLLING, true),
            priceUahPerMonth = prefs.getInt(KEY_PRICE_UAH, 15).coerceAtLeast(1),
            subscriptions = subs,
            lastStatusMessage = prefs.getString(KEY_LAST_STATUS, null)
        )
    }

    private fun getToken(): String {
        val manual = sanitizeTokenInput(prefs.getString(KEY_TOKEN, "").orEmpty())
        return if (manual.isNotBlank()) manual else getBuildConfigToken()
    }

    private fun autoInitializeFromSecretsIfNeeded() {
        val envToken = getBuildConfigToken()
        if (envToken.isBlank()) return
        val botNumericId = envToken.substringBefore(":")
        val cachedBotId = prefs.getString(KEY_BOT_NUMERIC_ID, "").orEmpty()
        if (_state.value.botUsername.isNotBlank() && cachedBotId == botNumericId) return
        scope.launch {
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$envToken/getMe")
                .get()
                .build()
            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val errMsg = when (resp.code) {
                            401, 404 -> "Telegram відхилив TELEGRAM_BOT_1_TOKEN (HTTP ${resp.code}). Перевірте ключ у Secrets."
                            else -> "Помилка Telegram getMe (HTTP ${resp.code})"
                        }
                        _state.value = _state.value.copy(errorMessage = errMsg)
                        return@launch
                    }
                    TelegramBotSyncManager.parseBotInfoJson(body)
                }
            }.onSuccess { info ->
                if (info == null) return@onSuccess
                val statusMsg = "Єдиний бот @${info.username} готовий (тільки @${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME})"
                prefs.edit()
                    .putString(KEY_BOT_USERNAME, info.username)
                    .putString(KEY_BOT_FIRST_NAME, info.firstName)
                    .putString(KEY_BOT_NUMERIC_ID, info.id.toString())
                    .putString(KEY_LAST_STATUS, statusMsg)
                    .apply()
                _state.value = _state.value.copy(
                    hasToken = true,
                    usingSecretsToken = sanitizeTokenInput(prefs.getString(KEY_TOKEN, "").orEmpty()).isBlank(),
                    botUsername = info.username,
                    botFirstName = info.firstName,
                    errorMessage = null,
                    lastStatusMessage = statusMsg
                )
            }.onFailure { t ->
                _state.value = _state.value.copy(
                    errorMessage = "Немає зв'язку з Telegram API: ${t.message?.replace(envToken, "***") ?: "помилка мережі"}"
                )
            }
        }
    }

    private fun persistSubscriptions(subs: List<ChannelSubscription>) {
        val encoded = runCatching { json.encodeToString(subs) }.getOrDefault("[]")
        prefs.edit().putString(KEY_SUBS_JSON, encoded).apply()
    }

    private suspend fun updateSubscriptionsLocked(
        transform: (List<ChannelSubscription>) -> List<ChannelSubscription>,
        statusMsg: String? = null
    ) {
        stateMutex.withLock {
            val next = transform(_state.value.subscriptions)
            persistSubscriptions(next)
            _state.value = _state.value.copy(
                subscriptions = next,
                lastStatusMessage = statusMsg ?: _state.value.lastStatusMessage,
                errorMessage = null
            )
        }
    }

    suspend fun validateAndSaveToken(rawToken: String): Result<TelegramBotInfo> = withContext(Dispatchers.IO) {
        val clean = rawToken.trim()
        if (!isValidBotToken(clean)) {
            val err = "Невірний формат токена @BotFather (приклад: 123456:ABC...)"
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
                TelegramBotSyncManager.parseBotInfoJson(body)
                    ?: throw IllegalStateException("Не вдалося прочитати відповідь getMe")
            }
        }.onSuccess { info ->
            prefs.edit()
                .putString(KEY_TOKEN, clean)
                .putString(KEY_BOT_USERNAME, info.username)
                .putString(KEY_BOT_FIRST_NAME, info.firstName)
                .putString(KEY_BOT_NUMERIC_ID, info.id.toString())
                .putString(KEY_LAST_STATUS, "Бот розсилки @${info.username} підключено")
                .apply()
            _state.value = _state.value.copy(
                hasToken = true,
                usingSecretsToken = false,
                botUsername = info.username,
                botFirstName = info.firstName,
                isBusy = false,
                errorMessage = null,
                lastStatusMessage = "Бот розсилки @${info.username} підключено"
            )
            startPollingIfEnabled()
        }.onFailure { t ->
            _state.value = _state.value.copy(
                isBusy = false,
                errorMessage = t.message?.replace(clean, "***") ?: "Помилка підключення"
            )
        }
    }

    fun disconnect(clearToken: Boolean = true) {
        synchronized(pollingLock) {
            pollingJob?.cancel()
            pollingJob = null
        }
        val editor = prefs.edit()
        if (clearToken) {
            editor.remove(KEY_TOKEN).remove(KEY_BOT_USERNAME).remove(KEY_BOT_FIRST_NAME)
        }
        val envToken = getBuildConfigToken()
        val keepEnv = envToken.isNotBlank()
        editor.putString(KEY_LAST_STATUS, if (keepEnv) "Ручний токен очищено; активний токен із Secrets" else "Бот розсилки відключено").apply()
        _state.value = _state.value.copy(
            hasToken = keepEnv || (!clearToken && _state.value.hasToken),
            usingSecretsToken = keepEnv,
            botUsername = if (clearToken) "" else _state.value.botUsername,
            botFirstName = if (clearToken) "" else _state.value.botFirstName,
            isBusy = false,
            errorMessage = null,
            lastStatusMessage = if (keepEnv) "Ручний токен очищено; активний токен із Secrets" else "Бот розсилки відключено"
        )
        if (keepEnv) {
            autoInitializeFromSecretsIfNeeded()
            startPollingIfEnabled()
        }
    }

    fun setAdminTelegramUserId(userId: Long) {
        val clean = userId.coerceAtLeast(0L)
        prefs.edit().putLong(KEY_ADMIN_USER_ID, clean).apply()
        _state.value = _state.value.copy(
            adminTelegramUserId = clean,
            lastStatusMessage = if (clean > 0L) "ID власника збережено: $clean" else "ID власника скинуто",
            errorMessage = null
        )
    }

    fun setAutoBroadcastEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BROADCAST, enabled).apply()
        _state.value = _state.value.copy(autoBroadcastEnabled = enabled)
    }

    fun setCommandPollingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CMD_POLLING, enabled).apply()
        _state.value = _state.value.copy(commandPollingEnabled = enabled)
        if (enabled) startPollingIfEnabled() else {
            synchronized(pollingLock) {
                pollingJob?.cancel()
                pollingJob = null
            }
        }
    }

    suspend fun createSubscription(
        rawLink: String,
        days: Int = 30,
        allRegions: Boolean = true,
        selectedOblastIds: Set<String> = emptySet(),
        selectedRaionIds: Set<String> = emptySet(),
        note: String = "15 грн/міс",
        customId: String? = null,
        channelName: String = ""
    ): ChannelSubscription {
        val now = System.currentTimeMillis()
        val normalizedLink = ChannelSubscriptionLogic.normalizeChannelLink(rawLink)
        val expectedUsername = ChannelSubscriptionLogic.extractChannelUsername(rawLink)
        var created: ChannelSubscription? = null
        stateMutex.withLock {
            val existingIds = _state.value.subscriptions.map { it.id }.toSet()
            val cleanCustom = customId
                ?.let { sanitizeCustomId(it) }
                ?.takeIf { it.length >= 3 && it !in existingIds }
            val newId = cleanCustom ?: ChannelSubscriptionLogic.generateSubscriptionId(existingIds)
            val sub = ChannelSubscription(
                id = newId,
                channelName = channelName.trim(),
                expectedLink = normalizedLink,
                expectedUsername = expectedUsername,
                allRegions = allRegions || (selectedOblastIds.isEmpty() && selectedRaionIds.isEmpty()),
                selectedOblastIds = if (allRegions) emptySet() else selectedOblastIds,
                selectedRaionIds = if (allRegions) emptySet() else selectedRaionIds,
                expiresAtMillis = now + days.coerceIn(1, 3650) * ChannelSubscriptionLogic.DAY_MS,
                blocked = false,
                note = note.trim().ifBlank { "15 грн/міс" },
                createdAtMillis = now
            )
            val next = listOf(sub) + _state.value.subscriptions
            persistSubscriptions(next)
            _state.value = _state.value.copy(
                subscriptions = next,
                lastStatusMessage = "Створено підписку ${sub.id} (${sub.channelName.ifBlank { sub.expectedLink }})",
                errorMessage = null
            )
            created = sub
        }
        return created!!
    }

    suspend fun extendSubscription(id: String, addDays: Int): ChannelSubscription? {
        val cleanId = id.trim().uppercase(Locale.ROOT)
        var updated: ChannelSubscription? = null
        val now = System.currentTimeMillis()
        updateSubscriptionsLocked(
            transform = { list ->
                list.map { sub ->
                    if (sub.id == cleanId) {
                        val nextSub = sub.copy(
                            expiresAtMillis = ChannelSubscriptionLogic.computeExtendedExpiry(sub.expiresAtMillis, addDays, now)
                        )
                        updated = nextSub
                        nextSub
                    } else sub
                }
            },
            statusMsg = "Продовжено $cleanId на +$addDays дн."
        )
        return updated
    }

    suspend fun setBlocked(id: String, blocked: Boolean): ChannelSubscription? {
        val cleanId = id.trim().uppercase(Locale.ROOT)
        var updated: ChannelSubscription? = null
        updateSubscriptionsLocked(
            transform = { list ->
                list.map { sub ->
                    if (sub.id == cleanId) {
                        val nextSub = sub.copy(blocked = blocked)
                        updated = nextSub
                        nextSub
                    } else sub
                }
            },
            statusMsg = if (blocked) "Заблоковано канал $cleanId" else "Розблоковано канал $cleanId"
        )
        return updated
    }

    suspend fun updateLink(id: String, newRawLink: String, resetBoundChat: Boolean = true): ChannelSubscription? {
        val cleanId = id.trim().uppercase(Locale.ROOT)
        val normLink = ChannelSubscriptionLogic.normalizeChannelLink(newRawLink)
        val expectedUsername = ChannelSubscriptionLogic.extractChannelUsername(newRawLink)
        var updated: ChannelSubscription? = null
        updateSubscriptionsLocked(
            transform = { list ->
                list.map { sub ->
                    if (sub.id == cleanId) {
                        val nextSub = sub.copy(
                            expectedLink = normLink,
                            expectedUsername = expectedUsername,
                            boundChatId = if (resetBoundChat) null else sub.boundChatId,
                            boundTitle = if (resetBoundChat) "" else sub.boundTitle
                        )
                        updated = nextSub
                        nextSub
                    } else sub
                }
            },
            statusMsg = "Оновлено посилання для $cleanId → $normLink"
        )
        return updated
    }

    suspend fun updateRegions(
        id: String,
        allRegions: Boolean,
        selectedOblastIds: Set<String>,
        selectedRaionIds: Set<String>
    ): ChannelSubscription? {
        val cleanId = id.trim().uppercase(Locale.ROOT)
        var updated: ChannelSubscription? = null
        updateSubscriptionsLocked(
            transform = { list ->
                list.map { sub ->
                    if (sub.id == cleanId) {
                        val effectiveAll = allRegions || (selectedOblastIds.isEmpty() && selectedRaionIds.isEmpty())
                        val nextSub = sub.copy(
                            allRegions = effectiveAll,
                            selectedOblastIds = if (effectiveAll) emptySet() else selectedOblastIds,
                            selectedRaionIds = if (effectiveAll) emptySet() else selectedRaionIds
                        )
                        updated = nextSub
                        nextSub
                    } else sub
                }
            },
            statusMsg = "Оновлено регіони для $cleanId"
        )
        return updated
    }

    suspend fun deleteSubscription(id: String) {
        val cleanId = id.trim().uppercase(Locale.ROOT)
        updateSubscriptionsLocked(
            transform = { list -> list.filterNot { it.id == cleanId } },
            statusMsg = "Видалено підписку $cleanId"
        )
    }

    suspend fun detectAdminUserIdFromUpdates(): Result<Long> = withContext(Dispatchers.IO) {
        val token = getToken()
        if (token.isBlank()) return@withContext Result.failure(IllegalStateException("Спочатку підключіть токен бота"))
        _state.value = _state.value.copy(isBusy = true, errorMessage = null)
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/getUpdates?timeout=0&limit=25")
            .get()
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                val root = json.parseToJsonElement(body).jsonObject
                val results = root["result"]?.jsonArray.orEmpty()
                val foundId = results.reversed().firstNotNullOfOrNull { el ->
                    val msg = el.jsonObject["message"]?.jsonObject ?: return@firstNotNullOfOrNull null
                    val chatType = msg["chat"]?.jsonObject?.get("type")?.jsonPrimitive?.contentOrNull
                    if (chatType != "private") return@firstNotNullOfOrNull null
                    val fromObj = msg["from"]?.jsonObject ?: return@firstNotNullOfOrNull null
                    val uname = fromObj["username"]?.jsonPrimitive?.contentOrNull
                    if (!uname.equals(ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME, ignoreCase = true)) {
                        return@firstNotNullOfOrNull null
                    }
                    fromObj["id"]?.jsonPrimitive?.longOrNull
                } ?: _state.value.adminTelegramUserId.takeIf { it > 0L }
                    ?: throw IllegalStateException("Надішліть /start боту з акаунта @${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME} і натисніть ще раз")
                setAdminTelegramUserId(foundId)
                _state.value = _state.value.copy(isBusy = false)
                foundId
            }
        }.onFailure { t ->
            _state.value = _state.value.copy(
                isBusy = false,
                errorMessage = t.message?.replace(token, "***") ?: "Не вдалося визначити ID"
            )
        }
    }

    fun startPollingIfEnabled() {
        val s = _state.value
        if (!s.hasToken || !s.commandPollingEnabled) return
        synchronized(pollingLock) {
            if (pollingJob?.isActive == true) return
            nextPollDelayMs = 3_000L
            pollingJob = scope.launch {
                while (isActive) {
                    val curr = _state.value
                    if (!curr.hasToken || !curr.commandPollingEnabled) break
                    runCatching { pollUpdatesOnce() }.onFailure { t ->
                        val token = getToken()
                        val safeMsg = t.message?.let { if (token.isNotBlank()) it.replace(token, "***") else it }
                        nextPollDelayMs = 6_000L
                        _state.value = _state.value.copy(
                            errorMessage = "Помилка опитування бота: ${safeMsg ?: "невідома помилка"}"
                        )
                    }
                    delay(nextPollDelayMs.coerceIn(2_500L, 15_000L))
                }
            }
        }
    }

    fun shouldKeepServiceAlive(): Boolean {
        val s = _state.value
        return s.hasToken && (s.commandPollingEnabled || s.autoBroadcastEnabled)
    }

    private fun tryDeleteWebhook(token: String) {
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/deleteWebhook?drop_pending_updates=false")
            .get()
            .build()
        runCatching { httpClient.newCall(req).execute().close() }
    }

    suspend fun pollUpdatesOnce() = withContext(Dispatchers.IO) {
        if (!pollMutex.tryLock()) return@withContext
        try {
            val token = getToken()
            if (!isValidBotToken(token)) return@withContext
            val offset = prefs.getLong(KEY_LAST_UPDATE_ID, 0L)
            val allowed = "%5B%22message%22%2C%22channel_post%22%2C%22edited_channel_post%22%2C%22callback_query%22%2C%22my_chat_member%22%5D"
            val url = if (offset > 0L) {
                "https://api.telegram.org/bot$token/getUpdates?offset=${offset + 1}&timeout=0&limit=30&allowed_updates=$allowed"
            } else {
                "https://api.telegram.org/bot$token/getUpdates?timeout=0&limit=30&allowed_updates=$allowed"
            }
            val req = Request.Builder().url(url).get().build()
            val body = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val respBody = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val lower = respBody.lowercase(Locale.ROOT)
                        val msg = when {
                            resp.code == 401 || resp.code == 404 -> {
                                nextPollDelayMs = 15_000L
                                "Telegram відхилив токен бота (HTTP ${resp.code}). Перевірте TELEGRAM_BOT_1_TOKEN."
                            }
                            resp.code == 409 && lower.contains("webhook") -> {
                                nextPollDelayMs = 5_000L
                                if (webhookDeleteAttemptedForToken != token) {
                                    webhookDeleteAttemptedForToken = token
                                    tryDeleteWebhook(token)
                                    "Виявлено webhook — автоматично вимикаю його для роботи бота…"
                                } else {
                                    "Конфлікт webhook (HTTP 409). Вимкніть webhook у бота."
                                }
                            }
                            resp.code == 409 -> {
                                nextPollDelayMs = 12_000L
                                "Конфлікт getUpdates (HTTP 409): цей же токен одночасно опитується на іншому пристрої/емуляторі."
                            }
                            resp.code == 429 -> {
                                nextPollDelayMs = 10_000L
                                "Забагато запитів до Telegram API (HTTP 429), пауза…"
                            }
                            else -> {
                                nextPollDelayMs = 6_000L
                                "Помилка Telegram getUpdates (HTTP ${resp.code})"
                            }
                        }
                        _state.value = _state.value.copy(errorMessage = msg)
                        return@withContext
                    }
                    respBody
                }
            }.getOrElse { t ->
                nextPollDelayMs = 6_000L
                val safeMsg = t.message?.replace(token, "***") ?: "помилка мережі"
                _state.value = _state.value.copy(errorMessage = "Немає зв'язку з Telegram: $safeMsg")
                return@withContext
            }

            val results = runCatching {
                json.parseToJsonElement(body).jsonObject["result"]?.jsonArray
            }.getOrNull() ?: return@withContext

            var maxUpdateId = offset
            try {
                for (el in results) {
                    val upd = runCatching { el.jsonObject }.getOrNull() ?: continue
                    val updateId = upd["update_id"]?.jsonPrimitive?.longOrNull ?: continue
                    if (updateId > maxUpdateId) maxUpdateId = updateId

                    runCatching {
                        val callback = upd["callback_query"]?.jsonObject
                        if (callback != null) {
                            handleCallbackQuery(token, callback)
                            return@runCatching
                        }
                        val myChatMember = upd["my_chat_member"]?.jsonObject
                        if (myChatMember != null) {
                            handleMyChatMember(token, myChatMember)
                            return@runCatching
                        }
                        val channelPost = (upd["channel_post"] ?: upd["edited_channel_post"])?.jsonObject
                        if (channelPost != null) {
                            handleChannelPost(token, channelPost)
                            return@runCatching
                        }
                        val message = upd["message"]?.jsonObject
                        if (message != null) {
                            handlePrivateMessage(token, message)
                        }
                    }.onFailure { t ->
                        val safeMsg = t.message?.replace(token, "***") ?: "помилка обробки команди"
                        _state.value = _state.value.copy(errorMessage = "Помилка команди в боті: $safeMsg")
                    }
                }
            } finally {
                if (maxUpdateId > offset) {
                    prefs.edit().putLong(KEY_LAST_UPDATE_ID, maxUpdateId).apply()
                }
            }
            nextPollDelayMs = 3_000L
            val currErr = _state.value.errorMessage
            val shouldClearPollingError = currErr != null && (
                currErr.startsWith("Немає зв'язку") ||
                    currErr.startsWith("Помилка Telegram getUpdates") ||
                    currErr.startsWith("Конфлікт getUpdates") ||
                    currErr.startsWith("Виявлено webhook") ||
                    currErr.startsWith("Забагато запитів") ||
                    currErr.startsWith("Помилка опитування бота")
                )
            _state.value = _state.value.copy(
                lastPollMillis = System.currentTimeMillis(),
                errorMessage = if (shouldClearPollingError) null else currErr
            )
        } finally {
            pollMutex.unlock()
        }
    }

    private suspend fun handleCallbackQuery(token: String, callback: JsonObject) {
        val cbId = callback["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val data = callback["data"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val fromObj = callback["from"]?.jsonObject ?: return
        val fromId = fromObj["id"]?.jsonPrimitive?.longOrNull ?: return
        val fromUsername = fromObj["username"]?.jsonPrimitive?.contentOrNull
        val chatId = callback["message"]?.jsonObject?.get("chat")?.jsonObject?.get("id")?.jsonPrimitive?.longOrNull
            ?: fromId

        if (cbId.isNotBlank()) {
            scope.launch { answerCallbackQuery(token, cbId) }
        }

        val pinnedAdminId = _state.value.adminTelegramUserId
        val isOwner = ChannelSubscriptionLogic.isAuthorizedBotAdmin(
            senderUsername = fromUsername,
            senderUserId = fromId,
            pinnedAdminUserId = pinnedAdminId
        )
        if (!isOwner) {
            sendRawMessage(token, chatId, "⛔ Панель керування доступна лише @${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME}.")
            return
        }
        if (pinnedAdminId <= 0L) setAdminTelegramUserId(fromId)

        when {
            data == "panel:home" -> {
                adminWizardByChat.remove(chatId)
                sendAdminPanel(token, chatId)
            }
            data == "panel:list" -> sendAllChannelsPanel(token, chatId)
            data == "panel:extend_menu" -> sendChannelPicker(token, chatId, "Оберіть канал для +30 днів:", "act:ext30:")
            data == "panel:block_menu" -> sendChannelPicker(token, chatId, "Оберіть канал для блокування/розблокування:", "act:blk:")
            data == "panel:del_menu" -> sendChannelPicker(token, chatId, "Оберіть канал для видалення:", "act:del:")
            data.startsWith("act:info:") -> {
                val id = data.removePrefix("act:info:")
                sendChannelInfoCard(token, chatId, id)
            }
            data.startsWith("act:ext30:") -> {
                val id = data.removePrefix("act:ext30:")
                sendRawMessage(token, chatId, executeOwnerCommand(AdminBotCommand.Extend(id, 30)), buildBackToPanelMarkup())
            }
            data.startsWith("act:blk:") -> {
                val id = data.removePrefix("act:blk:")
                val sub = _state.value.subscriptions.firstOrNull { it.id == id }
                val reply = if (sub != null) {
                    executeOwnerCommand(AdminBotCommand.SetBlocked(id, !sub.blocked))
                } else "❌ ID $id не знайдено."
                sendRawMessage(token, chatId, reply, buildBackToPanelMarkup())
            }
            data.startsWith("act:del:") -> {
                val id = data.removePrefix("act:del:")
                sendRawMessage(token, chatId, executeOwnerCommand(AdminBotCommand.Delete(id)), buildBackToPanelMarkup())
            }
            data == "wiz:start" -> startAdminWizard(token, chatId)
            data == "wiz:cancel" -> {
                adminWizardByChat.remove(chatId)
                sendAdminPanel(token, chatId, "Скасовано.")
            }
            data == "wiz:gen_id" -> {
                val existing = _state.value.subscriptions.map { it.id }.toSet()
                val genId = ChannelSubscriptionLogic.generateSubscriptionId(existing)
                adminWizardByChat[chatId] = AdminWizardState(step = AdminWizardStep.WAIT_CHANNEL_NAME, id = genId)
                sendRawMessage(
                    token,
                    chatId,
                    "✅ ID: $genId\n\nКрок 2/5: Введіть назву каналу (напр.: Тривога Київ):",
                    buildCancelMarkup()
                )
            }
            data.startsWith("wiz:days:") -> {
                val days = data.removePrefix("wiz:days:").toIntOrNull()?.coerceIn(1, 3650) ?: 30
                val curr = adminWizardByChat[chatId] ?: return
                if (curr.step != AdminWizardStep.WAIT_DAYS) return
                adminWizardByChat[chatId] = curr.copy(step = AdminWizardStep.WAIT_REGIONS, days = days)
                sendWizardRegionsPrompt(token, chatId, days)
            }
            data == "wiz:regions:all" -> {
                val curr = adminWizardByChat.remove(chatId) ?: return
                finalizeWizardSubscription(token, chatId, curr, "all")
            }
            else -> sendAdminPanel(token, chatId)
        }
    }

    private suspend fun handleMyChatMember(token: String, memberUpdate: JsonObject) {
        val chat = memberUpdate["chat"]?.jsonObject ?: return
        if (chat["type"]?.jsonPrimitive?.contentOrNull != "channel") return
        val chatId = chat["id"]?.jsonPrimitive?.longOrNull ?: return
        val chatUsername = chat["username"]?.jsonPrimitive?.contentOrNull
        val chatTitle = chat["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val newMember = memberUpdate["new_chat_member"]?.jsonObject ?: return
        val status = newMember["status"]?.jsonPrimitive?.contentOrNull
        val canPost = newMember["can_post_messages"]?.jsonPrimitive?.booleanOrNull
        val access = ChannelSubscriptionLogic.evaluateBotChannelMemberStatus(status, canPost)

        val subs = _state.value.subscriptions
        val existingBound = subs.firstOrNull { it.boundChatId == chatId }
        val lowerUsername = chatUsername?.trim()?.removePrefix("@")?.lowercase(Locale.ROOT).orEmpty()

        if (access == ChannelAccessStatus.NOT_ADMIN) {
            if (existingBound != null) {
                updateSubscriptionsLocked(
                    transform = { list ->
                        list.map { if (it.id == existingBound.id) it.copy(botAdminVerified = false) else it }
                    },
                    statusMsg = "Бот втратив права адміна у ${existingBound.id}"
                )
                notifyAdmin(token, "⚠️ Бота видалено з адмінів каналу ${existingBound.id} (${chatTitle.ifBlank { existingBound.expectedLink }}).")
            }
            return
        }

        // If already bound to this channel, update verification state and confirm activation if newly granted post right.
        if (existingBound != null) {
            val wasVerified = existingBound.botAdminVerified
            val nowVerified = access == ChannelAccessStatus.READY
            updateSubscriptionsLocked(
                transform = { list ->
                    list.map {
                        if (it.id == existingBound.id) {
                            it.copy(botAdminVerified = nowVerified, boundTitle = chatTitle.ifBlank { it.boundTitle })
                        } else it
                    }
                },
                statusMsg = if (nowVerified) "Канал ${existingBound.id} активовано" else "У каналі ${existingBound.id} немає права публікації"
            )
            if (nowVerified && !wasVerified) {
                val clientChatId = pendingClientBindByChat.entries.firstOrNull { it.value == existingBound.id }?.key
                if (clientChatId != null) pendingClientBindByChat.remove(clientChatId)
                sendChannelActivatedMessages(
                    token = token,
                    sub = existingBound.copy(boundChatId = chatId, boundTitle = chatTitle.ifBlank { existingBound.boundTitle }, botAdminVerified = true),
                    channelChatId = chatId,
                    clientChatId = clientChatId
                )
            } else if (!nowVerified) {
                notifyAdmin(token, "⚠️ Бот у каналі ${existingBound.id} (${chatTitle.ifBlank { existingBound.expectedLink }}) без права «Публікувати повідомлення».")
            }
            return
        }

        // Try matching a pending /start <ID> session or an unbound subscription with the exact @username.
        val pendingEntry = pendingClientBindByChat.entries.firstOrNull { (_, subId) ->
            val candidate = subs.firstOrNull { it.id == subId && it.boundChatId == null } ?: return@firstOrNull false
            ChannelSubscriptionLogic.isValidChannelBindMatch(candidate, chatId, chatUsername) == BindValidationResult.ALLOWED
        }
        val matchedSub = pendingEntry?.let { entry -> subs.firstOrNull { it.id == entry.value } }
            ?: if (lowerUsername.isNotBlank()) {
                subs.firstOrNull {
                    it.boundChatId == null &&
                        it.expectedUsername.equals(lowerUsername, ignoreCase = true) &&
                        ChannelSubscriptionLogic.isValidChannelBindMatch(it, chatId, chatUsername) == BindValidationResult.ALLOWED
                }
            } else null

        if (matchedSub == null) return
        val clientChatId = pendingEntry?.key

        if (access == ChannelAccessStatus.MISSING_POST_RIGHT) {
            val warn = "⚠️ Бот доданий у канал ${matchedSub.id} (${chatTitle.ifBlank { matchedSub.expectedLink }}), але немає права «Публікувати повідомлення». Увімкніть це право в налаштуваннях адмінів каналу."
            if (clientChatId != null) sendRawMessage(token, clientChatId, warn)
            notifyAdmin(token, warn)
            return
        }

        val (reply, success) = processBindCommand(
            rawId = matchedSub.id,
            chatId = chatId,
            chatUsername = chatUsername,
            chatTitle = chatTitle,
            token = token,
            notifyClientChatId = clientChatId,
            preVerifiedAccess = access
        )
        if (success && clientChatId != null) {
            pendingClientBindByChat.remove(clientChatId)
        } else if (!success && clientChatId != null) {
            sendRawMessage(token, clientChatId, reply)
        }
    }

    private suspend fun handleChannelPost(token: String, post: JsonObject) {
        val chat = post["chat"]?.jsonObject ?: return
        val chatId = chat["id"]?.jsonPrimitive?.longOrNull ?: return
        val chatUsername = chat["username"]?.jsonPrimitive?.contentOrNull
        val chatTitle = chat["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val text = post["text"]?.jsonPrimitive?.contentOrNull
            ?: post["caption"]?.jsonPrimitive?.contentOrNull
            ?: ""

        // Track live channel reading for already-bound subscriptions.
        val boundSub = _state.value.subscriptions.firstOrNull { it.boundChatId == chatId }
        if (boundSub != null) {
            val now = System.currentTimeMillis()
            val snippet = text.replace(Regex("\\s+"), " ").trim().take(80)
            updateSubscriptionsLocked(
                transform = { list ->
                    list.map { item ->
                        if (item.id == boundSub.id) {
                            item.copy(
                                boundTitle = chatTitle.ifBlank { item.boundTitle },
                                botAdminVerified = true,
                                lastReadAtMillis = now,
                                lastReadSnippet = snippet.ifBlank { item.lastReadSnippet }
                            )
                        } else item
                    }
                }
            )
        }

        if (text.isBlank()) return
        val cmd = ChannelSubscriptionLogic.parseAdminCommand(text)
        if (cmd !is AdminBotCommand.Bind) return
        val (reply, success) = processBindCommand(
            rawId = cmd.id,
            chatId = chatId,
            chatUsername = chatUsername,
            chatTitle = chatTitle,
            token = token,
            notifyClientChatId = null
        )
        if (!success) {
            sendRawMessage(token, chatId, reply)
        }
    }

    private suspend fun handlePrivateMessage(token: String, message: JsonObject) {
        val chat = message["chat"]?.jsonObject ?: return
        val chatType = chat["type"]?.jsonPrimitive?.contentOrNull
        if (chatType != "private") return
        val senderChatId = chat["id"]?.jsonPrimitive?.longOrNull ?: return
        val fromObj = message["from"]?.jsonObject ?: return
        val fromId = fromObj["id"]?.jsonPrimitive?.longOrNull ?: return
        val fromUsername = fromObj["username"]?.jsonPrimitive?.contentOrNull
        val text = message["text"]?.jsonPrimitive?.contentOrNull
            ?: message["caption"]?.jsonPrimitive?.contentOrNull
            .orEmpty()
        val cmd = if (text.isNotBlank()) ChannelSubscriptionLogic.parseAdminCommand(text) else null

        // Check if client forwarded a post from their channel (either with /bind <ID> or right after /start <ID>)
        val forwardChat = message["forward_from_chat"]?.jsonObject
            ?: message["reply_to_message"]?.jsonObject?.get("forward_from_chat")?.jsonObject
        if (forwardChat != null && forwardChat["type"]?.jsonPrimitive?.contentOrNull == "channel") {
            val targetId = (cmd as? AdminBotCommand.Bind)?.id ?: pendingClientBindByChat[senderChatId]
            if (!targetId.isNullOrBlank()) {
                val fId = forwardChat["id"]?.jsonPrimitive?.longOrNull ?: return
                val fUser = forwardChat["username"]?.jsonPrimitive?.contentOrNull
                val fTitle = forwardChat["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val (reply, success) = processBindCommand(
                    rawId = targetId,
                    chatId = fId,
                    chatUsername = fUser,
                    chatTitle = fTitle,
                    token = token,
                    notifyClientChatId = senderChatId
                )
                if (success) {
                    pendingClientBindByChat.remove(senderChatId)
                } else {
                    sendRawMessage(token, senderChatId, reply)
                }
                return
            }
        }

        val pinnedAdminId = _state.value.adminTelegramUserId
        val isOwner = ChannelSubscriptionLogic.isAuthorizedBotAdmin(
            senderUsername = fromUsername,
            senderUserId = fromId,
            pinnedAdminUserId = pinnedAdminId
        )

        // Client onboarding: /start <ID> activates binding session for their channel
        if (cmd is AdminBotCommand.StartWithId) {
            handleClientStartWithId(token, senderChatId, cmd.id)
            return
        }

        if (!isOwner) {
            when (cmd) {
                is AdminBotCommand.Bind -> sendRawMessage(
                    token,
                    senderChatId,
                    "Щоб прив'язати канал, додайте мене адміністратором каналу з правом публікації та надішліть /bind ${cmd.id} у канал (або спочатку /start ${cmd.id} тут і перешліть пост із каналу)."
                )
                AdminBotCommand.Panel, AdminBotCommand.Help, null -> sendRawMessage(
                    token,
                    senderChatId,
                    "Бот повітряних тривог.\nДля підключення каналу надішліть:\n/start ВАШ-ID\n(код видає @${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME})."
                )
                else -> sendRawMessage(
                    token,
                    senderChatId,
                    "⛔ Керувати та продовжувати підписки може лише @${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME}."
                )
            }
            return
        }

        // Automatically pin @nevestk1's numeric user_id on first verified command for spoofing protection.
        if (pinnedAdminId <= 0L) {
            setAdminTelegramUserId(fromId)
        }

        // If @nevestk1 is currently inside the step-by-step creation wizard and sent plain text
        val activeWizard = adminWizardByChat[senderChatId]
        if (activeWizard != null && cmd == null && text.isNotBlank()) {
            handleWizardTextStep(token, senderChatId, activeWizard, text.trim())
            return
        }

        if (cmd == null) return
        if (cmd is AdminBotCommand.Panel) {
            adminWizardByChat.remove(senderChatId)
            sendAdminPanel(token, senderChatId)
            return
        }

        if (cmd is AdminBotCommand.ListAll) {
            sendAllChannelsPanel(token, senderChatId)
            return
        }

        val reply = executeOwnerCommand(cmd)
        sendRawMessage(token, senderChatId, reply)
    }

    private fun handleClientStartWithId(token: String, chatId: Long, rawId: String) {
        val cleanId = rawId.trim().uppercase(Locale.ROOT)
        val sub = _state.value.subscriptions.firstOrNull { it.id == cleanId }
        if (sub == null) {
            sendRawMessage(
                token,
                chatId,
                "❌ ID $cleanId не знайдено.\nПеревірте код у @${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME}."
            )
            return
        }
        val now = System.currentTimeMillis()
        when (ChannelSubscriptionLogic.subscriptionStatus(sub, now)) {
            SubscriptionStatus.BLOCKED -> {
                sendRawMessage(token, chatId, "⛔ Підписка $cleanId заблокована адміністратором @${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME}.")
                return
            }
            SubscriptionStatus.EXPIRED -> {
                sendRawMessage(
                    token,
                    chatId,
                    "⌛ Термін підписки $cleanId минув.\nДля продовження (${_state.value.priceUahPerMonth} грн/міс) напишіть @${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME}."
                )
                return
            }
            else -> Unit
        }
        val titleLine = if (sub.channelName.isNotBlank()) "Назва: ${sub.channelName}\n" else ""
        val regions = ChannelSubscriptionLogic.formatRegionsSummary(sub)
        val days = ChannelSubscriptionLogic.remainingDays(sub, now)
        if (sub.boundChatId != null) {
            sendRawMessage(
                token,
                chatId,
                "✅ Підписка $cleanId вже підключена до каналу!\n${titleLine}Посилання: ${sub.expectedLink}\nРегіони: $regions\nАктивно ще: $days дн."
            )
            return
        }
        pendingClientBindByChat[chatId] = cleanId
        sendRawMessage(
            token,
            chatId,
            "👋 Підключення каналу за ID: $cleanId\n" +
                "${titleLine}Очікуваний канал: ${sub.expectedLink}\n" +
                "Регіони: $regions\n" +
                "Активно: $days дн. (до ${formatDate(sub.expiresAtMillis)})\n\n" +
                "Залишилось 2 кроки:\n" +
                "1) Додайте цього бота адміністратором у канал (з правом публікувати повідомлення)\n" +
                "2) Перешліть будь-який пост із цього каналу сюди в чат\n" +
                "(або напишіть /bind $cleanId прямо у каналі)."
        )
    }

    private fun startAdminWizard(token: String, chatId: Long) {
        adminWizardByChat[chatId] = AdminWizardState(step = AdminWizardStep.WAIT_ID)
        val markup = buildJsonObject {
            put(
                "inline_keyboard",
                buildJsonArray {
                    add(buildJsonArray {
                        addJsonObject {
                            put("text", "🎲 Згенерувати ID")
                            put("callback_data", "wiz:gen_id")
                        }
                    })
                    add(buildJsonArray {
                        addJsonObject {
                            put("text", "❌ Скасувати")
                            put("callback_data", "wiz:cancel")
                        }
                    })
                }
            )
        }
        sendRawMessage(
            token,
            chatId,
            "➕ Нова підписка (крок 1/5)\n\nВведіть ID для каналу (напр.: ABK-1042) або натисніть кнопку нижче:",
            markup
        )
    }

    private suspend fun handleWizardTextStep(
        token: String,
        chatId: Long,
        wizard: AdminWizardState,
        text: String
    ) {
        when (wizard.step) {
            AdminWizardStep.WAIT_ID -> {
                val cleanId = sanitizeCustomId(text)
                if (cleanId.length < 3) {
                    sendRawMessage(token, chatId, "ID занадто короткий (мінімум 3 латинські символи/цифри). Спробуйте ще раз:", buildCancelMarkup())
                    return
                }
                if (_state.value.subscriptions.any { it.id == cleanId }) {
                    sendRawMessage(token, chatId, "❌ ID $cleanId вже зайнятий. Введіть інший:", buildCancelMarkup())
                    return
                }
                adminWizardByChat[chatId] = wizard.copy(step = AdminWizardStep.WAIT_CHANNEL_NAME, id = cleanId)
                sendRawMessage(token, chatId, "✅ ID: $cleanId\n\nКрок 2/5: Введіть назву каналу (напр.: Тривога Київ):", buildCancelMarkup())
            }
            AdminWizardStep.WAIT_CHANNEL_NAME -> {
                val cleanName = text.take(80)
                adminWizardByChat[chatId] = wizard.copy(step = AdminWizardStep.WAIT_LINK, channelName = cleanName)
                sendRawMessage(
                    token,
                    chatId,
                    "✅ Назва: $cleanName\n\nКрок 3/5: Введіть посилання або @username каналу (напр.: @kyiv_alerts або https://t.me/+...):",
                    buildCancelMarkup()
                )
            }
            AdminWizardStep.WAIT_LINK -> {
                val normLink = ChannelSubscriptionLogic.normalizeChannelLink(text)
                if (normLink.isBlank()) {
                    sendRawMessage(token, chatId, "Некоректне посилання. Введіть @username або https://t.me/...:", buildCancelMarkup())
                    return
                }
                adminWizardByChat[chatId] = wizard.copy(step = AdminWizardStep.WAIT_DAYS, link = normLink)
                val markup = buildJsonObject {
                    put(
                        "inline_keyboard",
                        buildJsonArray {
                            add(buildJsonArray {
                                addJsonObject { put("text", "30 днів (15 грн)"); put("callback_data", "wiz:days:30") }
                                addJsonObject { put("text", "60 днів"); put("callback_data", "wiz:days:60") }
                            })
                            add(buildJsonArray {
                                addJsonObject { put("text", "90 днів"); put("callback_data", "wiz:days:90") }
                                addJsonObject { put("text", "365 днів"); put("callback_data", "wiz:days:365") }
                            })
                            add(buildJsonArray {
                                addJsonObject { put("text", "❌ Скасувати"); put("callback_data", "wiz:cancel") }
                            })
                        }
                    )
                }
                sendRawMessage(
                    token,
                    chatId,
                    "✅ Посилання: $normLink\n\nКрок 4/5: Оберіть або введіть кількість днів:",
                    markup
                )
            }
            AdminWizardStep.WAIT_DAYS -> {
                val days = text.toIntOrNull()?.coerceIn(1, 3650)
                if (days == null) {
                    sendRawMessage(token, chatId, "Введіть число днів (напр.: 30):", buildCancelMarkup())
                    return
                }
                adminWizardByChat[chatId] = wizard.copy(step = AdminWizardStep.WAIT_REGIONS, days = days)
                sendWizardRegionsPrompt(token, chatId, days)
            }
            AdminWizardStep.WAIT_REGIONS -> {
                adminWizardByChat.remove(chatId)
                finalizeWizardSubscription(token, chatId, wizard, text)
            }
        }
    }

    private fun sendWizardRegionsPrompt(token: String, chatId: Long, days: Int) {
        val markup = buildJsonObject {
            put(
                "inline_keyboard",
                buildJsonArray {
                    add(buildJsonArray {
                        addJsonObject {
                            put("text", "🇺🇦 Вся Україна")
                            put("callback_data", "wiz:regions:all")
                        }
                    })
                    add(buildJsonArray {
                        addJsonObject {
                            put("text", "❌ Скасувати")
                            put("callback_data", "wiz:cancel")
                        }
                    })
                }
            )
        }
        sendRawMessage(
            token,
            chatId,
            "✅ Термін: $days дн.\n\nКрок 5/5: Натисніть «Вся Україна» або напишіть області/райони через кому (напр.: київ, бучанський район, львівська):",
            markup
        )
    }

    private suspend fun finalizeWizardSubscription(
        token: String,
        chatId: Long,
        wizard: AdminWizardState,
        rawRegions: String
    ) {
        val (all, oblasts, raions) = ChannelSubscriptionLogic.parseRegionTokens(rawRegions)
        val created = createSubscription(
            rawLink = wizard.link,
            days = wizard.days,
            allRegions = all,
            selectedOblastIds = oblasts,
            selectedRaionIds = raions,
            note = "${_state.value.priceUahPerMonth} грн/міс",
            customId = wizard.id,
            channelName = wizard.channelName
        )
        val regions = ChannelSubscriptionLogic.formatRegionsSummary(created)
        val botUser = _state.value.botUsername.trim().removePrefix("@")
        val deepLinkLine = if (botUser.isNotBlank()) "https://t.me/$botUser?start=${created.id}" else "/start ${created.id}"
        val summary = buildString {
            appendLine("✅ Підписку активовано!")
            appendLine("ID: ${created.id}")
            if (created.channelName.isNotBlank()) appendLine("Назва: ${created.channelName}")
            appendLine("Посилання: ${created.expectedLink}")
            appendLine("Термін: ${wizard.days} дн. (до ${formatDate(created.expiresAtMillis)})")
            appendLine("Регіони: $regions")
            appendLine()
            appendLine("Надішліть клієнту:")
            appendLine("/start ${created.id}")
            appendLine(deepLinkLine)
        }.trim()
        sendRawMessage(token, chatId, summary, buildBackToPanelMarkup())
    }

    private fun sendAdminPanel(token: String, chatId: Long, prefix: String? = null) {
        val now = System.currentTimeMillis()
        val subs = _state.value.subscriptions
        val activeCount = subs.count {
            val st = ChannelSubscriptionLogic.subscriptionStatus(it, now)
            st == SubscriptionStatus.ACTIVE || st == SubscriptionStatus.EXPIRING_SOON
        }
        val text = buildString {
            if (!prefix.isNullOrBlank()) appendLine("$prefix\n")
            appendLine("📋 Панель керування підписками (@${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME})")
            appendLine("Каналів: ${subs.size} • Активних: $activeCount (~${activeCount * _state.value.priceUahPerMonth} грн/міс)")
        }.trim()
        val markup = buildJsonObject {
            put(
                "inline_keyboard",
                buildJsonArray {
                    add(buildJsonArray {
                        addJsonObject { put("text", "➕ Додати канал"); put("callback_data", "wiz:start") }
                    })
                    add(buildJsonArray {
                        addJsonObject { put("text", "📋 Усі канали"); put("callback_data", "panel:list") }
                        addJsonObject { put("text", "⏳ +30 дн."); put("callback_data", "panel:extend_menu") }
                    })
                    add(buildJsonArray {
                        addJsonObject { put("text", "⛔ Блок / Розбл."); put("callback_data", "panel:block_menu") }
                        addJsonObject { put("text", "🗑 Видалити"); put("callback_data", "panel:del_menu") }
                    })
                }
            )
        }
        sendRawMessage(token, chatId, text, markup)
    }

    private suspend fun sendAllChannelsPanel(token: String, chatId: Long) {
        val subs = _state.value.subscriptions
        if (subs.isEmpty()) {
            val emptyMarkup = buildJsonObject {
                put(
                    "inline_keyboard",
                    buildJsonArray {
                        add(buildJsonArray {
                            addJsonObject { put("text", "➕ Додати канал"); put("callback_data", "wiz:start") }
                        })
                        add(buildJsonArray {
                            addJsonObject { put("text", "⬅️ Панель керування"); put("callback_data", "panel:home") }
                        })
                    }
                )
            }
            sendRawMessage(
                token,
                chatId,
                "📋 Усі канали (0)\n\nСписок порожній. Натисніть «➕ Додати канал», щоб активувати першу підписку.",
                emptyMarkup
            )
            return
        }
        val now = System.currentTimeMillis()
        val summary = executeOwnerCommand(AdminBotCommand.ListAll)
        val markup = buildJsonObject {
            put(
                "inline_keyboard",
                buildJsonArray {
                    subs.take(20).forEach { sub ->
                        val cbData = "act:info:${sub.id}"
                        if (cbData.toByteArray(Charsets.UTF_8).size > 64) return@forEach
                        val emoji = formatStatusEmoji(ChannelSubscriptionLogic.subscriptionStatus(sub, now))
                        val days = ChannelSubscriptionLogic.remainingDays(sub, now)
                        val labelName = sub.channelName.ifBlank { sub.expectedLink }.take(22)
                        add(buildJsonArray {
                            addJsonObject {
                                put("text", "$emoji $labelName (${days}д)")
                                put("callback_data", cbData)
                            }
                        })
                    }
                    add(buildJsonArray {
                        addJsonObject { put("text", "➕ Додати канал"); put("callback_data", "wiz:start") }
                        addJsonObject { put("text", "⬅️ Панель"); put("callback_data", "panel:home") }
                    })
                }
            )
        }
        sendRawMessage(token, chatId, "$summary\n\nНатисніть на канал нижче для керування:", markup)
    }

    private fun sendChannelInfoCard(token: String, chatId: Long, rawId: String) {
        val cleanId = rawId.trim().uppercase(Locale.ROOT)
        val sub = _state.value.subscriptions.firstOrNull { it.id == cleanId }
        if (sub == null) {
            sendRawMessage(token, chatId, "❌ ID $cleanId не знайдено.", buildBackToPanelMarkup())
            return
        }
        val now = System.currentTimeMillis()
        val st = formatStatusEmoji(ChannelSubscriptionLogic.subscriptionStatus(sub, now))
        val days = ChannelSubscriptionLogic.remainingDays(sub, now)
        val titleLine = if (sub.channelName.isNotBlank()) "Назва: ${sub.channelName}\n" else ""
        val botUser = _state.value.botUsername.trim().removePrefix("@")
        val startLine = if (botUser.isNotBlank()) "https://t.me/$botUser?start=${sub.id}" else "/start ${sub.id}"
        val accessLine = when {
            sub.boundChatId == null -> "Статус: очікує підключення"
            sub.botAdminVerified -> "Статус: ✅ активовано (читає канал)"
            else -> "Статус: ⚠️ перевірте права адміна"
        }
        val readLine = if (sub.lastReadAtMillis > 0L) {
            "Останнє читання: ${formatDateTime(sub.lastReadAtMillis)}\n"
        } else ""
        val text = "$st ${sub.id}\n" +
            "${titleLine}Посилання: ${sub.expectedLink}\n" +
            "Прив'язаний chat_id: ${sub.boundChatId ?: "очікує /start"}\n" +
            "$accessLine\n$readLine" +
            "Регіони: ${ChannelSubscriptionLogic.formatRegionsSummary(sub)}\n" +
            "До: ${formatDate(sub.expiresAtMillis)} ($days дн.)\n" +
            "Надіслано: ${sub.sentCount}\n\n" +
            "Для клієнта: /start ${sub.id}\n$startLine"

        val extData = "act:ext30:${sub.id}"
        val blkData = "act:blk:${sub.id}"
        val delData = "act:del:${sub.id}"
        val markup = buildJsonObject {
            put(
                "inline_keyboard",
                buildJsonArray {
                    if (extData.toByteArray(Charsets.UTF_8).size <= 64 && blkData.toByteArray(Charsets.UTF_8).size <= 64) {
                        add(buildJsonArray {
                            addJsonObject { put("text", "⏳ +30 дн."); put("callback_data", extData) }
                            addJsonObject {
                                put("text", if (sub.blocked) "🟢 Розбл." else "⛔ Блок")
                                put("callback_data", blkData)
                            }
                        })
                    }
                    if (delData.toByteArray(Charsets.UTF_8).size <= 64) {
                        add(buildJsonArray {
                            addJsonObject { put("text", "🗑 Видалити"); put("callback_data", delData) }
                        })
                    }
                    add(buildJsonArray {
                        addJsonObject { put("text", "⬅️ Усі канали"); put("callback_data", "panel:list") }
                        addJsonObject { put("text", "🏠 Панель"); put("callback_data", "panel:home") }
                    })
                }
            )
        }
        sendRawMessage(token, chatId, text, markup)
    }

    private fun sendChannelPicker(token: String, chatId: Long, title: String, callbackPrefix: String) {
        val subs = _state.value.subscriptions
        if (subs.isEmpty()) {
            sendRawMessage(token, chatId, "Список каналів порожній.", buildBackToPanelMarkup())
            return
        }
        val now = System.currentTimeMillis()
        val markup = buildJsonObject {
            put(
                "inline_keyboard",
                buildJsonArray {
                    subs.take(20).forEach { sub ->
                        val cbData = "$callbackPrefix${sub.id}"
                        if (cbData.toByteArray(Charsets.UTF_8).size > 64) return@forEach
                        val emoji = formatStatusEmoji(ChannelSubscriptionLogic.subscriptionStatus(sub, now))
                        val labelName = sub.channelName.ifBlank { sub.expectedLink }.take(20)
                        add(buildJsonArray {
                            addJsonObject {
                                put("text", "$emoji ${sub.id} • $labelName")
                                put("callback_data", cbData)
                            }
                        })
                    }
                    add(buildJsonArray {
                        addJsonObject { put("text", "⬅️ Назад до панелі"); put("callback_data", "panel:home") }
                    })
                }
            )
        }
        sendRawMessage(token, chatId, title, markup)
    }

    private fun buildCancelMarkup(): JsonObject = buildJsonObject {
        put(
            "inline_keyboard",
            buildJsonArray {
                add(buildJsonArray {
                    addJsonObject { put("text", "❌ Скасувати"); put("callback_data", "wiz:cancel") }
                })
            }
        )
    }

    private fun buildBackToPanelMarkup(): JsonObject = buildJsonObject {
        put(
            "inline_keyboard",
            buildJsonArray {
                add(buildJsonArray {
                    addJsonObject { put("text", "⬅️ Панель керування"); put("callback_data", "panel:home") }
                })
            }
        )
    }

    private fun answerCallbackQuery(token: String, callbackQueryId: String) {
        val payload = buildJsonObject { put("callback_query_id", callbackQueryId) }.toString()
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/answerCallbackQuery")
            .post(payload.toRequestBody(JSON_MEDIA))
            .build()
        runCatching { httpClient.newCall(req).execute().close() }
    }

    private fun resolveBotNumericId(token: String): Long {
        prefs.getString(KEY_BOT_NUMERIC_ID, "").orEmpty().toLongOrNull()?.takeIf { it > 0L }?.let { return it }
        val prefix = token.substringBefore(":").toLongOrNull()?.takeIf { it > 0L }
        if (prefix != null) {
            prefs.edit().putString(KEY_BOT_NUMERIC_ID, prefix.toString()).apply()
            return prefix
        }
        return 0L
    }

    private fun checkBotChannelAccess(token: String, chatId: Long): ChannelAccessStatus {
        val botId = resolveBotNumericId(token)
        if (botId <= 0L) return ChannelAccessStatus.READY
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/getChatMember?chat_id=$chatId&user_id=$botId")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ChannelAccessStatus.NOT_ADMIN
                val body = resp.body?.string().orEmpty()
                val member = json.parseToJsonElement(body).jsonObject["result"]?.jsonObject ?: return@use ChannelAccessStatus.NOT_ADMIN
                val status = member["status"]?.jsonPrimitive?.contentOrNull
                val canPost = member["can_post_messages"]?.jsonPrimitive?.booleanOrNull
                ChannelSubscriptionLogic.evaluateBotChannelMemberStatus(status, canPost)
            }
        }.getOrDefault(ChannelAccessStatus.NOT_ADMIN)
    }

    private fun notifyAdmin(token: String, text: String) {
        val adminChatId = _state.value.adminTelegramUserId
        if (adminChatId > 0L) {
            sendRawMessage(token, adminChatId, text)
        }
    }

    private fun buildActivationMessage(sub: ChannelSubscription): String {
        val days = ChannelSubscriptionLogic.remainingDays(sub)
        val regions = ChannelSubscriptionLogic.formatRegionsSummary(sub)
        val titleLine = if (sub.channelName.isNotBlank()) "Назва: ${sub.channelName}\n" else ""
        return "✅ Канал активовано!\n" +
            "ID: ${sub.id}\n" +
            titleLine +
            "Регіони: $regions\n" +
            "Статус: бот бачить канал і має право публікувати тривоги\n" +
            "Активно до: ${formatDate(sub.expiresAtMillis)} ($days дн.)"
    }

    private fun sendChannelActivatedMessages(
        token: String,
        sub: ChannelSubscription,
        channelChatId: Long,
        clientChatId: Long?
    ): String {
        val text = buildActivationMessage(sub)
        val postedToChannel = sendRawMessage(token, channelChatId, text)
        if (clientChatId != null && clientChatId != channelChatId) {
            sendRawMessage(token, clientChatId, text)
        }
        val adminChatId = _state.value.adminTelegramUserId
        if (adminChatId > 0L && adminChatId != clientChatId && adminChatId != channelChatId) {
            sendRawMessage(token, adminChatId, "🔔 Нове підключення!\n$text")
        }
        return if (postedToChannel) text else "$text\n(Перевірте право «Публікувати повідомлення» у боті)"
    }

    private suspend fun processBindCommand(
        rawId: String,
        chatId: Long,
        chatUsername: String?,
        chatTitle: String,
        token: String,
        notifyClientChatId: Long?,
        preVerifiedAccess: ChannelAccessStatus? = null
    ): Pair<String, Boolean> {
        val cleanId = rawId.trim().uppercase(Locale.ROOT)
        val sub = _state.value.subscriptions.firstOrNull { it.id == cleanId }
            ?: return "❌ ID $cleanId не знайдено." to false
        return when (ChannelSubscriptionLogic.isValidChannelBindMatch(sub, chatId, chatUsername)) {
            BindValidationResult.REJECTED_BLOCKED ->
                "⛔ Підписка $cleanId заблокована адміністратором." to false
            BindValidationResult.REJECTED_ALREADY_BOUND_OTHER ->
                "⛔ ID $cleanId вже прив'язано до іншого каналу. Доступ заборонено." to false
            BindValidationResult.REJECTED_LINK_MISMATCH ->
                "⛔ Посилання цього каналу не збігається з вказаним для $cleanId (${sub.expectedLink})." to false
            BindValidationResult.ALLOWED -> {
                val access = preVerifiedAccess ?: checkBotChannelAccess(token, chatId)
                if (access == ChannelAccessStatus.NOT_ADMIN) {
                    return "⚠️ Спочатку додайте цього бота адміністратором у канал «${chatTitle.ifBlank { sub.expectedLink }}» (з правом публікувати повідомлення), а потім повторіть спробу." to false
                }
                if (access == ChannelAccessStatus.MISSING_POST_RIGHT) {
                    return "⚠️ Бот вже у каналі «${chatTitle.ifBlank { sub.expectedLink }}», але увімкніть право «Публікувати повідомлення» в налаштуваннях адмінів каналу." to false
                }
                val activatedSub = sub.copy(
                    boundChatId = chatId,
                    boundTitle = chatTitle.ifBlank { sub.boundTitle },
                    botAdminVerified = true
                )
                updateSubscriptionsLocked(
                    transform = { list ->
                        list.map { item -> if (item.id == cleanId) activatedSub else item }
                    },
                    statusMsg = "Канал активовано: ${chatTitle.ifBlank { chatId.toString() }} ($cleanId)"
                )
                val msg = sendChannelActivatedMessages(
                    token = token,
                    sub = activatedSub,
                    channelChatId = chatId,
                    clientChatId = notifyClientChatId
                )
                msg to true
            }
        }
    }

    private suspend fun executeOwnerCommand(cmd: AdminBotCommand): String {
        val now = System.currentTimeMillis()
        return when (cmd) {
            is AdminBotCommand.NewChannel -> {
                val (all, oblasts, raions) = ChannelSubscriptionLogic.parseRegionTokens(cmd.rawRegions)
                val created = createSubscription(
                    rawLink = cmd.link,
                    days = cmd.days,
                    allRegions = all,
                    selectedOblastIds = oblasts,
                    selectedRaionIds = raions,
                    note = "${_state.value.priceUahPerMonth} грн/міс"
                )
                val regions = ChannelSubscriptionLogic.formatRegionsSummary(created)
                "✅ Створено підписку:\nID: ${created.id}\nКанал: ${created.expectedLink}\nТермін: ${cmd.days} дн. (до ${formatDate(created.expiresAtMillis)})\nРегіони: $regions\n\nНадішліть клієнту:\n/start ${created.id}"
            }
            is AdminBotCommand.Extend -> {
                val updated = extendSubscription(cmd.id, cmd.days)
                    ?: return "❌ ID ${cmd.id} не знайдено."
                val days = ChannelSubscriptionLogic.remainingDays(updated, now)
                "✅ Продовжено ${updated.id} на +${cmd.days} дн.\nДіє до: ${formatDate(updated.expiresAtMillis)} (залишилось $days дн.)"
            }
            is AdminBotCommand.SetBlocked -> {
                val updated = setBlocked(cmd.id, cmd.blocked)
                    ?: return "❌ ID ${cmd.id} не знайдено."
                if (cmd.blocked) "⛔ Канал ${updated.id} заблоковано. Розсилку зупинено."
                else "🟢 Канал ${updated.id} розблоковано."
            }
            is AdminBotCommand.UpdateLink -> {
                val updated = updateLink(cmd.id, cmd.link, resetBoundChat = true)
                    ?: return "❌ ID ${cmd.id} не знайдено."
                "🔗 Для ${updated.id} оновлено посилання: ${updated.expectedLink}\nСтару прив'язку chat_id скинуто. Новий канал має виконати: /start ${updated.id}"
            }
            is AdminBotCommand.UpdateRegions -> {
                val (all, oblasts, raions) = ChannelSubscriptionLogic.parseRegionTokens(cmd.rawRegions)
                val updated = updateRegions(cmd.id, all, oblasts, raions)
                    ?: return "❌ ID ${cmd.id} не знайдено."
                "🗺 Регіони для ${updated.id}: ${ChannelSubscriptionLogic.formatRegionsSummary(updated)}"
            }
            is AdminBotCommand.Info -> {
                val sub = _state.value.subscriptions.firstOrNull { it.id == cmd.id }
                    ?: return "❌ ID ${cmd.id} не знайдено."
                val st = formatStatusEmoji(ChannelSubscriptionLogic.subscriptionStatus(sub, now))
                val days = ChannelSubscriptionLogic.remainingDays(sub, now)
                val titleLine = if (sub.channelName.isNotBlank()) "Назва: ${sub.channelName}\n" else ""
                "$st ${sub.id}\n${titleLine}Посилання: ${sub.expectedLink}\nПрив'язаний chat_id: ${sub.boundChatId ?: "очікує /start"}\nРегіони: ${ChannelSubscriptionLogic.formatRegionsSummary(sub)}\nДо: ${formatDate(sub.expiresAtMillis)} ($days дн.)\nНадіслано: ${sub.sentCount}"
            }
            is AdminBotCommand.Delete -> {
                val exists = _state.value.subscriptions.any { it.id == cmd.id }
                if (!exists) return "❌ ID ${cmd.id} не знайдено."
                deleteSubscription(cmd.id)
                "🗑 Підписку ${cmd.id} видалено."
            }
            AdminBotCommand.ListAll -> {
                val subs = _state.value.subscriptions
                if (subs.isEmpty()) return "Список порожній. Натисніть «➕ Додати канал» у панелі (/panel)."
                val sb = StringBuilder()
                sb.appendLine("Канали (${subs.size}):")
                var shown = 0
                for (sub in subs) {
                    val emoji = formatStatusEmoji(ChannelSubscriptionLogic.subscriptionStatus(sub, now))
                    val days = ChannelSubscriptionLogic.remainingDays(sub, now)
                    val bindMark = if (sub.boundChatId != null) "✓" else "очік."
                    val label = sub.channelName.ifBlank { sub.expectedLink }.take(40)
                    val line = "$emoji ${sub.id} • $label • ${days}д • $bindMark\n"
                    if (sb.length + line.length > 3800) break
                    sb.append(line)
                    shown++
                }
                if (shown < subs.size) {
                    sb.append("…та ще ${subs.size - shown}")
                }
                sb.toString().trim()
            }
            is AdminBotCommand.StartWithId -> "Для клієнта: відкрити бота та надіслати /start ${cmd.id}"
            AdminBotCommand.Panel -> "Відкрийте панель: /panel"
            is AdminBotCommand.Bind -> "Для прив'язки напишіть /bind ${cmd.id} прямо у потрібному каналі (або перешліть пост із нього)."
            AdminBotCommand.Help -> """
                Надішліть /panel для кнопкової панелі!
                Швидкі команди (@${ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME}):
                /new @channel [дні] [all|київ, львівська]
                /extend ID дні
                /block ID | /unblock ID
                /link ID @new_channel
                /regions ID all|київ, бучанський
                /info ID | /list | /del ID
                Для клієнта: /start ID
            """.trimIndent()
        }
    }

    suspend fun sendTestMessage(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val token = getToken()
        if (!isValidBotToken(token)) {
            return@withContext Result.failure(IllegalStateException("Токен бота не підключено"))
        }
        val sub = _state.value.subscriptions.firstOrNull { it.id == id.uppercase(Locale.ROOT) }
            ?: return@withContext Result.failure(IllegalStateException("Підписку $id не знайдено"))
        val chatId = sub.boundChatId
            ?: return@withContext Result.failure(IllegalStateException("Канал ще не прив'язано. Напишіть /bind ${sub.id} у каналі."))
        val text = "✅ Тест каналу ${sub.id}\nРегіони: ${ChannelSubscriptionLogic.formatRegionsSummary(sub)}\nАктивно ще: ${ChannelSubscriptionLogic.remainingDays(sub)} дн."
        val ok = sendRawMessage(token, chatId, text)
        if (ok) Result.success(Unit)
        else Result.failure(IllegalStateException("Не вдалося надіслати повідомлення. Перевірте, що бот — адмін каналу."))
    }

    suspend fun broadcastAlertTransition(
        eventKey: String,
        oblastId: String,
        raionId: String?,
        regionName: String,
        isStart: Boolean,
        alertLevel: AirAlertLevel
    ) = withContext(Dispatchers.IO) {
        val curr = _state.value
        if (!curr.hasToken || !curr.autoBroadcastEnabled) return@withContext
        val token = getToken()
        if (!isValidBotToken(token)) return@withContext

        val isFreshEvent = synchronized(sentEventKeys) {
            if (!sentEventKeys.add(eventKey)) false
            else {
                if (sentEventKeys.size > 250) {
                    val iter = sentEventKeys.iterator()
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }
                true
            }
        }
        if (!isFreshEvent) return@withContext

        val now = System.currentTimeMillis()
        val targets = curr.subscriptions.filter {
            ChannelSubscriptionLogic.shouldReceiveAlert(it, oblastId, raionId, now)
        }
        if (targets.isEmpty()) return@withContext

        val text = when {
            !isStart -> "🟢 Відбій повітряної тривоги\nРегіон: $regionName"
            alertLevel == AirAlertLevel.YELLOW -> "🟡 Повітряна тривога (жовтий рівень)\nРегіон: $regionName"
            else -> "🔴 Повітряна тривога!\nРегіон: $regionName"
        }

        val sentIds = HashSet<String>()
        for (sub in targets) {
            val chatId = sub.boundChatId ?: continue
            if (sendRawMessage(token, chatId, text)) {
                sentIds.add(sub.id)
            }
        }
        if (sentIds.isNotEmpty()) {
            updateSubscriptionsLocked(
                transform = { list ->
                    list.map { item ->
                        if (item.id in sentIds) {
                            item.copy(lastSentAtMillis = now, sentCount = item.sentCount + 1)
                        } else item
                    }
                },
                statusMsg = "Надіслано «$regionName» у ${sentIds.size} кан."
            )
        }
    }

    private fun sendRawMessage(
        token: String,
        chatId: Long,
        text: String,
        replyMarkup: JsonObject? = null
    ): Boolean {
        val payload = buildJsonObject {
            put("chat_id", chatId)
            put("text", text)
            put("disable_web_page_preview", true)
            if (replyMarkup != null) put("reply_markup", replyMarkup)
        }.toString()
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendMessage")
            .post(payload.toRequestBody(JSON_MEDIA))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    val desc = runCatching {
                        json.parseToJsonElement(errBody).jsonObject["description"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull()?.replace(token, "***").orEmpty()
                    val reason = if (desc.isNotBlank()) " — $desc" else " (перевірте права адміна бота)"
                    _state.value = _state.value.copy(
                        errorMessage = "Telegram HTTP ${resp.code} для chat_id $chatId$reason"
                    )
                }
                resp.isSuccessful
            }
        }.getOrDefault(false)
    }

    private fun formatStatusEmoji(status: SubscriptionStatus): String = when (status) {
        SubscriptionStatus.ACTIVE -> "🟢"
        SubscriptionStatus.EXPIRING_SOON -> "⏳"
        SubscriptionStatus.EXPIRED -> "⌛"
        SubscriptionStatus.BLOCKED -> "⛔"
    }

    private fun formatDate(millis: Long): String =
        SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date(millis))

    private fun formatDateTime(millis: Long): String =
        SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date(millis))

    companion object {
        private const val PREFS_NAME = "abk_channel_broadcast_bot"
        private const val KEY_TOKEN = "bot_token"
        private const val KEY_BOT_USERNAME = "bot_username"
        private const val KEY_BOT_FIRST_NAME = "bot_first_name"
        private const val KEY_BOT_NUMERIC_ID = "bot_numeric_id"
        private const val KEY_ADMIN_USER_ID = "admin_tg_user_id"
        private const val KEY_AUTO_BROADCAST = "auto_broadcast"
        private const val KEY_CMD_POLLING = "cmd_polling"
        private const val KEY_PRICE_UAH = "price_uah"
        private const val KEY_SUBS_JSON = "subscriptions_json"
        private const val KEY_LAST_UPDATE_ID = "last_update_id"
        private const val KEY_LAST_STATUS = "last_status"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val TOKEN_REGEX = Regex("""^\d{6,15}:[A-Za-z0-9_-]{25,80}$""")

        fun sanitizeTokenInput(raw: String): String = raw.trim().trim('"', '\'').trim()

        fun sanitizeCustomId(raw: String): String =
            raw.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9_-]"), "").take(24)

        fun isValidBotToken(token: String): Boolean = TOKEN_REGEX.matches(sanitizeTokenInput(token))

        @Volatile
        private var INSTANCE: ChannelBroadcastBotManager? = null

        fun getInstance(context: Context): ChannelBroadcastBotManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ChannelBroadcastBotManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
