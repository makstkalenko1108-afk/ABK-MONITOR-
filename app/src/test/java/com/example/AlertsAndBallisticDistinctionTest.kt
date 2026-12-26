package com.example

import com.example.alerts.AirAlertController
import com.example.data.local.CachedPostEntity
import com.example.data.model.ActiveRegionAlertRecord
import com.example.data.model.AirAlertLevel
import com.example.data.model.AlertRegionKind
import com.example.data.model.ChannelCategory
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.telegram.AutonomousTelegramFilterEngine
import com.example.data.telegram.TargetGeoParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsAndBallisticDistinctionTest {

    private fun makeAlert(
        key: String,
        oblastId: String,
        raionId: String? = null,
        active: Boolean = true,
        sourceChannel: String = "alerts_in_ua",
        manualOverride: Boolean = false,
        receivedAtMillis: Long = 1_000_000L,
        level: AirAlertLevel = AirAlertLevel.RED
    ) = ActiveRegionAlertRecord(
        regionKey = key,
        regionKind = if (raionId != null) AlertRegionKind.RAION else AlertRegionKind.OBLAST,
        regionName = key,
        oblastId = oblastId,
        raionId = raionId,
        active = active,
        alertLevel = level,
        startedAtMillis = receivedAtMillis - 60_000L,
        endedAtMillis = if (active) null else receivedAtMillis,
        sourceChannel = sourceChannel,
        messageText = "test",
        publishedAtMillis = receivedAtMillis,
        receivedAtMillis = receivedAtMillis,
        manualOverride = manualOverride
    )

    @Test
    fun emptyRemoteFirestoreSnapshotNeverWipesLocalApiAlerts() {
        val local = mapOf(
            "kyiv_city" to makeAlert("kyiv_city", "kyiv_city", sourceChannel = "alerts_in_ua"),
            "r_kyiv_bucha" to makeAlert("r_kyiv_bucha", "kyiv_oblast", raionId = "r_kyiv_bucha", sourceChannel = "ubilling_raw_api")
        )
        val merged = AirAlertController.mergeRemoteAlertsWithLocal(
            local = local,
            remote = emptyMap(),
            hasLocalApiBaseline = true
        )
        assertEquals(2, merged.size)
        assertTrue(merged["kyiv_city"]?.active == true)
        assertTrue(merged["r_kyiv_bucha"]?.active == true)
    }

    @Test
    fun manualOverrideFromFirestoreWinsWhileStaleRemoteDoesNotOverwriteFreshApi() {
        val local = mapOf(
            "kyiv_city" to makeAlert("kyiv_city", "kyiv_city", active = true, sourceChannel = "alerts_in_ua", receivedAtMillis = 10_000L),
            "kharkiv" to makeAlert("kharkiv", "kharkiv", active = true, sourceChannel = "alerts_in_ua", receivedAtMillis = 10_000L)
        )
        val remote = mapOf(
            // Stale non-manual remote clear must NOT overwrite fresh live API alert
            "kyiv_city" to makeAlert("kyiv_city", "kyiv_city", active = false, sourceChannel = "alerts_in_ua", manualOverride = false, receivedAtMillis = 20_000L),
            // Superadmin manual override MUST apply
            "kharkiv" to makeAlert("kharkiv", "kharkiv", active = false, sourceChannel = "manual_admin", manualOverride = true, receivedAtMillis = 20_000L),
            // Missing region from Firestore supplements local map
            "odesa" to makeAlert("odesa", "odesa", active = true, sourceChannel = "alerts_in_ua", receivedAtMillis = 15_000L)
        )
        val merged = AirAlertController.mergeRemoteAlertsWithLocal(
            local = local,
            remote = remote,
            hasLocalApiBaseline = true
        )
        assertTrue("Fresh API alert must stay active", merged["kyiv_city"]?.active == true)
        assertFalse("Manual admin override clear must apply", merged["kharkiv"]?.active == true)
        assertTrue("New remote alert should be added", merged["odesa"]?.active == true)
    }

    @Test
    fun singleLineMixedThreatPostWithBallisticWarningDistinguishesEveryTarget() {
        val now = 1_700_000_000_000L
        val decision = AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "mixed_1",
            channelUsername = "war_monitor",
            channelTitle = "Monitor",
            regionHint = null,
            rawText = "Загроза балістики з півдня. Шахед над Ірпенем, КАБ на Харків, крилата ракета на Київ",
            timestampMillis = now
        )
        assertTrue(decision.accepted)
        val irpin = decision.segments.firstOrNull { it.cityId == "irpin" }
        val kharkiv = decision.segments.firstOrNull { it.cityId == "kharkiv" }
        val kyiv = decision.segments.firstOrNull { it.cityId == "kyiv" }

        assertNotNull("Expected Irpin UAV segment", irpin)
        assertEquals(ThreatType.UAV, irpin!!.threatType)
        assertFalse(irpin.isHighSpeed)

        assertNotNull("Expected Kharkiv CAB segment", kharkiv)
        assertEquals(ThreatType.CAB_GLIDE_BOMB, kharkiv!!.threatType)
        assertFalse(kharkiv.isHighSpeed)

        assertNotNull("Expected Kyiv cruise missile segment", kyiv)
        assertEquals(ThreatType.CRUISE_MISSILE, kyiv!!.threatType)
    }

    @Test
    fun multilinePostWithBallisticWarningHeaderDoesNotTurnDronesOrCabIntoBallistic() {
        val now = 1_700_000_000_000L
        val text = """
            ⚠️ Загроза застосування балістичного озброєння!
            БпЛА курсом на Бровари
            КАБ на Куп'янськ
        """.trimIndent()
        val decision = AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "multi_hdr_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = text,
            timestampMillis = now
        )
        assertTrue(decision.accepted)
        val brovary = decision.segments.firstOrNull { it.cityId == "brovary" || it.targetCityId == "brovary" }
        val kupiansk = decision.segments.firstOrNull { it.cityId == "kupiansk" || it.targetCityId == "kupiansk" }

        assertNotNull(brovary)
        assertEquals(ThreatType.UAV, brovary!!.threatType)
        assertFalse(brovary.isHighSpeed)

        assertNotNull(kupiansk)
        assertEquals(ThreatType.CAB_GLIDE_BOMB, kupiansk!!.threatType)
        assertFalse(kupiansk.isHighSpeed)
    }

    @Test
    fun reactiveShahedWithHighSpeedCueStaysReactiveUav() {
        val parsed = TargetGeoParser.parseMessage(
            id = "reac_spd",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Реактивний шахед, швидкісна ціль на Чернігів",
            timestampMillis = 1_700_000_000_000L
        )
        assertEquals(ThreatType.REACTIVE_UAV, parsed.threatType)
        assertTrue(parsed.isReactiveUav)
        assertFalse(parsed.isHighSpeed)
    }

    @Test
    fun ballisticWarningPostDoesNotLeakIntoSubsequentDroneOrGeoFollowUps() {
        val now = 1_700_000_000_000L
        val channel = TelegramChannelInfo(
            username = "abk_monitor",
            title = "ABK_MONITOR",
            category = ChannelCategory.NATIONAL,
            isEnabled = true
        )
        val posts = listOf(
            CachedPostEntity(
                id = "p_warn",
                channelUsername = "abk_monitor",
                channelTitle = "ABK_MONITOR",
                rawText = "Загроза балістики по Київщині!",
                timestampMillis = now - 60_000L
            ),
            CachedPostEntity(
                id = "p_uav",
                channelUsername = "abk_monitor",
                channelTitle = "ABK_MONITOR",
                rawText = "БпЛА над Ірпенем",
                timestampMillis = now - 30_000L
            ),
            CachedPostEntity(
                id = "p_launch",
                channelUsername = "abk_monitor",
                channelTitle = "ABK_MONITOR",
                rawText = "Пуск балістики з Криму у напрямку Києва",
                timestampMillis = now - 10_000L
            )
        )
        val batch = AutonomousTelegramFilterEngine.processBatch(
            posts = posts,
            channels = listOf(channel),
            referenceNowMillis = now
        )
        val irpin = batch.parsedMessages.firstOrNull { it.id == "p_uav" }
        assertNotNull(irpin)
        assertEquals(ThreatType.UAV, irpin!!.threatType)
        assertFalse(irpin.isHighSpeed)

        val launch = batch.parsedMessages.firstOrNull { it.id == "p_launch" }
        assertNotNull(launch)
        assertEquals(ThreatType.BALLISTIC, launch!!.threatType)
        assertTrue(launch.isHighSpeed)
    }

    @Test
    fun trackFusionKeepsUavTypeDespiteStrayBallisticWarningObservation() {
        val now = 1_700_000_000_000L
        val uav1 = TargetGeoParser.parseMessage(
            id = "u1",
            channelUsername = "ch1",
            channelTitle = "CH1",
            regionHint = "kyiv_oblast",
            rawText = "Шахед над Броварами курсом на Київ",
            timestampMillis = now - 120_000L
        )
        val uav2 = TargetGeoParser.parseMessage(
            id = "u2",
            channelUsername = "ch1",
            channelTitle = "CH1",
            regionHint = "kyiv_oblast",
            rawText = "Загроза балістики. Шахед над Борисполем",
            timestampMillis = now - 60_000L
        )
        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(uav1, uav2),
            channelWeights = mapOf("ch1" to 1.5f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertTrue(fusion.targets.isNotEmpty())
        assertTrue(fusion.targets.all { it.threatType == ThreatType.UAV })
    }
}
