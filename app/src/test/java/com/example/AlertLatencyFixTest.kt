package com.example

import com.example.alerts.AirAlertController
import com.example.data.telegram.LiveAlertsFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertLatencyFixTest {

    @Test
    fun fallbackIntervalIsFastWhilePrimaryRespectsSoftLimit() {
        assertEquals(2_500L, LiveAlertsFetcher.MIN_FALLBACK_INTERVAL_MS)
        assertTrue(
            "Fallback interval should be significantly faster than primary",
            LiveAlertsFetcher.MIN_FALLBACK_INTERVAL_MS < LiveAlertsFetcher.MIN_ALERTS_IN_UA_INTERVAL_MS
        )
        val primaryReqPerMin = 60_000.0 / LiveAlertsFetcher.MIN_ALERTS_IN_UA_INTERVAL_MS.toDouble()
        assertTrue("Primary must stay <= 10 req/min", primaryReqPerMin <= 10.0)
    }

    @Test
    fun fallbackWithoutTokenUsesFastColdStartDelay() {
        val fetcher = LiveAlertsFetcher(tokenProvider = { "" })
        assertFalse(fetcher.isPrimaryEligible(System.currentTimeMillis()))
        assertEquals(1_000L, fetcher.recommendedPollDelayMs())
    }

    @Test
    fun primaryEligibilityRejectsPlaceholderTokensAndAcceptsRealTokens() {
        val placeholderFetcher = LiveAlertsFetcher(tokenProvider = { "ALERTS_IN_UA_TOKEN_DEFAULT_VALUE" })
        assertFalse(placeholderFetcher.isPrimaryEligible(10_000L))

        val validFetcher = LiveAlertsFetcher(tokenProvider = { "sample_valid_token_abc" })
        assertTrue(validFetcher.isPrimaryEligible(10_000L))
    }

    @Test
    fun fallbackConditionalHeadersExpireToPreventStaleCdn304s() {
        val fetcher = LiveAlertsFetcher(tokenProvider = { "" })
        val now = 100_000L

        assertFalse(fetcher.shouldSendFallbackConditionalHeaders(lastFull200Millis = 0L, nowMillis = now))
        assertTrue(
            fetcher.shouldSendFallbackConditionalHeaders(
                lastFull200Millis = now - 4_000L,
                nowMillis = now
            )
        )
        assertFalse(
            fetcher.shouldSendFallbackConditionalHeaders(
                lastFull200Millis = now - LiveAlertsFetcher.FALLBACK_CONDITIONAL_MAX_AGE_MS,
                nowMillis = now
            )
        )
        assertFalse(
            fetcher.shouldSendFallbackConditionalHeaders(
                lastFull200Millis = now - 25_000L,
                nowMillis = now
            )
        )
    }

    @Test
    fun notModifiedFastPathNeverFreezesPendingClearConfirmations() {
        // Real network 304 while a region awaits its 2nd clear confirmation poll MUST reconcile.
        assertFalse(
            AirAlertController.shouldSkipNotModifiedReconcile(
                notModified = true,
                fromNetwork = true,
                hasAlertBaseline = true,
                missingLocalAlerts = false,
                hasExpiredEarly = false,
                hasPendingClears = true
            )
        )
        // Real network 304 with no pending clears and healthy baseline can safely skip.
        assertTrue(
            AirAlertController.shouldSkipNotModifiedReconcile(
                notModified = true,
                fromNetwork = true,
                hasAlertBaseline = true,
                missingLocalAlerts = false,
                hasExpiredEarly = false,
                hasPendingClears = false
            )
        )
        // Local throttle cache hit MUST NOT advance clear confirmations.
        assertTrue(
            AirAlertController.shouldSkipNotModifiedReconcile(
                notModified = true,
                fromNetwork = false,
                hasAlertBaseline = true,
                missingLocalAlerts = false,
                hasExpiredEarly = false,
                hasPendingClears = true
            )
        )
        // Missing baseline, missing local alerts, or expired early alerts MUST reconcile.
        assertFalse(
            AirAlertController.shouldSkipNotModifiedReconcile(
                notModified = true,
                fromNetwork = true,
                hasAlertBaseline = false,
                missingLocalAlerts = false,
                hasExpiredEarly = false,
                hasPendingClears = false
            )
        )
        assertFalse(
            AirAlertController.shouldSkipNotModifiedReconcile(
                notModified = true,
                fromNetwork = true,
                hasAlertBaseline = true,
                missingLocalAlerts = true,
                hasExpiredEarly = false,
                hasPendingClears = false
            )
        )
        assertFalse(
            AirAlertController.shouldSkipNotModifiedReconcile(
                notModified = true,
                fromNetwork = true,
                hasAlertBaseline = true,
                missingLocalAlerts = false,
                hasExpiredEarly = true,
                hasPendingClears = false
            )
        )
    }
}
