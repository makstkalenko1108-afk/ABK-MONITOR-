package com.example.data.telegram

import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import kotlinx.serialization.Serializable
import java.security.SecureRandom
import java.util.Locale

@Serializable
data class ChannelSubscription(
    val id: String,
    val channelName: String = "",
    val expectedLink: String,
    val expectedUsername: String = "",
    val boundChatId: Long? = null,
    val boundTitle: String = "",
    val allRegions: Boolean = true,
    val selectedOblastIds: Set<String> = emptySet(),
    val selectedRaionIds: Set<String> = emptySet(),
    val expiresAtMillis: Long,
    val blocked: Boolean = false,
    val note: String = "15 грн/міс",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastSentAtMillis: Long = 0L,
    val sentCount: Int = 0,
    val botAdminVerified: Boolean = false,
    val lastReadAtMillis: Long = 0L,
    val lastReadSnippet: String = ""
)

enum class ChannelAccessStatus {
    READY,
    MISSING_POST_RIGHT,
    NOT_ADMIN
}

enum class AdminWizardStep {
    WAIT_ID,
    WAIT_CHANNEL_NAME,
    WAIT_LINK,
    WAIT_DAYS,
    WAIT_REGIONS
}

data class AdminWizardState(
    val step: AdminWizardStep = AdminWizardStep.WAIT_ID,
    val id: String = "",
    val channelName: String = "",
    val link: String = "",
    val days: Int = 30
)

enum class SubscriptionStatus {
    ACTIVE,
    EXPIRING_SOON,
    EXPIRED,
    BLOCKED
}

enum class BindValidationResult {
    ALLOWED,
    REJECTED_BLOCKED,
    REJECTED_LINK_MISMATCH,
    REJECTED_ALREADY_BOUND_OTHER
}

sealed interface AdminBotCommand {
    data class NewChannel(val link: String, val days: Int, val rawRegions: String) : AdminBotCommand
    data class Extend(val id: String, val days: Int) : AdminBotCommand
    data class SetBlocked(val id: String, val blocked: Boolean) : AdminBotCommand
    data class UpdateLink(val id: String, val link: String) : AdminBotCommand
    data class UpdateRegions(val id: String, val rawRegions: String) : AdminBotCommand
    data class Info(val id: String) : AdminBotCommand
    data class Delete(val id: String) : AdminBotCommand
    data class Bind(val id: String) : AdminBotCommand
    data class StartWithId(val id: String) : AdminBotCommand
    data object Panel : AdminBotCommand
    data object ListAll : AdminBotCommand
    data object Help : AdminBotCommand
}

data class ChannelBroadcastBotState(
    val hasToken: Boolean = false,
    val usingSecretsToken: Boolean = false,
    val botUsername: String = "",
    val botFirstName: String = "",
    val allowedAdminUsername: String = ChannelSubscriptionLogic.ALLOWED_ADMIN_USERNAME,
    val adminTelegramUserId: Long = 0L,
    val autoBroadcastEnabled: Boolean = true,
    val commandPollingEnabled: Boolean = true,
    val priceUahPerMonth: Int = 15,
    val subscriptions: List<ChannelSubscription> = emptyList(),
    val lastPollMillis: Long = 0L,
    val lastStatusMessage: String? = null,
    val errorMessage: String? = null,
    val isBusy: Boolean = false
)

object ChannelSubscriptionLogic {
    const val ALLOWED_ADMIN_USERNAME = "nevestk1"
    const val DAY_MS = 24L * 60L * 60L * 1000L
    const val EXPIRING_SOON_MS = 3L * DAY_MS
    private const val ID_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val rng = SecureRandom()

