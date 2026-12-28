package com.example

import com.example.ui.util.formatRelativeAgeUk
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatUtilsTest {

    private val baseNow = 1_700_000_000_000L

    @Test
    fun formatRelativeAgeUk_zeroOrNegative_returnsEmpty() {
        assertEquals("", formatRelativeAgeUk(0L, baseNow))
        assertEquals("", formatRelativeAgeUk(-1000L, baseNow))
    }

    @Test
    fun formatRelativeAgeUk_under45Seconds_returnsJustNow() {
        assertEquals("щойно", formatRelativeAgeUk(baseNow, baseNow))
        assertEquals("щойно", formatRelativeAgeUk(baseNow - 44_000L, baseNow))
        assertEquals("щойно", formatRelativeAgeUk(baseNow + 5_000L, baseNow))
    }

    @Test
    fun formatRelativeAgeUk_minutesHoursAndDays_formattedCorrectly() {
        assertEquals("5 хв", formatRelativeAgeUk(baseNow - 5 * 60_000L, baseNow))
        assertEquals("2 год", formatRelativeAgeUk(baseNow - 2 * 3_600_000L, baseNow))
        assertEquals("2 год 15 хв", formatRelativeAgeUk(baseNow - (2 * 3_600_000L + 15 * 60_000L), baseNow))
        assertEquals("3 дн.", formatRelativeAgeUk(baseNow - 3 * 86_400_000L, baseNow))
    }
}
