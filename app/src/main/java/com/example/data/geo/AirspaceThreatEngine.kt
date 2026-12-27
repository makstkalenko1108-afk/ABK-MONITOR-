package com.example.data.geo

import com.example.data.alerts.TacticalWarningItem
import com.example.data.alerts.WarningKind
import com.example.data.model.AppLanguage
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.example.data.model.TrackStatus
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class AirspaceThreatLevel(
    val labelUk: String,
    val labelRu: String,
    val labelEn: String
) {
    CALM("ЧИСТО", "ЧИСТО", "CLEAR"),
    ELEVATED("ПІДВИЩЕНА", "ПОВЫШЕННАЯ", "ELEVATED"),
    HIGH("ВИСОКА", "ВЫСОКАЯ", "HIGH"),
    CRITICAL("КРИТИЧНА", "КРИТИЧЕСКАЯ", "CRITICAL"),
    MASSIVE("МАСОВАНА", "МАССИРОВАННАЯ", "MASSIVE");

    fun labelFor(language: AppLanguage): String = when (language) {
        AppLanguage.UK -> labelUk
        AppLanguage.RU -> labelRu
        AppLanguage.EN -> labelEn
    }
}

data class AirspaceThreatAssessment(
    val score: Int,
    val level: AirspaceThreatLevel,
    val activeTracksCount: Int,
    val totalUnits: Int,
    val corroboratedCount: Int,
    val weaponCounts: Map<ThreatType, Int>,
    val dominantAxisLabel: String?,
    val closestThreat: TargetAccuracyEngine.ClosestThreatInfo?
)

/**
 * Pure situational-awareness scoring and tactical briefing generator computed strictly
 * from real active targets, active official alerts, and active monitoring warnings.
 */
object AirspaceThreatEngine {

    private fun threatWeight(type: ThreatType): Int = when (type) {
        ThreatType.BALLISTIC -> 18
        ThreatType.CRUISE_MISSILE -> 14
        ThreatType.CAB_GLIDE_BOMB -> 9
        ThreatType.REACTIVE_UAV -> 8
        ThreatType.AVIATION -> 7
        ThreatType.HELICOPTER -> 5
        ThreatType.UAV -> 4
        ThreatType.RECON_DRONE -> 3
        ThreatType.AIR_ALERT, ThreatType.ALL_CLEAR, ThreatType.INFO -> 0
    }

    fun assess(
        targets: List<RadarTarget>,
        activeOblastsCount: Int,
        activeRaionsCount: Int,
        warnings: List<TacticalWarningItem> = emptyList(),
        homeCoord: LatLon? = null
    ): AirspaceThreatAssessment {
        val activeTargets = targets.filter {
            it.status != TrackStatus.STALE &&
                !it.isDowned &&
                it.threatType != ThreatType.ALL_CLEAR &&
                it.threatType != ThreatType.AIR_ALERT &&
                it.threatType != ThreatType.INFO
        }

        val weaponCounts = LinkedHashMap<ThreatType, Int>()
        var totalUnits = 0
        var corroboratedCount = 0
        var rawScore = 0

        var sumSin = 0.0
        var sumCos = 0.0
        var headingCount = 0

        for (t in activeTargets) {
            val units = t.quantity.coerceAtLeast(1)
            totalUnits += units
            weaponCounts[t.threatType] = (weaponCounts[t.threatType] ?: 0) + units
            if (t.corroboratingChannels.size >= 2) {
                corroboratedCount++
            }
            val w = threatWeight(t.threatType)
            rawScore += w + ((units - 1).coerceAtMost(8) * (w / 2).coerceAtLeast(1))
            t.headingDegrees?.let { hdg ->
                val rad = Math.toRadians(hdg.toDouble())
                sumSin += sin(rad) * units
                sumCos += cos(rad) * units
                headingCount += units
            }
        }

        val hasMassiveWarning = warnings.any { it.kind == WarningKind.MASSIVE_ATTACK }
        val hasBallisticWarning = warnings.any { it.kind == WarningKind.BALLISTIC }

        rawScore += (activeOblastsCount.coerceAtMost(12)) * 2
        rawScore += (activeRaionsCount.coerceAtMost(20)) / 2
        if (hasBallisticWarning) rawScore += 18
        if (hasMassiveWarning) rawScore += 32

        val closest = TargetAccuracyEngine.findClosestThreat(activeTargets, homeCoord)
        if (closest != null) {
            when {
                closest.distanceKm <= 35 -> rawScore += 20
                closest.distanceKm <= 75 -> rawScore += 12
                closest.distanceKm <= 140 -> rawScore += 5
            }
        }

        val score = rawScore.coerceIn(0, 100)
        val level = when {
            hasMassiveWarning || (score >= 88 && totalUnits >= 10) -> AirspaceThreatLevel.MASSIVE
            score >= 65 || (weaponCounts[ThreatType.BALLISTIC] ?: 0) > 0 -> AirspaceThreatLevel.CRITICAL
            score >= 38 -> AirspaceThreatLevel.HIGH
            score >= 12 || activeOblastsCount > 0 || totalUnits > 0 -> AirspaceThreatLevel.ELEVATED
            else -> AirspaceThreatLevel.CALM
        }

        val dominantAxisLabel = if (headingCount > 0) {
            val mag = hypot(sumSin, sumCos) / headingCount.toDouble()
            if (mag >= 0.35) {
                val meanDeg = (((Math.toDegrees(atan2(sumSin, sumCos))).toFloat() % 360f) + 360f) % 360f
                val oppositeDeg = (meanDeg + 180f) % 360f
                val fromCardinal = TargetAccuracyEngine.formatCompassCardinal(oppositeDeg)
                val toCardinal = TargetAccuracyEngine.formatCompassCardinal(meanDeg)
                "$fromCardinal → $toCardinal"
            } else {
                null
            }
        } else {
            null
        }

        return AirspaceThreatAssessment(
            score = score,
            level = level,
            activeTracksCount = activeTargets.size,
            totalUnits = totalUnits,
            corroboratedCount = corroboratedCount,
            weaponCounts = weaponCounts,
            dominantAxisLabel = dominantAxisLabel,
            closestThreat = closest
        )
    }