    /**
     * Strictly allows subscription management and extensions ONLY for @nevestk1.
     * Once their numeric Telegram user_id is pinned on first verified command,
     * both username and numeric ID must match.
     */
    fun isAuthorizedBotAdmin(
        senderUsername: String?,
        senderUserId: Long,
        pinnedAdminUserId: Long
    ): Boolean {
        val cleanUser = senderUsername?.trim()?.removePrefix("@")?.lowercase(Locale.ROOT).orEmpty()
        if (cleanUser != ALLOWED_ADMIN_USERNAME) return false
        if (pinnedAdminUserId > 0L && senderUserId != pinnedAdminUserId) return false
        return senderUserId > 0L
    }

    fun generateSubscriptionId(existingIds: Set<String>): String {
        repeat(40) {
            val suffix = buildString(4) {
                repeat(4) { append(ID_ALPHABET[rng.nextInt(ID_ALPHABET.length)]) }
            }
            val candidate = "ABK-$suffix"
            if (candidate !in existingIds) return candidate
        }
        return "ABK-${(System.currentTimeMillis() % 100_000L).toString().padStart(5, '0')}"
    }

    /**
     * Normalizes user-supplied channel reference (@name, t.me/name, https://t.me/+invite).
     */
    fun normalizeChannelLink(raw: String): String {
        val trimmed = raw.trim().removeSuffix("/")
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("https://t.me/", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://t.me/", ignoreCase = true) -> "https://" + trimmed.removePrefix("http://")
            trimmed.startsWith("t.me/", ignoreCase = true) -> "https://$trimmed"
            trimmed.startsWith("@") -> "@${trimmed.removePrefix("@").trim()}"
            else -> "@$trimmed"
        }
    }

    /**
     * Extracts lowercase public @username from a Telegram link if present.
     * Returns empty string for private invite links (t.me/+..., t.me/joinchat/..., t.me/c/...).
     */
    fun extractChannelUsername(raw: String): String {
        val trimmed = raw.trim().removeSuffix("/")
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("@")) {
            val candidate = trimmed.removePrefix("@").substringBefore("/").substringBefore("?").trim()
            return if (isValidUsername(candidate)) candidate.lowercase(Locale.ROOT) else ""
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        val afterHost = when {
            lower.contains("t.me/s/") -> trimmed.substringAfter("/s/").substringBefore("/").substringBefore("?")
            lower.contains("t.me/+") || lower.contains("t.me/joinchat/") || lower.contains("t.me/c/") -> return ""
            lower.contains("t.me/") -> trimmed.substringAfter("t.me/").substringBefore("/").substringBefore("?")
            !trimmed.contains("/") && !trimmed.contains(" ") -> trimmed
            else -> return ""
        }
        return if (isValidUsername(afterHost)) afterHost.lowercase(Locale.ROOT) else ""
    }

    private fun isValidUsername(name: String): Boolean {
        if (name.length !in 4..32) return false
        return name.all { it.isLetterOrDigit() || it == '_' }
    }

    fun isValidChannelBindMatch(
        sub: ChannelSubscription,
        chatId: Long,
        chatUsername: String?
    ): BindValidationResult {
        if (sub.blocked) return BindValidationResult.REJECTED_BLOCKED
        if (sub.boundChatId != null && sub.boundChatId != chatId) {
            return BindValidationResult.REJECTED_ALREADY_BOUND_OTHER
        }
        if (sub.expectedUsername.isNotBlank()) {
            val actual = chatUsername?.trim()?.removePrefix("@")?.lowercase(Locale.ROOT).orEmpty()
            if (actual.isBlank() || actual != sub.expectedUsername.lowercase(Locale.ROOT)) {
                return BindValidationResult.REJECTED_LINK_MISMATCH
            }
        }
        return BindValidationResult.ALLOWED
    }

    fun evaluateBotChannelMemberStatus(status: String?, canPostMessages: Boolean?): ChannelAccessStatus {
        val clean = status?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when (clean) {
            "creator" -> ChannelAccessStatus.READY
            "administrator" -> if (canPostMessages == false) {
                ChannelAccessStatus.MISSING_POST_RIGHT
            } else {
                ChannelAccessStatus.READY
            }
            else -> ChannelAccessStatus.NOT_ADMIN
        }
    }

