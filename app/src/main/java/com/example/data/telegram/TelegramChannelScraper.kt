package com.example.data.telegram

import com.example.data.model.ChannelSyncStatus
import com.example.data.model.TelegramChannelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ScrapedPost(
    val id: String,
    val channelUsername: String,
    val channelTitle: String,
    val text: String,
    val timestampMillis: Long,
    val replyToPostId: String? = null
)

data class ChannelScrapeResult(
    val username: String,
    val status: ChannelSyncStatus,
    val posts: List<ScrapedPost>,
    val latencyMs: Long
)

class TelegramChannelScraper {

    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    private val etagByUrl = ConcurrentHashMap<String, String>()
    private val lastModifiedByUrl = ConcurrentHashMap<String, String>()
    private val cachedPageByUrl = ConcurrentHashMap<String, ParsedHtmlPage>()
    private val failureCountByUser = ConcurrentHashMap<String, Int>()
    private val backoffUntilByUser = ConcurrentHashMap<String, Long>()

    private val postAttrRegex = Regex("""data-post="([^"]+)"""")
    private val datetimeRegex = Regex("""datetime="([^"]+)"""")
    private val replyTagRegex = Regex("""<a\b[^>]*tgme_widget_message_reply[^>]*>""", RegexOption.IGNORE_CASE)
    private val hrefTelegramRegex = Regex("""href="(?:https?://t\.me)?/([^"?#\s]+)"""", RegexOption.IGNORE_CASE)
    private val textDivStartRegex = Regex("""<div class="tgme_widget_message_text[^"]*"[^>]*>""")
    private val titleRegex = Regex(
        """<div class="tgme_channel_info_header_title"[^>]*><span[^>]*>([\s\S]*?)</span>""",
        RegexOption.MULTILINE
    )

    companion object {
        private const val MAX_CACHE_ENTRIES = 128
        private val htmlTagRegex = Regex("<[^>]+>")
        private val brRegex = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
        private val numericEntityRegex = Regex("&#(\\d+);")
        private val hexEntityRegex = Regex("&#x([0-9a-fA-F]+);")
        private val whitespaceCollapseRegex = Regex("\\s{2,}")

        private val isoPatterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssZ"
        )

        private val isoFormatters = ThreadLocal.withInitial {
            isoPatterns.map { pattern ->
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
            }
        }

        /**
         * Adaptive exponential backoff for repeatedly unreachable/404 channels so they
         * do not stall active monitoring channels behind 4.5s timeouts every poll cycle.
         */
        internal fun computeBackoffMs(consecutiveFailures: Int): Long = when {
            consecutiveFailures <= 1 -> 0L
            consecutiveFailures == 2 -> 20_000L
            consecutiveFailures == 3 -> 60_000L
            else -> 180_000L
        }

        internal fun cleanHtml(raw: String): String {
            val withBreaks = brRegex.replace(raw, "\n")
            val stripped = htmlTagRegex.replace(withBreaks, " ")
            var decoded = stripped
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&#39;", "'")
                .replace("&#039;", "'")
                .replace("&lsquo;", "'")
                .replace("&rsquo;", "'")
                .replace("&laquo;", "«")
                .replace("&raquo;", "»")
                .replace("&mdash;", "—")
                .replace("&ndash;", "–")
                .replace("&hellip;", "…")
            decoded = hexEntityRegex.replace(decoded) { m ->
                m.groupValues[1].toIntOrNull(16)?.let { code ->
                    if (code in 32..65535) code.toChar().toString() else ""
                } ?: ""
            }
            decoded = numericEntityRegex.replace(decoded) { m ->
                m.groupValues[1].toIntOrNull()?.let { code ->
                    if (code in 32..65535) code.toChar().toString() else ""
                } ?: ""
            }
            return decoded.lines()
                .joinToString("\n") { it.trim().replace(whitespaceCollapseRegex, " ") }
                .trim()
        }
    }

    suspend fun scrapeChannels(channels: List<TelegramChannelInfo>): List<ChannelScrapeResult> =
        coroutineScope {
            val semaphore = Semaphore(12)
            val now = System.currentTimeMillis()
            val prioritized = channels.sortedByDescending { it.reliabilityWeight }
            prioritized.map { ch ->
                async(Dispatchers.IO) {
                    val cleanUser = ch.username.lowercase().removePrefix("@").trim()
                    val backoffUntil = backoffUntilByUser[cleanUser] ?: 0L
                    if (now < backoffUntil && cleanUser != "ukrainealarmsignal" && cleanUser != "contact_monitor") {
                        return@async ChannelScrapeResult(
                            username = cleanUser,
                            status = ChannelSyncStatus.ERROR,
                            posts = emptyList(),
                            latencyMs = 0L
                        )
                    }
                    semaphore.withPermit {
                        val result = withTimeoutOrNull(4_500L) {
                            scrapeSingle(ch)
                        } ?: ChannelScrapeResult(
                            username = cleanUser,
                            status = ChannelSyncStatus.ERROR,
                            posts = emptyList(),
                            latencyMs = 4_500L
                        )
                        recordChannelHealth(cleanUser, result.status)
                        result
                    }
                }
            }.map { it.await() }
        }

    /**
     * Lightweight single-page parallel fetch for dedicated air-raid alert channels.
     * Always reads only page 1 (newest posts, zero pagination) so early pre-alerts
     * land in < 500ms without waiting on slower regional target channels.
     */
    suspend fun fetchFastAlertChannels(
        usernames: List<String>,
        maxPostsPerChannel: Int = 15
    ): List<ScrapedPost> = coroutineScope {
        val now = System.currentTimeMillis()
        usernames.distinct().map { raw ->
            async(Dispatchers.IO) {
                val cleanUser = raw.lowercase().removePrefix("@").trim()
                val backoffUntil = backoffUntilByUser[cleanUser] ?: 0L
                if (now < backoffUntil) return@async emptyList()
                val page = withTimeoutOrNull(2_800L) {
                    runCatching {
                        fetchAndParsePage("https://t.me/s/$cleanUser", cleanUser, "@$cleanUser")
                    }.getOrNull()
                }
                if (page == null || page.status == ChannelSyncStatus.ERROR) {
                    recordChannelHealth(cleanUser, ChannelSyncStatus.ERROR)
                    emptyList()
                } else {
                    recordChannelHealth(cleanUser, page.status)
                    page.posts.sortedBy { it.timestampMillis }.takeLast(maxPostsPerChannel)
                }
            }
        }.flatMap { it.await() }
    }

    private fun recordChannelHealth(cleanUser: String, status: ChannelSyncStatus) {
        if (status == ChannelSyncStatus.ERROR) {
            val fails = (failureCountByUser[cleanUser] ?: 0) + 1
            failureCountByUser[cleanUser] = fails
            val backoffMs = computeBackoffMs(fails)
            if (backoffMs > 0L) {
                backoffUntilByUser[cleanUser] = System.currentTimeMillis() + backoffMs
            }
        } else {
            failureCountByUser.remove(cleanUser)
            backoffUntilByUser.remove(cleanUser)
        }
    }

    private fun trimCachesIfNeeded() {
        if (cachedPageByUrl.size > MAX_CACHE_ENTRIES) {
            cachedPageByUrl.keys.take(cachedPageByUrl.size - MAX_CACHE_ENTRIES / 2).forEach {
                cachedPageByUrl.remove(it)
                etagByUrl.remove(it)
                lastModifiedByUrl.remove(it)
            }
        }
    }

    private data class ParsedHtmlPage(
        val channelTitle: String,
        val status: ChannelSyncStatus,
        val posts: List<ScrapedPost>,
        val minNumericId: Long?
    )

    suspend fun scrapeSingle(channel: TelegramChannelInfo): ChannelScrapeResult =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val cleanUser = channel.username.lowercase().removePrefix("@").trim()
            val baseUrl = "https://t.me/s/$cleanUser"
            try {
                val firstPage = fetchAndParsePage(baseUrl, cleanUser, channel.title)
                if (firstPage.status == ChannelSyncStatus.ERROR) {
                    return@withContext ChannelScrapeResult(
                        username = cleanUser,
                        status = ChannelSyncStatus.ERROR,
                        posts = emptyList(),
                        latencyMs = System.currentTimeMillis() - start
                    )
                }

                val combinedById = LinkedHashMap<String, ScrapedPost>()
                firstPage.posts.forEach { combinedById[it.id] = it }

                // Paginate older messages for authoritative @UkraineAlarmSignal so long-running oblast/raion alerts are never missed
                if (cleanUser == "ukrainealarmsignal") {
                    var beforeId = firstPage.minNumericId
                    val cutoff24h = System.currentTimeMillis() - 24 * 60 * 60_000L
                    var page = 1
                    while (beforeId != null && beforeId > 1L && page < 4) {
                        val oldestSoFar = combinedById.values.minOfOrNull { it.timestampMillis } ?: Long.MAX_VALUE
                        if (oldestSoFar < cutoff24h) break
                        val older = fetchAndParsePage("$baseUrl?before=$beforeId", cleanUser, firstPage.channelTitle)
                        if (older.posts.isEmpty()) break
                        var addedAny = false
                        for (p in older.posts) {
                            if (!combinedById.containsKey(p.id)) {
                                combinedById[p.id] = p
                                addedAny = true
                            }
                        }
                        if (!addedAny || older.minNumericId == null || older.minNumericId >= beforeId) break
                        beforeId = older.minNumericId
                        page++
                    }
                }

                val maxPosts = if (cleanUser == "ukrainealarmsignal") 95 else 24
                val finalPosts = combinedById.values
                    .sortedBy { it.timestampMillis }
                    .takeLast(maxPosts)

                ChannelScrapeResult(
                    username = cleanUser,
                    status = if (finalPosts.isNotEmpty()) ChannelSyncStatus.ONLINE else firstPage.status,
                    posts = finalPosts,
                    latencyMs = System.currentTimeMillis() - start
                )
            } catch (_: Exception) {
                ChannelScrapeResult(
                    username = cleanUser,
                    status = ChannelSyncStatus.ERROR,
                    posts = emptyList(),
                    latencyMs = System.currentTimeMillis() - start
                )
            }
        }

    private fun fetchAndParsePage(
        url: String,
        cleanUser: String,
        fallbackTitle: String
    ): ParsedHtmlPage {
        val builder = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept-Language", "uk-UA,uk;q=0.9,ru-RU;q=0.8,en;q=0.7")
            .header("Cache-Control", "no-cache")
        etagByUrl[url]?.let { builder.header("If-None-Match", it) }
        lastModifiedByUrl[url]?.let { builder.header("If-Modified-Since", it) }

        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 304) {
                cachedPageByUrl[url]?.let { return it }
            }
            if (!response.isSuccessful) {
                return ParsedHtmlPage(fallbackTitle, ChannelSyncStatus.ERROR, emptyList(), null)
            }
            response.header("ETag")?.let { etagByUrl[url] = it }
            response.header("Last-Modified")?.let { lastModifiedByUrl[url] = it }
            val html = response.body?.string().orEmpty()
            if (html.isBlank() || !html.contains("tgme_widget_message")) {
                val isChannelPage = html.contains("tgme_channel_info") || html.contains("tgme_page_title")
                return ParsedHtmlPage(
                    channelTitle = fallbackTitle,
                    status = if (isChannelPage) ChannelSyncStatus.QUIET else ChannelSyncStatus.ERROR,
                    posts = emptyList(),
                    minNumericId = null
                )
            }

            val parsedTitle = titleRegex.find(html)?.groupValues?.getOrNull(1)
                ?.let { cleanHtml(it) }
                ?.takeIf { it.isNotBlank() }
                ?: fallbackTitle

            val chunks = html.split("""<div class="tgme_widget_message_wrap""")
            var minId: Long? = null
            val posts = chunks.drop(1).mapNotNull { chunk ->
                val postId = postAttrRegex.find(chunk)?.groupValues?.getOrNull(1) ?: return@mapNotNull null
                val numId = postId.substringAfterLast('/').toLongOrNull()
                val currentMin = minId
                if (numId != null && (currentMin == null || numId < currentMin)) {
                    minId = numId
                }
                val rawHtml = extractMessageTextHtml(chunk) ?: return@mapNotNull null
                val isoDate = datetimeRegex.find(chunk)?.groupValues?.getOrNull(1) ?: return@mapNotNull null
                val replyToId = replyTagRegex.find(chunk)?.value
                    ?.let { tag -> hrefTelegramRegex.find(tag)?.groupValues?.getOrNull(1) }
                    ?.removePrefix("s/")
                    ?.trim()
                    ?.takeIf { it.contains('/') }
                val text = cleanHtml(rawHtml)
                val ts = parseIsoTimestamp(isoDate)
                if (text.isBlank() || ts <= 0L) null
                else ScrapedPost(
                    id = postId,
                    channelUsername = cleanUser,
                    channelTitle = parsedTitle,
                    text = text,
                    timestampMillis = ts,
                    replyToPostId = replyToId
                )
            }
            val page = ParsedHtmlPage(
                channelTitle = parsedTitle,
                status = if (posts.isNotEmpty()) ChannelSyncStatus.ONLINE else ChannelSyncStatus.QUIET,
                posts = posts,
                minNumericId = minId
            )
            cachedPageByUrl[url] = page
            trimCachesIfNeeded()
            return page
        }
    }

    private fun extractMessageTextHtml(chunk: String): String? {
        val startMatch = textDivStartRegex.find(chunk) ?: return null
        val contentStart = startMatch.range.last + 1
        var depth = 1
        var idx = contentStart
        while (idx < chunk.length && depth > 0) {
            val nextOpen = chunk.indexOf("<div", idx, ignoreCase = true)
            val nextClose = chunk.indexOf("</div>", idx, ignoreCase = true)
            if (nextClose < 0) break
            if (nextOpen in 0 until nextClose) {
                depth++
                idx = nextOpen + 4
            } else {
                depth--
                if (depth == 0) {
                    return chunk.substring(contentStart, nextClose)
                }
                idx = nextClose + 6
            }
        }
        return null
    }

    private fun parseIsoTimestamp(iso: String): Long {
        val formatters = isoFormatters.get() ?: return System.currentTimeMillis()
        for (sdf in formatters) {
            try {
                val parsed = sdf.parse(iso)?.time
                if (parsed != null) return parsed
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis()
    }
}