    fun buildTacticalBriefingText(
        assessment: AirspaceThreatAssessment,
        activeOblastsCount: Int,
        activeRaionsCount: Int,
        warnings: List<TacticalWarningItem>,
        homeLabel: String?,
        nowUtcMillis: Long,
        language: AppLanguage
    ): String {
        val kyivTime = TargetAccuracyEngine.formatKyivHm(nowUtcMillis)
        val header = when (language) {
            AppLanguage.UK -> "ABK_MONITOR • Зведення ($kyivTime Київ)"
            AppLanguage.RU -> "ABK_MONITOR • Сводка ($kyivTime Киев)"
            AppLanguage.EN -> "ABK_MONITOR • Briefing ($kyivTime Kyiv)"
        }
        val statusLine = when (language) {
            AppLanguage.UK -> "Рівень: ${assessment.level.labelFor(language)} (${assessment.score}/100)"
            AppLanguage.RU -> "Уровень: ${assessment.level.labelFor(language)} (${assessment.score}/100)"
            AppLanguage.EN -> "Level: ${assessment.level.labelFor(language)} (${assessment.score}/100)"
        }
        val alertsLine = when (language) {
            AppLanguage.UK -> "Тривоги: $activeOblastsCount обл. · $activeRaionsCount р-н"
            AppLanguage.RU -> "Тревоги: $activeOblastsCount обл. · $activeRaionsCount р-н"
            AppLanguage.EN -> "Alerts: $activeOblastsCount oblasts · $activeRaionsCount districts"
        }

        val lines = mutableListOf(header, statusLine, alertsLine)

        if (assessment.totalUnits > 0) {
            val breakdown = assessment.weaponCounts.entries.joinToString(" · ") { (type, count) ->
                "${type.shortCode} $count"
            }
            val targetsPrefix = when (language) {
                AppLanguage.UK -> "Активні цілі (${assessment.totalUnits}): "
                AppLanguage.RU -> "Активные цели (${assessment.totalUnits}): "
                AppLanguage.EN -> "Active targets (${assessment.totalUnits}): "
            }
            lines.add(targetsPrefix + breakdown)
        } else {
            lines.add(
                when (language) {
                    AppLanguage.UK -> "Активні цілі: не зафіксовано"
                    AppLanguage.RU -> "Активные цели: не зафиксированы"
                    AppLanguage.EN -> "Active targets: none tracked"
                }
            )
        }

        assessment.dominantAxisLabel?.let { axis ->
            val prefix = when (language) {
                AppLanguage.UK -> "Основний вектор: "
                AppLanguage.RU -> "Основной вектор: "
                AppLanguage.EN -> "Dominant axis: "
            }
            lines.add(prefix + axis)
        }

        assessment.closestThreat?.let { ct ->
            val sector = homeLabel?.takeIf { it.isNotBlank() } ?: when (language) {
                AppLanguage.UK -> "сектор"
                AppLanguage.RU -> "сектор"
                AppLanguage.EN -> "sector"
            }
            val etaPart = ct.etaMinutes?.let { " · ~$it хв" } ?: ""
            val prefix = when (language) {
                AppLanguage.UK -> "Найближча ($sector): "
                AppLanguage.RU -> "Ближайшая ($sector): "
                AppLanguage.EN -> "Closest ($sector): "
            }
            lines.add("$prefix${ct.target.threatType.shortCode} ${ct.target.locationLabel} (${ct.distanceKm} км, ${ct.bearingLabel}$etaPart)")
        }

        val massiveCount = warnings.count { it.kind == WarningKind.MASSIVE_ATTACK }
        val ballisticCount = warnings.count { it.kind == WarningKind.BALLISTIC }
        if (massiveCount > 0 || ballisticCount > 0) {
            lines.add(
                when (language) {
                    AppLanguage.UK -> "Попередження: балістика $ballisticCount · масовані $massiveCount"
                    AppLanguage.RU -> "Предупреждения: баллистика $ballisticCount · массир. $massiveCount"
                    AppLanguage.EN -> "Warnings: ballistic $ballisticCount · massive $massiveCount"
                }
            )
        }

        return lines.joinToString("\n")
    }
}