    fun subscriptionStatus(sub: ChannelSubscription, nowMillis: Long = System.currentTimeMillis()): SubscriptionStatus {
        if (sub.blocked) return SubscriptionStatus.BLOCKED
        val remaining = sub.expiresAtMillis - nowMillis
        return when {
            remaining <= 0L -> SubscriptionStatus.EXPIRED
            remaining <= EXPIRING_SOON_MS -> SubscriptionStatus.EXPIRING_SOON
            else -> SubscriptionStatus.ACTIVE
        }
    }

    fun remainingDays(sub: ChannelSubscription, nowMillis: Long = System.currentTimeMillis()): Long {
        val diff = sub.expiresAtMillis - nowMillis
        if (diff <= 0L) return 0L
        return ((diff + DAY_MS - 1L) / DAY_MS).coerceAtLeast(1L)
    }

    fun computeExtendedExpiry(currentExpiryMillis: Long, addDays: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val base = maxOf(currentExpiryMillis, nowMillis)
        return base + addDays.coerceAtLeast(1) * DAY_MS
    }

    fun shouldReceiveAlert(
        sub: ChannelSubscription,
        oblastId: String,
        raionId: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (sub.blocked) return false
        if (sub.boundChatId == null) return false
        if (nowMillis >= sub.expiresAtMillis) return false
        if (sub.allRegions) return true
        if (raionId != null && raionId in sub.selectedRaionIds) return true
        return oblastId in sub.selectedOblastIds
    }

    /**
     * Parses "all" / "вся" / "все" or comma/space-separated oblast/raion names into IDs.
     */
    fun parseRegionTokens(raw: String): Triple<Boolean, Set<String>, Set<String>> {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
        if (cleaned.isBlank() || cleaned == "all" || cleaned == "все" || cleaned == "всі" || cleaned == "вся" || cleaned == "україна" || cleaned == "украина") {
            return Triple(true, emptySet(), emptySet())
        }
        val tokens = cleaned.split(",", ";").map { it.trim() }.filter { it.isNotBlank() }
        val oblastIds = LinkedHashSet<String>()
        val raionIds = LinkedHashSet<String>()

        for (token in tokens) {
            val norm = token
                .replace('’', '\'')
                .replace('ʼ', '\'')
                .replace(" область", "")
                .replace(" обл.", "")
                .replace(" обл", "")
                .replace(" район", "")
                .replace(" р-н", "")
                .trim()
            if (norm.isBlank()) continue
            if (norm == "київ" || norm == "киев" || norm == "м. київ" || norm == "г. киев") {
                oblastIds.add("kyiv_city")
                continue
            }
            val matchedRaion = RaionBoundariesData.raions.firstOrNull { r ->
                r.id.equals(norm, ignoreCase = true) ||
                    r.aliases.any { it.lowercase(Locale.ROOT).replace('’', '\'').contains(norm) || norm.contains(it.lowercase(Locale.ROOT).replace('’', '\'')) }
            }
            val matchedOblast = OblastPolygonsData.oblasts.firstOrNull { ob ->
                ob.id.equals(norm, ignoreCase = true) ||
                    (ob.id != "kyiv_city" && ob.aliases.any { it.lowercase(Locale.ROOT).replace('’', '\'').contains(norm) })
            }
            if (matchedOblast != null && !token.contains("район") && !token.contains("р-н")) {
                oblastIds.add(matchedOblast.id)
            } else if (matchedRaion != null) {
                raionIds.add(matchedRaion.id)
            } else if (matchedOblast != null) {
                oblastIds.add(matchedOblast.id)
            }
        }
        return if (oblastIds.isEmpty() && raionIds.isEmpty()) {
            Triple(true, emptySet(), emptySet())
        } else {
            Triple(false, oblastIds, raionIds)
        }
    }

