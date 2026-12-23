package com.example

import com.example.data.alerts.AlertMessageParser
import com.example.data.alerts.AlertParseOutcome
import com.example.data.model.ActiveRegionAlertRecord
import com.example.data.model.AirAlertSystemConfig
import com.example.data.model.AlertHistoryEntry
import com.example.data.model.AlertRegionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AirAlertSyncEngineTest {

    private val baseNow = 1_760_000_000_000L

    @Test
    fun kyivCityAlertDoesNotTriggerKyivOblast() {
        val out = AlertMessageParser.parseAlertMessage(
            rawText = "🔴 Повітряна тривога в м. Київ!",
            channelUsername = "ukrainealarmsignal",
            publishedAtMillis = baseNow - 1500L,
            receivedAtMillis = baseNow
        )
        assertTrue(out is AlertParseOutcome.Events)
        val events = (out as AlertParseOutcome.Events).events
        assertTrue(events.any { it.regionKey == "kyiv_city" && it.isStart })
        assertFalse(events.any { it.regionKey == "kyiv_oblast" })
    }

    @Test
    fun kyivOblastAlertDoesNotTriggerKyivCity() {
        val out = AlertMessageParser.parseAlertMessage(
            rawText = "🚨 Повітряна тривога в Київській області",
            channelUsername = "air_alert_ua",
            publishedAtMillis = baseNow - 2000L,
            receivedAtMillis = baseNow
        )
        assertTrue(out is AlertParseOutcome.Events)
        val events = (out as AlertParseOutcome.Events).events
        assertTrue(events.any { it.regionKey == "kyiv_oblast" && it.isStart })
        assertFalse(events.any { it.regionKey == "kyiv_city" })
    }

    @Test
    fun clearMessageParsesExplicitAllClearForRegion() {
        val out = AlertMessageParser.parseAlertMessage(
            rawText = "🟢 Відбій повітряної тривоги в м. Київ",
            channelUsername = "ukrainealarmsignal",
            publishedAtMillis = baseNow - 1000L,
            receivedAtMillis = baseNow
        )
        assertTrue(out is AlertParseOutcome.Events)
        val ev = (out as AlertParseOutcome.Events).events.first()
        assertEquals("kyiv_city", ev.regionKey)
        assertFalse(ev.isStart)
        assertEquals(1000L, ev.latencyMs)
    }

    @Test
    fun multiRegionPostExtractsAllOblastAlerts() {
        val out = AlertMessageParser.parseAlertMessage(
            rawText = "Повітряна тривога: Київська область, Чернігівська область, Житомирська область",
            channelUsername = "ukrainealarmsignal",
            publishedAtMillis = baseNow - 1200L,
            receivedAtMillis = baseNow
        )
        assertTrue(out is AlertParseOutcome.Events)
        val keys = (out as AlertParseOutcome.Events).events.map { it.regionKey }.toSet()
        assertTrue(keys.contains("kyiv_oblast"))
        assertTrue(keys.contains("chernihiv"))
        assertTrue(keys.contains("zhytomyr"))
        assertFalse(keys.contains("kyiv_city"))
    }

    @Test
    fun raionDeclensionAndCustomAliasResolveProperly() {
        val customConfig = AirAlertSystemConfig(
            regionAliases = AirAlertSystemConfig().regionAliases + ("іванківщина" to "r_kyiv_vyshhorod")
        )
        val out = AlertMessageParser.parseAlertMessage(
            rawText = "🔴 Повітряна тривога у Бучанському районі та Іванківщина",
            channelUsername = "air_alert_ua",
            publishedAtMillis = baseNow - 500L,
            receivedAtMillis = baseNow,
            config = customConfig
        )
        assertTrue(out is AlertParseOutcome.Events)
        val keys = (out as AlertParseOutcome.Events).events.map { it.regionKey }.toSet()
        assertTrue(keys.contains("r_kyiv_bucha"))
        assertTrue(keys.contains("r_kyiv_vyshhorod"))
    }

    @Test
    fun unknownRegionGoesToAmbiguousQueueWithUnmatchedName() {
        val out = AlertMessageParser.parseAlertMessage(
            rawText = "Повітряна тривога в Невідомоградському районі",
            channelUsername = "air_alert_ua",
            publishedAtMillis = baseNow - 500L,
            receivedAtMillis = baseNow
        )
        assertTrue(out is AlertParseOutcome.Ambiguous)
        val amb = out as AlertParseOutcome.Ambiguous
        assertTrue(amb.unmatchedNames.isNotEmpty())
    }

    @Test
    fun retrospectiveNewsSummaryIsFilteredOut() {
        val out = AlertMessageParser.parseAlertMessage(
            rawText = "Минулої ночі тривога тривала 4 години 15 хвилин у Київській області та м. Київ",
            channelUsername = "news_channel",
            publishedAtMillis = baseNow - 1000L,
            receivedAtMillis = baseNow
        )
        assertTrue(out is AlertParseOutcome.IgnoredNoise)
    }

    @Test
    fun deduplicationRetainsHigherPriorityChannelAndEarliestTimestamp() {
        val evLow = AlertMessageParser.parseAlertMessage(
            rawText = "Повітряна тривога в м. Київ",
            channelUsername = "low_prio",
            publishedAtMillis = baseNow - 10_000L,
            receivedAtMillis = baseNow,
            channelPriority = 40
        ) as AlertParseOutcome.Events
        val evHigh = AlertMessageParser.parseAlertMessage(
            rawText = "🔴 Повітряна тривога: м. Київ",
            channelUsername = "ukrainealarmsignal",
            publishedAtMillis = baseNow - 4_000L,
            receivedAtMillis = baseNow,
            channelPriority = 100
        ) as AlertParseOutcome.Events

        val deduped = AlertMessageParser.deduplicateAlertEvents(evLow.events + evHigh.events, windowSeconds = 90)
        assertEquals(1, deduped.size)
        assertEquals("ukrainealarmsignal", deduped.first().sourceChannel)
        assertEquals(baseNow - 10_000L, deduped.first().publishedAtMillis)
    }

    @Test
    fun applyHealthFlagsPreservesActiveAlertAndSetsStaleAndOverdue() {
        val fiveHoursAgo = baseNow - 5L * 60 * 60_000L
        val record = ActiveRegionAlertRecord(
            regionKey = "kyiv_oblast",
            regionKind = AlertRegionKind.OBLAST,
            regionName = "Київська область",
            oblastId = "kyiv_oblast",
            active = true,
            startedAtMillis = fiveHoursAgo,
            sourceChannel = "ukrainealarmsignal",
            receivedAtMillis = fiveHoursAgo
        )
        val flagged = AlertMessageParser.applyHealthFlags(
            alerts = mapOf("kyiv_oblast" to record),
            lastSyncMillis = baseNow - 300_000L,
            nowMillis = baseNow,
            staleThresholdSeconds = 180,
            overdueAlertMinutes = 240
        )
        val updated = flagged["kyiv_oblast"]!!
        assertTrue("Active alert must never silently clear on stale source", updated.active)
        assertTrue(updated.isStale)
        assertTrue(updated.isOverdue)
    }

    @Test
    fun analyticsAndCsvExportEscapeQuotesAndIncludeExpectedColumns() {
        val history = listOf(
            AlertHistoryEntry(
                id = "h1",
                regionKey = "kyiv_city",
                regionName = "м. Київ",
                oblastId = "kyiv_city",
                startedAtMillis = baseNow - 3_600_000L,
                endedAtMillis = baseNow,
                durationMillis = 3_600_000L,
                sourceChannel = "ukrainealarmsignal",
                messageText = "Тривога \"Київ\"\nдругий рядок",
                manualOverride = true
            )
        )
        val summary = AlertMessageParser.computeAlertAnalytics(history, nowMillis = baseNow)
        assertEquals(1, summary.todayCount)
        assertEquals(1, summary.weekCount)
        assertEquals("h1", summary.longestAlerts.first().id)

        val csv = AlertMessageParser.exportAlertHistoryCsv(history)
        assertTrue(csv.startsWith("region,started_at,ended_at,duration_minutes,source_channel,manual_override,message_text"))
        assertTrue(csv.contains("\"\"Київ\"\""))
        assertTrue(csv.contains(",60,"))
        assertTrue(csv.contains(",true,"))
    }

    @Test
    fun alertSoundPlaysOnlyForUsersOwnDistrict() {
        val buchaHome = com.example.data.model.HomeLocation(
            raionId = "r_kyiv_bucha",
            oblastId = "kyiv_oblast",
            displayLabel = "Бучанський район"
        )
        val kyivCityHome = com.example.data.model.HomeLocation(
            oblastId = "kyiv_city",
            displayLabel = "м. Київ"
        )
        val unconfiguredHome = com.example.data.model.HomeLocation()

        val buchaAlert = ActiveRegionAlertRecord(
            regionKey = "r_kyiv_bucha",
            regionKind = AlertRegionKind.RAION,
            regionName = "Бучанський район",
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_bucha",
            active = true,
            startedAtMillis = baseNow,
            sourceChannel = "ukrainealarmsignal"
        )
        val brovaryAlert = ActiveRegionAlertRecord(
            regionKey = "r_kyiv_brovary",
            regionKind = AlertRegionKind.RAION,
            regionName = "Броварський район",
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_brovary",
            active = true,
            startedAtMillis = baseNow,
            sourceChannel = "ukrainealarmsignal"
        )
        val kyivOblastWideAlert = ActiveRegionAlertRecord(
            regionKey = "kyiv_oblast",
            regionKind = AlertRegionKind.OBLAST,
            regionName = "Київська область",
            oblastId = "kyiv_oblast",
            raionId = null,
            active = true,
            startedAtMillis = baseNow,
            sourceChannel = "ukrainealarmsignal"
        )
        val kyivCityAlert = ActiveRegionAlertRecord(
            regionKey = "kyiv_city",
            regionKind = AlertRegionKind.CITY,
            regionName = "м. Київ",
            oblastId = "kyiv_city",
            raionId = null,
            active = true,
            startedAtMillis = baseNow,
            sourceChannel = "ukrainealarmsignal"
        )

        // Unconfigured home stays silent
        assertFalse(AlertMessageParser.shouldPlayAlertSoundForRegion(buchaAlert, unconfiguredHome, true))
        assertFalse(AlertMessageParser.shouldPlayAlertSoundForRegion(kyivCityAlert, unconfiguredHome, true))

        // Bucha user hears Bucha and whole Kyiv oblast, NOT Brovary and NOT Kyiv city
        assertTrue(AlertMessageParser.shouldPlayAlertSoundForRegion(buchaAlert, buchaHome, true))
        assertTrue(AlertMessageParser.shouldPlayAlertSoundForRegion(kyivOblastWideAlert, buchaHome, true))
        assertFalse(AlertMessageParser.shouldPlayAlertSoundForRegion(brovaryAlert, buchaHome, true))
        assertFalse(AlertMessageParser.shouldPlayAlertSoundForRegion(kyivCityAlert, buchaHome, true))

        // Kyiv city user hears Kyiv city ONLY, NOT Bucha, NOT Brovary, NOT Kyiv oblast
        assertTrue(AlertMessageParser.shouldPlayAlertSoundForRegion(kyivCityAlert, kyivCityHome, true))
        assertFalse(AlertMessageParser.shouldPlayAlertSoundForRegion(buchaAlert, kyivCityHome, true))
        assertFalse(AlertMessageParser.shouldPlayAlertSoundForRegion(brovaryAlert, kyivCityHome, true))
        assertFalse(AlertMessageParser.shouldPlayAlertSoundForRegion(kyivOblastWideAlert, kyivCityHome, true))

        // Turning the switch off plays for all regions
        assertTrue(AlertMessageParser.shouldPlayAlertSoundForRegion(brovaryAlert, kyivCityHome, false))
    }

    @Test
    fun parseAlertsInUaJsonHandlesIsolationRaionsAndClearSnapshot() {
        val sampleJson = """
            {
              "alerts": [
                {
                  "id": 1,
                  "location_title": "м. Київ",
                  "location_type": "city",
                  "started_at": "2026-12-23T05:00:00.000Z",
                  "alert_type": "air_raid",
                  "location_oblast": "м. Київ"
                },
                {
                  "id": 2,
                  "location_title": "Київська область",
                  "location_type": "oblast",
                  "started_at": "2026-12-23T05:01:00.000Z",
                  "alert_type": "air_raid",
                  "location_oblast": "Київська область"
                },
                {
                  "id": 3,
                  "location_title": "Бучанський район",
                  "location_type": "raion",
                  "started_at": "2026-12-23T05:02:00.000Z",
                  "alert_type": "artillery_shelling",
                  "location_oblast": "Київська область",
                  "location_raion": "Бучанський район"
                }
              ]
            }
        """.trimIndent()

        val parsed = com.example.data.telegram.LiveAlertsFetcher.parseAlertsInUaJson(sampleJson, baseNow)
        assertTrue(parsed != null)
        val list = parsed!!
        assertEquals(3, list.size)
        assertTrue(list.any { it.oblastId == "kyiv_city" && it.raionId == null })
        assertTrue(list.any { it.oblastId == "kyiv_oblast" && it.raionId == null })
        assertTrue(
            list.any {
                it.oblastId == "kyiv_oblast" &&
                    it.raionId == "r_kyiv_bucha" &&
                    it.threatType == com.example.data.model.ThreatType.CAB_GLIDE_BOMB
            }
        )

        val emptyParsed = com.example.data.telegram.LiveAlertsFetcher.parseAlertsInUaJson("""{"alerts":[]}""", baseNow)
        assertTrue(emptyParsed != null && emptyParsed.isEmpty())

        val badParsed = com.example.data.telegram.LiveAlertsFetcher.parseAlertsInUaJson("""{"unexpected":1}""", baseNow)
        assertEquals(null, badParsed)
    }

    @Test
    fun yellowAndRedAlertLevelsAreParsedAndRedTakesPrecedence() {
        val mixedJson = """
            {
              "alerts": [
                {
                  "id": 10,
                  "location_title": "Броварський район",
                  "location_type": "raion",
                  "started_at": "2026-12-23T06:00:00.000Z",
                  "alert_type": "air_raid",
                  "alert_level": "yellow",
                  "location_oblast": "Київська область",
                  "location_raion": "Броварський район"
                },
                {
                  "id": 11,
                  "location_title": "м. Київ",
                  "location_type": "city",
                  "started_at": "2026-12-23T06:01:00.000Z",
                  "alert_type": "air_raid",
                  "alert_level": "yellow",
                  "location_oblast": "м. Київ"
                },
                {
                  "id": 12,
                  "location_title": "м. Київ",
                  "location_type": "city",
                  "started_at": "2026-12-23T06:02:00.000Z",
                  "alert_type": "air_raid",
                  "alert_level": "red",
                  "location_oblast": "м. Київ"
                },
                {
                  "id": 13,
                  "location_title": "Фастівський район",
                  "location_type": "raion",
                  "started_at": "2026-12-23T06:03:00.000Z",
                  "alert_type": "air_raid",
                  "location_oblast": "Київська область",
                  "location_raion": "Фастівський район",
                  "threats": [{"threat_type": "uav"}]
                }
              ]
            }
        """.trimIndent()

        val apiList = com.example.data.telegram.LiveAlertsFetcher.parseAlertsInUaJson(mixedJson, baseNow)!!
        assertEquals(
            com.example.data.model.AirAlertLevel.YELLOW,
            apiList.first { it.raionId == "r_kyiv_brovary" }.alertLevel
        )
        assertEquals(
            com.example.data.model.AirAlertLevel.RED,
            apiList.first { it.oblastId == "kyiv_city" }.alertLevel
        )
        assertEquals(
            com.example.data.model.AirAlertLevel.YELLOW,
            apiList.first { it.raionId == "r_kyiv_fastiv" }.alertLevel
        )

        val tgYellow = AlertMessageParser.parseAlertMessage(
            rawText = "🟡 Жовта тривога: дронова небезпека у Бучанському районі",
            channelUsername = "ukrainealarmsignal",
            publishedAtMillis = baseNow - 5000L,
            receivedAtMillis = baseNow
        ) as AlertParseOutcome.Events
        assertEquals(com.example.data.model.AirAlertLevel.YELLOW, tgYellow.events.first().alertLevel)

        val tgRed = AlertMessageParser.parseAlertMessage(
            rawText = "🔴 Повітряна тривога: ракетна небезпека у Бучанському районі",
            channelUsername = "air_alert_ua",
            publishedAtMillis = baseNow - 2000L,
            receivedAtMillis = baseNow
        ) as AlertParseOutcome.Events
        assertEquals(com.example.data.model.AirAlertLevel.RED, tgRed.events.first().alertLevel)

        val deduped = AlertMessageParser.deduplicateAlertEvents(tgYellow.events + tgRed.events, windowSeconds = 90)
        assertEquals(1, deduped.size)
        assertEquals(com.example.data.model.AirAlertLevel.RED, deduped.first().alertLevel)
    }

    @Test
    fun parsesRealUbillingRawNestedYellowAndRedLevelsWithoutOblastPollution() {
        val rawJson = """
            {
              "source": "ukrainealarm.com API",
              "cachedat": "2026-12-23 19:16:36",
              "raw": [
                {
                  "regionId": "140",
                  "regionType": "District",
                  "regionName": "Чернігівський район",
                  "lastUpdate": "2026-12-23T13:42:03.338809Z",
                  "activeAlerts": [
                    {
                      "regionId": "140",
                      "regionType": "District",
                      "type": "AIR",
                      "lastUpdate": "2026-12-23T13:42:02.970308Z",
                      "activeAlertLevels": [
                        {"alertLevel": "Yellow", "reason": "", "createdAt": "2026-12-23T04:52:51.500208Z"}
                      ]
                    }
                  ]
                },
                {
                  "regionId": "127",
                  "regionType": "District",
                  "regionName": "Красноградський район",
                  "lastUpdate": "2026-12-23T13:00:00.000000Z",
                  "activeAlerts": [
                    {
                      "regionId": "127",
                      "regionType": "District",
                      "type": "AIR",
                      "lastUpdate": "2026-12-23T13:00:00.000000Z",
                      "activeAlertLevels": [
                        {"alertLevel": "Yellow", "reason": "", "createdAt": "2026-12-23T12:00:00.123456Z"}
                      ]
                    }
                  ]
                },
                {
                  "regionId": "123",
                  "regionType": "District",
                  "regionName": "Куп’янський район",
                  "lastUpdate": "2026-12-23T13:00:00.000Z",
                  "activeAlerts": [
                    {
                      "regionId": "123",
                      "regionType": "District",
                      "type": "AIR",
                      "lastUpdate": "2026-12-23T13:00:00.000Z",
                      "activeAlertLevels": [
                        {"alertLevel": "Red", "reason": "", "createdAt": "2026-12-23T12:00:00.000Z"}
                      ]
                    }
                  ]
                },
                {
                  "regionId": "1293",
                  "regionType": "State",
                  "regionName": "м. Харків та Харківська територіальна громада",
                  "lastUpdate": "2026-12-23T13:00:00.000Z",
                  "activeAlerts": [
                    {
                      "regionId": "1293",
                      "regionType": "State",
                      "type": "AIR",
                      "lastUpdate": "2026-12-23T13:00:00.000Z",
                      "activeAlertLevels": [
                        {"alertLevel": "Red", "reason": "", "createdAt": "2026-12-23T12:00:00.000Z"}
                      ]
                    }
                  ]
                },
                {
                  "regionId": "47",
                  "regionType": "District",
                  "regionName": "Нікопольський район",
                  "lastUpdate": "2026-12-23T10:33:39.102849Z",
                  "activeAlerts": [
                    {
                      "regionId": "47",
                      "regionType": "District",
                      "type": "AIR",
                      "lastUpdate": "2026-12-23T10:33:39.102849Z",
                      "activeAlertLevels": [
                        {"alertLevel": "Yellow", "reason": "", "createdAt": "2026-12-23T10:33:39.267124Z"}
                      ]
                    }
                  ]
                },
                {
                  "regionId": "351",
                  "regionType": "Community",
                  "regionName": "м. Нікополь та Нікопольська територіальна громада",
                  "lastUpdate": "2026-12-23T10:33:39.000Z",
                  "activeAlerts": [
                    {
                      "regionId": "351",
                      "regionType": "Community",
                      "type": "ARTILLERY",
                      "lastUpdate": "2026-12-23T10:33:39.000Z",
                      "activeAlertLevels": [
                        {"alertLevel": "Red", "reason": "", "createdAt": "2026-12-23T10:33:39.000Z"}
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = com.example.data.telegram.LiveAlertsFetcher.parseUkraineAlarmRawJson(rawJson)!!
        assertEquals(5, parsed.size)

        val chernihiv = parsed.first { it.raionId == "r_chn_chernihiv" }
        assertEquals(com.example.data.model.AirAlertLevel.YELLOW, chernihiv.alertLevel)

        val berestyn = parsed.first { it.raionId == "r_kha_berestyn" }
        assertEquals(com.example.data.model.AirAlertLevel.YELLOW, berestyn.alertLevel)

        val kupiansk = parsed.first { it.raionId == "r_kha_kupiansk" }
        assertEquals(com.example.data.model.AirAlertLevel.RED, kupiansk.alertLevel)

        // Kharkiv city-community State item must map ONLY to r_kha_kharkiv, NOT oblast-wide kharkiv
        assertTrue(parsed.none { it.oblastId == "kharkiv" && it.raionId == null })
        assertEquals(
            com.example.data.model.AirAlertLevel.RED,
            parsed.first { it.raionId == "r_kha_kharkiv" }.alertLevel
        )

        // Nikopol district must stay YELLOW and NOT be overwritten by Nikopol Community RED artillery
        assertEquals(
            com.example.data.model.AirAlertLevel.YELLOW,
            parsed.first { it.raionId == "r_dni_nikopol" }.alertLevel
        )

        // 6-digit fractional ISO-8601 timestamp must match exact milliseconds (no 16-minute microsecond drift)
        val expectedMs = com.example.data.telegram.LiveAlertsFetcher.parseTimestamp("2026-12-23T04:52:51.500Z")
        val parsedMicroMs = com.example.data.telegram.LiveAlertsFetcher.parseTimestamp("2026-12-23T04:52:51.500208Z")
        assertEquals(expectedMs, parsedMicroMs)
        assertEquals(expectedMs, chernihiv.startedAtMillis)
    }
}
