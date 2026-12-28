package com.example

import com.example.data.telegram.AdminBotCommand
import com.example.data.telegram.AdminWizardStep
import com.example.data.telegram.BindValidationResult
import com.example.data.telegram.ChannelSubscription
import com.example.data.telegram.ChannelSubscriptionLogic
import com.example.data.telegram.SubscriptionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelBroadcastBotTest {

    @Test
    fun linkNormalizationAndUsernameExtractionHandlePublicAndPrivateLinks() {
        assertEquals("@kyiv_alerts", ChannelSubscriptionLogic.normalizeChannelLink("kyiv_alerts"))
        assertEquals("https://t.me/kyiv_alerts", ChannelSubscriptionLogic.normalizeChannelLink("t.me/kyiv_alerts/"))
        assertEquals("kyiv_alerts", ChannelSubscriptionLogic.extractChannelUsername("@Kyiv_Alerts"))
        assertEquals("kyiv_alerts", ChannelSubscriptionLogic.extractChannelUsername("https://t.me/s/kyiv_alerts?foo=1"))
        assertEquals("", ChannelSubscriptionLogic.extractChannelUsername("https://t.me/+AbCdEfGhIj123"))
        assertEquals("", ChannelSubscriptionLogic.extractChannelUsername("https://t.me/joinchat/AAAA123"))
    }

    @Test
    fun antiHijackBindValidationProtectsAgainstWrongChannelAndBlockedId() {
        val now = 1_700_000_000_000L
        val publicSub = ChannelSubscription(
            id = "ABK-1042",
            expectedLink = "@kyiv_alerts",
            expectedUsername = "kyiv_alerts",
            expiresAtMillis = now + 30L * ChannelSubscriptionLogic.DAY_MS
        )
        // Wrong username rejected
        assertEquals(
            BindValidationResult.REJECTED_LINK_MISMATCH,
            ChannelSubscriptionLogic.isValidChannelBindMatch(publicSub, -100111L, "fake_channel")
        )
        // Matching username allowed
        assertEquals(
            BindValidationResult.ALLOWED,
            ChannelSubscriptionLogic.isValidChannelBindMatch(publicSub, -100111L, "Kyiv_Alerts")
        )
        // Once bound to -100111, another chat_id cannot hijack even with matching username
        val boundSub = publicSub.copy(boundChatId = -100111L)
        assertEquals(
            BindValidationResult.REJECTED_ALREADY_BOUND_OTHER,
            ChannelSubscriptionLogic.isValidChannelBindMatch(boundSub, -100222L, "kyiv_alerts")
        )
        // Re-binding same chat_id is allowed
        assertEquals(
            BindValidationResult.ALLOWED,
            ChannelSubscriptionLogic.isValidChannelBindMatch(boundSub, -100111L, "kyiv_alerts")
        )
        // Blocked subscription is always rejected
        val blockedSub = publicSub.copy(blocked = true)
        assertEquals(
            BindValidationResult.REJECTED_BLOCKED,
            ChannelSubscriptionLogic.isValidChannelBindMatch(blockedSub, -100111L, "kyiv_alerts")
        )
    }

    @Test
    fun subscriptionFilteringChecksBlockExpiryBindingAndRegions() {
        val now = 1_700_000_000_000L
        val activeKyiv = ChannelSubscription(
            id = "ABK-AAAA",
            expectedLink = "@kyiv_only",
            expectedUsername = "kyiv_only",
            boundChatId = -100555L,
            allRegions = false,
            selectedOblastIds = setOf("kyiv_city"),
            selectedRaionIds = setOf("r_kyiv_bucha"),
            expiresAtMillis = now + 10L * ChannelSubscriptionLogic.DAY_MS
        )
        assertTrue(ChannelSubscriptionLogic.shouldReceiveAlert(activeKyiv, "kyiv_city", null, now))
        assertTrue(ChannelSubscriptionLogic.shouldReceiveAlert(activeKyiv, "kyiv_oblast", "r_kyiv_bucha", now))
        assertFalse(ChannelSubscriptionLogic.shouldReceiveAlert(activeKyiv, "lviv", null, now))

        // Unbound, blocked, or expired must never receive alerts
        assertFalse(ChannelSubscriptionLogic.shouldReceiveAlert(activeKyiv.copy(boundChatId = null), "kyiv_city", null, now))
        assertFalse(ChannelSubscriptionLogic.shouldReceiveAlert(activeKyiv.copy(blocked = true), "kyiv_city", null, now))
        assertFalse(ChannelSubscriptionLogic.shouldReceiveAlert(activeKyiv.copy(expiresAtMillis = now - 1000L), "kyiv_city", null, now))

        // All Ukraine receives everything
        val allSub = activeKyiv.copy(allRegions = true, selectedOblastIds = emptySet(), selectedRaionIds = emptySet())
        assertTrue(ChannelSubscriptionLogic.shouldReceiveAlert(allSub, "odesa", null, now))
    }

    @Test
    fun extendExpiryAndStatusTransitionsWorkProperly() {
        val now = 1_700_000_000_000L
        val activeExp = now + 5L * ChannelSubscriptionLogic.DAY_MS
        assertEquals(
            activeExp + 30L * ChannelSubscriptionLogic.DAY_MS,
            ChannelSubscriptionLogic.computeExtendedExpiry(activeExp, 30, now)
        )
        val expiredExp = now - 2L * ChannelSubscriptionLogic.DAY_MS
        assertEquals(
            now + 30L * ChannelSubscriptionLogic.DAY_MS,
            ChannelSubscriptionLogic.computeExtendedExpiry(expiredExp, 30, now)
        )

        val base = ChannelSubscription("ABK-1", "@a", "a", expiresAtMillis = now + 2L * ChannelSubscriptionLogic.DAY_MS)
        assertEquals(SubscriptionStatus.EXPIRING_SOON, ChannelSubscriptionLogic.subscriptionStatus(base, now))
        assertEquals(SubscriptionStatus.ACTIVE, ChannelSubscriptionLogic.subscriptionStatus(base.copy(expiresAtMillis = now + 10L * ChannelSubscriptionLogic.DAY_MS), now))
        assertEquals(SubscriptionStatus.EXPIRED, ChannelSubscriptionLogic.subscriptionStatus(base.copy(expiresAtMillis = now - 1L), now))
        assertEquals(SubscriptionStatus.BLOCKED, ChannelSubscriptionLogic.subscriptionStatus(base.copy(blocked = true), now))
    }

    @Test
    fun adminCommandParserAndIdGeneratorWorkCleanly() {
        val existing = setOf("ABK-AAAA")
        val id = ChannelSubscriptionLogic.generateSubscriptionId(existing)
        assertTrue(id.startsWith("ABK-"))
        assertNotEquals("ABK-AAAA", id)

        assertEquals(
            AdminBotCommand.NewChannel("@test_ch", 30, "київ, львівська"),
            ChannelSubscriptionLogic.parseAdminCommand("/new @test_ch 30 київ, львівська")
        )
        assertEquals(
            AdminBotCommand.Extend("ABK-1234", 30),
            ChannelSubscriptionLogic.parseAdminCommand("/extend abk-1234 30")
        )
        assertEquals(
            AdminBotCommand.SetBlocked("ABK-1234", true),
            ChannelSubscriptionLogic.parseAdminCommand("/block abk-1234")
        )
        assertEquals(
            AdminBotCommand.SetBlocked("ABK-1234", false),
            ChannelSubscriptionLogic.parseAdminCommand("/unblock abk-1234")
        )
        assertEquals(
            AdminBotCommand.Bind("ABK-1234"),
            ChannelSubscriptionLogic.parseAdminCommand("/bind@my_alert_bot abk-1234")
        )
        val (all, oblasts, raions) = ChannelSubscriptionLogic.parseRegionTokens("київ, бучанський район")
        assertFalse(all)
        assertTrue("kyiv_city" in oblasts)
        assertTrue("r_kyiv_bucha" in raions)
    }

    @Test
    fun onlyNevestk1CanManageAndExtendSubscriptions() {
        assertTrue(ChannelSubscriptionLogic.isAuthorizedBotAdmin("nevestk1", 111222L, 0L))
        assertTrue(ChannelSubscriptionLogic.isAuthorizedBotAdmin("@Nevestk1", 111222L, 0L))
        assertFalse(ChannelSubscriptionLogic.isAuthorizedBotAdmin("other_user", 111222L, 0L))
        assertFalse(ChannelSubscriptionLogic.isAuthorizedBotAdmin("", 111222L, 0L))
        assertFalse(ChannelSubscriptionLogic.isAuthorizedBotAdmin(null, 111222L, 0L))
        // Once numeric ID is pinned, another user ID cannot impersonate even with matching username
        assertTrue(ChannelSubscriptionLogic.isAuthorizedBotAdmin("nevestk1", 111222L, 111222L))
        assertFalse(ChannelSubscriptionLogic.isAuthorizedBotAdmin("nevestk1", 999888L, 111222L))
    }

    @Test
    fun panelAndClientStartIdCommandsAndWizardStepsWorkCorrectly() {
        assertEquals(
            AdminBotCommand.StartWithId("ABK-1042"),
            ChannelSubscriptionLogic.parseAdminCommand("/start abk-1042")
        )
        assertEquals(
            AdminBotCommand.StartWithId("ABK-1042"),
            ChannelSubscriptionLogic.parseAdminCommand("/start@my_alert_bot ABK-1042")
        )
        assertEquals(
            AdminBotCommand.Panel,
            ChannelSubscriptionLogic.parseAdminCommand("/start")
        )
        assertEquals(
            AdminBotCommand.Panel,
            ChannelSubscriptionLogic.parseAdminCommand("/panel")
        )
        assertEquals(
            AdminBotCommand.Panel,
            ChannelSubscriptionLogic.parseAdminCommand("/menu")
        )
        assertEquals(5, AdminWizardStep.entries.size)

        val subDefault = ChannelSubscription("ABK-1", expectedLink = "@a", expiresAtMillis = 1_700_000_000_000L)
        assertEquals("", subDefault.channelName)
        val subNamed = subDefault.copy(channelName = "Київ Тривога")
        assertEquals("Київ Тривога", subNamed.channelName)

        val sampleValid = "123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw"
        assertEquals(sampleValid, com.example.data.telegram.ChannelBroadcastBotManager.sanitizeTokenInput(" \"$sampleValid\" "))
        assertTrue(com.example.data.telegram.ChannelBroadcastBotManager.isValidBotToken("'$sampleValid'"))
        assertFalse(com.example.data.telegram.ChannelBroadcastBotManager.isValidBotToken("TELEGRAM_BOT_1_TOKEN_DEFAULT_VALUE"))
        assertEquals("ABK-1042", com.example.data.telegram.ChannelBroadcastBotManager.sanitizeCustomId(" abk-1042! "))
        assertEquals(24, com.example.data.telegram.ChannelBroadcastBotManager.sanitizeCustomId("A".repeat(80)).length)

        assertEquals(
            com.example.data.telegram.ChannelAccessStatus.READY,
            ChannelSubscriptionLogic.evaluateBotChannelMemberStatus("administrator", true)
        )
        assertEquals(
            com.example.data.telegram.ChannelAccessStatus.READY,
            ChannelSubscriptionLogic.evaluateBotChannelMemberStatus("creator", null)
        )
        assertEquals(
            com.example.data.telegram.ChannelAccessStatus.MISSING_POST_RIGHT,
            ChannelSubscriptionLogic.evaluateBotChannelMemberStatus("administrator", false)
        )
        assertEquals(
            com.example.data.telegram.ChannelAccessStatus.NOT_ADMIN,
            ChannelSubscriptionLogic.evaluateBotChannelMemberStatus("left", null)
        )
        assertFalse(subDefault.botAdminVerified)
        assertEquals(0L, subDefault.lastReadAtMillis)
    }
}