    fun formatRegionsSummary(sub: ChannelSubscription): String {
        if (sub.allRegions) return "Вся Україна"
        val names = mutableListOf<String>()
        sub.selectedOblastIds.forEach { oid ->
            OblastPolygonsData.findOblastById(oid)?.nameUk?.let { names.add(it) }
        }
        sub.selectedRaionIds.forEach { rid ->
            RaionBoundariesData.findRaionById(rid)?.nameUk?.let { names.add(it) }
        }
        return if (names.isEmpty()) "Вся Україна" else names.joinToString(", ")
    }

    /**
     * Parses admin and channel-bind Telegram commands (supports /cmd@botname).
     */
    fun parseAdminCommand(rawText: String): AdminBotCommand? {
        val trimmed = rawText.trim()
        if (!trimmed.startsWith("/")) return null
        val firstSpace = trimmed.indexOfFirst { it.isWhitespace() }
        val rawCmd = if (firstSpace == -1) trimmed else trimmed.substring(0, firstSpace)
        val cmd = rawCmd.substringBefore("@").lowercase(Locale.ROOT)
        val rest = if (firstSpace == -1) "" else trimmed.substring(firstSpace).trim()
        val parts = if (rest.isBlank()) emptyList() else rest.split(Regex("\\s+"))

        return when (cmd) {
            "/new" -> {
                if (parts.isEmpty()) return null
                val link = parts[0]
                val maybeDays = parts.getOrNull(1)?.toIntOrNull()
                val days = maybeDays?.coerceIn(1, 3650) ?: 30
                val regionsStartIdx = if (maybeDays != null) 2 else 1
                val rawRegions = if (parts.size > regionsStartIdx) {
                    parts.drop(regionsStartIdx).joinToString(" ")
                } else "all"
                AdminBotCommand.NewChannel(link = link, days = days, rawRegions = rawRegions)
            }
            "/extend", "/add" -> {
                if (parts.size < 2) return null
                val days = parts[1].toIntOrNull()?.coerceIn(1, 3650) ?: return null
                AdminBotCommand.Extend(id = parts[0].uppercase(Locale.ROOT), days = days)
            }
            "/block", "/ban" -> {
                if (parts.isEmpty()) return null
                AdminBotCommand.SetBlocked(id = parts[0].uppercase(Locale.ROOT), blocked = true)
            }
            "/unblock", "/unban" -> {
                if (parts.isEmpty()) return null
                AdminBotCommand.SetBlocked(id = parts[0].uppercase(Locale.ROOT), blocked = false)
            }
            "/link" -> {
                if (parts.size < 2) return null
                AdminBotCommand.UpdateLink(id = parts[0].uppercase(Locale.ROOT), link = parts[1])
            }
            "/regions", "/region" -> {
                if (parts.size < 2) return null
                val id = parts[0].uppercase(Locale.ROOT)
                val rawRegions = rest.substringAfter(parts[0]).trim().ifBlank { "all" }
                AdminBotCommand.UpdateRegions(id = id, rawRegions = rawRegions)
            }
            "/info" -> {
                if (parts.isEmpty()) return null
                AdminBotCommand.Info(id = parts[0].uppercase(Locale.ROOT))
            }
            "/del", "/delete" -> {
                if (parts.isEmpty()) return null
                AdminBotCommand.Delete(id = parts[0].uppercase(Locale.ROOT))
            }
            "/bind" -> {
                if (parts.isEmpty()) return null
                AdminBotCommand.Bind(id = parts[0].uppercase(Locale.ROOT))
            }
            "/list" -> AdminBotCommand.ListAll
            "/panel", "/menu" -> AdminBotCommand.Panel
            "/start" -> if (parts.isNotEmpty()) {
                AdminBotCommand.StartWithId(id = parts[0].uppercase(Locale.ROOT))
            } else {
                AdminBotCommand.Panel
            }
            "/help" -> AdminBotCommand.Help
            else -> null
        }
    }
}
