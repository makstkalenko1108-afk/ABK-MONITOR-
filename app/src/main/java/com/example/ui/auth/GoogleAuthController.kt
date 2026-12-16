package com.example.ui.auth

import java.security.MessageDigest
import java.text.Normalizer

object AdminIdentityGuard {
    const val MAIN_ADMIN_NICKNAME = "узшник"

    private val homoglyphMap: Map<Char, Char> = mapOf(
        // Latin / digit / Cyrillic visual lookalikes normalized for "узшник"
        'y' to 'у', 'u' to 'у', 'ү' to 'у', 'ў' to 'у',
        '3' to 'з', 'z' to 'з', 'ʒ' to 'з', 'ӟ' to 'з',
        'w' to 'ш', 'щ' to 'ш',
        'h' to 'н', 'n' to 'н', 'п' to 'н', 'ң' to 'н',
        'и' to 'и', 'і' to 'и', 'ї' to 'и', 'й' to 'и', '1' to 'и', '!' to 'и', 'i' to 'и', 'l' to 'и',
        'k' to 'к', 'қ' to 'к', 'к' to 'к',
        // Common Latin transliterations/spoofs mapped cautiously
        'a' to 'а', 'e' to 'е', 'o' to 'о', '0' to 'о', 'p' to 'р', 'c' to 'с', 'x' to 'х'
    )

    fun canonicalizeForSpoofCheck(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase()
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            if (ch.isWhitespace() || ch == '_' || ch == '-' || ch == '.' || ch in '\u200B'..'\u200F' || ch == '\uFEFF') {
                continue
            }
            sb.append(homoglyphMap[ch] ?: ch)
        }
        return sb.toString()
    }

    fun isReservedMainAdminNickname(raw: String): Boolean {
        val canonical = canonicalizeForSpoofCheck(raw)
        if (canonical == MAIN_ADMIN_NICKNAME) return true
        // Also block transliterated variants like "uzshnik" / "uzshnyk"
        val asciiLower = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .lowercase()
            .replace(Regex("[^a-zа-яіїєґ0-9]"), "")
        return asciiLower in setOf("uzshnik", "uzshnyk", "uzchnik", "yзшник", "y3шник", "у3шник")
    }

    fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
