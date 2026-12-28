package com.example

import com.example.data.model.ThreatType
import com.example.data.telegram.AutonomousTelegramFilterEngine
import com.example.data.telegram.TargetGeoParser
import com.example.data.telegram.TargetRulesEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FifteenTargetUpgradesTest {

    private val now = 1_700_000_000_000L

    @Test
    fun dictionary_recognizesModernMunitions() {
        assertEquals(ThreatType.UAV, TargetRulesEngine.classifyWithDictionary("гербера над чернігівщиною"))
        assertEquals(ThreatType.UAV, TargetRulesEngine.classifyWithDictionary("молнія у бік харкова"))
        assertEquals(ThreatType.REACTIVE_UAV, TargetRulesEngine.classifyWithDictionary("бандероль курс на одесу"))
        assertEquals(ThreatType.CRUISE_MISSILE, TargetRulesEngine.classifyWithDictionary("х-35 з моря"))
        assertEquals(ThreatType.BALLISTIC, TargetRulesEngine.classifyWithDictionary("загроза орешник"))
    }

    @Test
    fun negationGuards_blockFalseTakedownExplosionAndFalling() {
        assertFalse(AutonomousTelegramFilterEngine.isLiveTakedownText("на жаль, поки не збили бпла"))
        assertFalse(AutonomousTelegramFilterEngine.isLiveTakedownText("спроба збити дрон над містом"))
        assertTrue(AutonomousTelegramFilterEngine.isLiveTakedownText("мінус шахед над броварами"))

        val noExplosion = TargetGeoParser.parseMessage(
            "e1", "ch1", "CH1", null,
            "Київ — поки без вибухів, бпла кружляє", now
        )
        assertFalse(noExplosion.isExplosionOrImpact)

        val realExplosion = TargetGeoParser.parseMessage(
            "e2", "ch1", "CH1", null,
            "Вибухи у Києві!", now
        )
        assertTrue(realExplosion.isExplosionOrImpact)

        val noFalling = TargetGeoParser.parseMessage(
            "f1", "ch1", "CH1", null,
            "БпЛА не падає, летить далі", now
        )
        assertFalse(noFalling.isFallingNotice)
    }

    @Test
    fun shorthandsAndDecommunizedNames_expandCleanly() {
        assertTrue(TargetGeoParser.expandLocationShorthand("бпла на зп").contains("запоріжжя"))
        assertTrue(TargetGeoParser.expandLocationShorthand("курс кр. ріг").contains("кривий ріг"))
        assertTrue(TargetGeoParser.expandLocationShorthand("хрк тривога").contains("харків"))
        assertTrue(TargetGeoParser.expandLocationShorthand("бпла на од").contains("одеса"))
        assertTrue(TargetGeoParser.expandLocationShorthand("южноукраїнськ").contains("південноукраїнськ"))
        assertTrue(TargetGeoParser.expandLocationShorthand("новомосковськ").contains("самар"))
        assertTrue(TargetGeoParser.expandLocationShorthand("червоноград").contains("шептицький"))
    }

    @Test
    fun wordQuantitiesAndShortHeadings_parseAccurately() {
        val pairMsg = TargetGeoParser.parseMessage(
            "q1", "ch1", "CH1", null,
            "Пара шахедів над Броварами курс пд-зх", now
        )
        assertEquals(2, pairMsg.quantity)
        assertEquals(225f, pairMsg.headingDegrees)

        val trioMsg = TargetGeoParser.parseMessage(
            "q2", "ch1", "CH1", null,
            "Трійка БпЛА, курс сх", now
        )
        assertEquals(3, trioMsg.quantity)
        assertEquals(90f, trioMsg.headingDegrees)

        val tenMsg = TargetGeoParser.parseMessage(
            "q3", "ch1", "CH1", null,
            "Десяток дронів над Черніговом курс пн", now
        )
        assertEquals(10, tenMsg.quantity)
        assertEquals(0f, tenMsg.headingDegrees)
    }

    @Test
    fun reportedSpeed_isStoredAndUsedByFusion() {
        val msg = TargetGeoParser.parseMessage(
            "sp1", "ch1", "CH1", null,
            "Шахед над Броварами, швидкість 210-230 км/год", now - 30_000L
        )
        assertEquals(220, msg.reportedSpeedKmh)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(msg),
            channelWeights = mapOf("ch1" to 1.5f),
            nowMillis = now,
            retentionMinutes = 30,
            enableTelegramAlertParsing = false
        )
        val target = fusion.targets.firstOrNull()
        assertNotNull(target)
        assertEquals(220, target!!.calculatedSpeedKmh)
    }

    @Test
    fun confidenceCapAndAdditiveQuantityAndDownedExpiry() {
        val m1 = TargetGeoParser.parseMessage(
            "a1", "ch1", "CH1", null,
            "2 БпЛА над Борисполем", now - 60_000L
        )
        val singleFusion = TargetGeoParser.fuseTargets(
            messages = listOf(m1),
            channelWeights = mapOf("ch1" to 3.0f),
            nowMillis = now,
            retentionMinutes = 30,
            enableTelegramAlertParsing = false
        )
        assertTrue(singleFusion.targets.single().confidence <= 0.86f)

        val m2 = TargetGeoParser.parseMessage(
            "a2", "ch2", "CH2", null,
            "Ще 3 БпЛА над Борисполем", now - 30_000L
        )
        val multiFusion = TargetGeoParser.fuseTargets(
            messages = listOf(m1, m2),
            channelWeights = mapOf("ch1" to 1.6f, "ch2" to 1.6f),
            nowMillis = now,
            retentionMinutes = 30,
            enableTelegramAlertParsing = false
        )
        val fused = multiFusion.targets.single()
        assertEquals(5, fused.quantity)
        assertTrue(fused.confidence > singleFusion.targets.single().confidence)

        // Downed track older than 12 min expires cleanly instead of sticking forever
        val oldAlert = TargetGeoParser.parseMessage(
            "d1", "ch1", "CH1", null,
            "Шахед над Борисполем", now - 18 * 60_000L
        )
        val oldDowned = TargetGeoParser.parseMessage(
            "d2", "ch1", "CH1", null,
            "Збили шахед над Борисполем", now - 14 * 60_000L,
            isTakedownNotice = true
        )
        val expiredFusion = TargetGeoParser.fuseTargets(
            messages = listOf(oldAlert, oldDowned),
            channelWeights = mapOf("ch1" to 1.5f),
            nowMillis = now,
            retentionMinutes = 30,
            enableTelegramAlertParsing = false
        )
        assertNull(expiredFusion.targets.firstOrNull { it.isDowned })
    }
}
