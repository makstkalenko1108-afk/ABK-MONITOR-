package com.example

import com.example.data.model.AirAlertLevel
import com.example.data.telegram.LiveAlertsFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsInUaComplianceTest {

    @Test
    fun primaryPollingIntervalRespectsOfficialSoftLimit() {
        // devs.alerts.in.ua: soft limit 8–10 req/min, hard limit 12 req/min per IP.
        val reqPerMin = 60_000.0 / LiveAlertsFetcher.MIN_ALERTS_IN_UA_INTERVAL_MS.toDouble()
        assertTrue(
            "Polling interval must stay <= 10 req/min soft limit, was $reqPerMin",
            reqPerMin <= 10.0
        )
        assertTrue(
            "Polling interval should remain responsive (>= 6 req/min), was $reqPerMin",
            reqPerMin >= 6.0
        )
    }

    @Test
    fun parseAlertsInUaJsonSupportsChangedTimestampAndEnglishTitleFallback() {
        val json = """
            {
              "alerts": [
                {
                  "id": 99,
                  "location_title": "",
                  "location_title_en": "Kyiv",
                  "location_type": "city",
                  "changed": "2026-12-25T10:15:30.000Z",
                  "alert_type": "air_raid",
                  "alert_level": "yellow",
                  "location_oblast": "м. Київ"
                }
              ]
            }
        """.trimIndent()

        val parsed = LiveAlertsFetcher.parseAlertsInUaJson(json, nowMillis = 1_700_000_000_000L)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.size)
        val alert = parsed.first()
        assertEquals("kyiv_city", alert.oblastId)
        assertEquals(AirAlertLevel.YELLOW, alert.alertLevel)
        assertEquals(LiveAlertsFetcher.parseTimestamp("2026-12-25T10:15:30.000Z"), alert.startedAtMillis)
    }

    @Test
    fun parseRetryAfterMillisHandlesSecondsDatesAndInvalidValues() {
        assertEquals(25_000L, LiveAlertsFetcher.parseRetryAfterMillis("25"))
        assertEquals(5_000L, LiveAlertsFetcher.parseRetryAfterMillis("1")) // min clamp
        assertEquals(300_000L, LiveAlertsFetcher.parseRetryAfterMillis("9999")) // max clamp
        assertNull(LiveAlertsFetcher.parseRetryAfterMillis("0"))
        assertNull(LiveAlertsFetcher.parseRetryAfterMillis(""))
        assertNull(LiveAlertsFetcher.parseRetryAfterMillis("not-a-date"))

        val now = LiveAlertsFetcher.parseTimestamp("2026-12-25T12:00:00.000Z")!!
        assertEquals(
            30_000L,
            LiveAlertsFetcher.parseRetryAfterMillis("Fri, 25 Dec 2026 12:00:30 GMT", nowMillis = now)
        )
        assertNull(
            LiveAlertsFetcher.parseRetryAfterMillis("Fri, 25 Dec 2026 11:59:50 GMT", nowMillis = now)
        )
    }

    @Test
    fun recommendedPollDelayIsBoundedAndReasonableOnColdStart() {
        val fetcher = LiveAlertsFetcher(tokenProvider = { "test_token_placeholder" })
        val initialDelay = fetcher.recommendedPollDelayMs()
        assertTrue("Initial delay should be >= 1500ms", initialDelay >= 1_500L)
        assertTrue(
            "Initial delay should be <= MIN_ALERTS_IN_UA_INTERVAL_MS",
            initialDelay <= LiveAlertsFetcher.MIN_ALERTS_IN_UA_INTERVAL_MS
        )
    }
}
