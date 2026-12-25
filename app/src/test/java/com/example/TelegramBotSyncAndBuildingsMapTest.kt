package com.example

import com.example.data.geo.OsmTileEngine
import com.example.data.geo.TileStyle
import com.example.data.telegram.TelegramBotSyncManager
import com.example.data.telegram.TelegramSyncBackupPayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramBotSyncAndBuildingsMapTest {

    @Test
    fun buildingsTileUrlsUseRealOsmMirrorsWithoutDarkMatter() {
        val urls = OsmTileEngine.buildBuildingTileUrls(z = 17, x = 76601, y = 44295)
        assertTrue(urls.size >= 3)
        assertTrue(urls.any { it.contains("tile.openstreetmap.de/17/76601/44295.png") })
        assertTrue(urls.any { it.contains("tile.openstreetmap.fr/hot/17/76601/44295.png") })
        assertTrue(urls.any { it.contains("tile.openstreetmap.org/17/76601/44295.png") })
        assertFalse("Must never use Carto Dark Matter for buildings layer", urls.any { it.contains("dark_all") })
        assertEquals(19, OsmTileEngine.maxNativeZoomFor(TileStyle.BUILDINGS_DARK))
        assertEquals(19, OsmTileEngine.maxNativeZoomFor(TileStyle.BUILDINGS_LIGHT))
    }

    @Test
    fun telegramBotTokenValidationWorksStrictly() {
        assertTrue(TelegramBotSyncManager.isValidBotTokenFormat("7123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw"))
        assertFalse(TelegramBotSyncManager.isValidBotTokenFormat(""))
        assertFalse(TelegramBotSyncManager.isValidBotTokenFormat("not-a-token"))
        assertFalse(TelegramBotSyncManager.isValidBotTokenFormat("123:short"))
        assertFalse(TelegramBotSyncManager.isValidBotTokenFormat("abc:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw"))
    }

    @Test
    fun telegramDeepLinkRejectsUnsafeUsernamesAndCodes() {
        assertEquals(
            "https://t.me/abk_radar_bot?start=ABK-7K9P2Q",
            TelegramBotSyncManager.buildTelegramDeepLink("@abk_radar_bot", "abk-7k9p2q")
        )
        assertNull(TelegramBotSyncManager.buildTelegramDeepLink("bad/path?x=1", "ABK-7K9P2Q"))
        assertNull(TelegramBotSyncManager.buildTelegramDeepLink("abk_radar_bot", "bad code!"))
    }

    @Test
    fun parseBotInfoParsesValidGetMeResponse() {
        val body = """
            {"ok":true,"result":{"id":7123456789,"is_bot":true,"first_name":"ABK Radar","username":"abk_radar_bot"}}
        """.trimIndent()
        val info = TelegramBotSyncManager.parseBotInfoJson(body)
        assertNotNull(info)
        assertEquals(7123456789L, info?.id)
        assertEquals("abk_radar_bot", info?.username)
        assertEquals("ABK Radar", info?.firstName)
        assertNull(TelegramBotSyncManager.parseBotInfoJson("""{"ok":false,"description":"Unauthorized"}"""))
    }

    @Test
    fun findPairingMatchRequiresExactCode() {
        val updates = """
            {
              "ok": true,
              "result": [
                {
                  "update_id": 1,
                  "message": {
                    "text": "/start WRONG1",
                    "chat": {"id": 111, "username": "other", "first_name": "Other"}
                  }
                },
                {
                  "update_id": 2,
                  "message": {
                    "text": "/start ABK-7K9P2Q",
                    "chat": {"id": 999888, "username": "maks_ua", "first_name": "Макс"}
                  }
                }
              ]
            }
        """.trimIndent()

        val matched = TelegramBotSyncManager.findPairingMatch(updates, "ABK-7K9P2Q")
        assertNotNull(matched)
        assertEquals(999888L, matched?.chatId)
        assertEquals("maks_ua", matched?.username)
        assertEquals("Макс (@maks_ua)", matched?.displayLabel)
        assertNull(TelegramBotSyncManager.findPairingMatch(updates, "ABK-000000"))
    }

    @Test
    fun extractLatestSyncPayloadIsolatesPairedChatAndRoundTrips() {
        val payload = TelegramSyncBackupPayload(
            version = 1,
            savedAtMillis = 1735000000000L,
            homeOblastId = "kyiv",
            homeRaionId = "kyiv_city",
            homeDisplayLabel = "Київ",
            customAlertRadiusKm = 35,
            refreshIntervalSeconds = 3,
            chatNickname = "Спостерігач"
        )
        val encoded = Json.encodeToString(payload).replace("\"", "\\\"")
        val updates = """
            {
              "ok": true,
              "result": [
                {
                  "update_id": 10,
                  "message": {
                    "text": "#ABK_SYNC\n$encoded",
                    "chat": {"id": 999888}
                  }
                },
                {
                  "update_id": 11,
                  "message": {
                    "text": "#ABK_SYNC\n{\"homeDisplayLabel\":\"FAKE\"}",
                    "chat": {"id": 555555}
                  }
                }
              ]
            }
        """.trimIndent()

        val extracted = TelegramBotSyncManager.extractLatestSyncPayload(updates, pairedChatId = 999888L)
        assertNotNull(extracted)
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString<TelegramSyncBackupPayload>(extracted!!)
        assertEquals("Київ", decoded.homeDisplayLabel)
        assertEquals(35, decoded.customAlertRadiusKm)
        assertEquals(3, decoded.refreshIntervalSeconds)
    }
}
