package com.example

import com.example.data.model.AlertHistoryEntry
import com.example.ui.components.filterRegionAlertHistoryLastDays
import com.example.ui.components.formatDateTimeKyiv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class KyivAndAlertHistoryTest {

    @Test
    fun formatDateTimeKyivIncludesDateAndTime() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Europe/Kyiv")).apply {
            set(2026, Calendar.DECEMBER, 26, 14, 35, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val formatted = formatDateTimeKyiv(cal.timeInMillis)
        assertEquals("26.12 14:35", formatted)
    }

    @Test
    fun alertHistoryFiltersLast3DaysAndSeparatesKyivCityFromOblast() {
        val now = 1_766_750_000_000L
        val oneDayMs = 24L * 3_600_000L
        val entries = listOf(
            AlertHistoryEntry(
                id = "h1",
                regionKey = "kyiv_city",
                regionName = "м. Київ",
                oblastId = "kyiv_city",
                raionId = null,
                startedAtMillis = now - 2 * 3_600_000L,
                endedAtMillis = now - 1 * 3_600_000L,
                durationMillis = 3_600_000L,
                sourceChannel = "alerts_in_ua"
            ),
            AlertHistoryEntry(
                id = "h2",
                regionKey = "r_kyiv_bucha",
                regionName = "Бучанський район",
                oblastId = "kyiv_oblast",
                raionId = "r_kyiv_bucha",
                startedAtMillis = now - oneDayMs,
                endedAtMillis = now - oneDayMs + 1_800_000L,
                durationMillis = 1_800_000L,
                sourceChannel = "alerts_in_ua"
            ),
            AlertHistoryEntry(
                id = "h3",
                regionKey = "kyiv_oblast",
                regionName = "Київська область",
                oblastId = "kyiv_oblast",
                raionId = null,
                startedAtMillis = now - 2 * oneDayMs,
                endedAtMillis = now - 2 * oneDayMs + 2_400_000L,
                durationMillis = 2_400_000L,
                sourceChannel = "alerts_in_ua"
            ),
            AlertHistoryEntry(
                id = "h_old",
                regionKey = "kyiv_city",
                regionName = "м. Київ",
                oblastId = "kyiv_city",
                raionId = null,
                startedAtMillis = now - 4 * oneDayMs,
                endedAtMillis = now - 4 * oneDayMs + 1_800_000L,
                durationMillis = 1_800_000L,
                sourceChannel = "alerts_in_ua"
            )
        )

        val kyivOnly = filterRegionAlertHistoryLastDays(
            entries = entries,
            nowMillis = now,
            days = 3,
            oblastId = "kyiv_city",
            raionId = null,
            isStandaloneCity = true
        )
        assertEquals(listOf("h1"), kyivOnly.map { it.id })

        val buchaHistory = filterRegionAlertHistoryLastDays(
            entries = entries,
            nowMillis = now,
            days = 3,
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_bucha",
            isStandaloneCity = false
        )
        // Includes raion-specific alert + oblast-wide alert within 3 days, excludes Kyiv city
        assertTrue(buchaHistory.map { it.id }.containsAll(listOf("h2", "h3")))
        assertEquals(2, buchaHistory.size)

        val kyivOblastOnly = filterRegionAlertHistoryLastDays(
            entries = entries,
            nowMillis = now,
            days = 3,
            oblastId = "kyiv_oblast",
            raionId = null,
            isStandaloneCity = false
        )
        assertEquals(listOf("h3"), kyivOblastOnly.map { it.id })
    }
}
