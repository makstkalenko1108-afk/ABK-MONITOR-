package com.example.data.geo

import com.example.data.model.LocationPrecisionLevel
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Unified accuracy, filtering, and tactical tracking engine:
 *  - #1 α-β (Kalman-style) smoothing over multi-message tracks
 *  - #2 Per-channel publication latency compensation
 *  - #3 Wording-based location precision levels & uncertainty radii
 *  - #4 Relative spatial offset ("північніше Борисполя", "на заході області")
 *  - #5 Retrospective trail refinement on higher-precision confirmation
 *  - #6 Outlier quarantine requiring corroborating confirmation
 *  - #7 Weekly speed auto-calibration by type & time-of-day
 *  - #8 Discrepancy error log (predicted vs confirmed km)
 *  - #9 Weighted channel conflict resolution with tie escalation to admin
 *  - #10 Unified UTC storage & Europe/Kyiv DST-aware formatting
 *  - #11 Orbit/circling detection & smooth orbital kinematics
 *  - #12 Group split/merge phrase detection
 *  - #13 "та сама ціль" / continuation phrase linking
 *  - #15 Launch / carrier takeoff event detection
 *  - #16 Anti-overlap icon de-confliction keeping real coordinate anchor
 *  - #17 Layer priority sorting (closest & highest danger drawn on top)
 *  - #19 Merge candidate detection for admin
 */
object TargetAccuracyEngine {

    private val kyivZone: ZoneId = ZoneId.of("Europe/Kyiv")
    private val kyivHmsFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.UK)
    private val kyivHmFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
    private val kyivDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss z", Locale.UK)

    // --- #10 Unified UTC -> Europe/Kyiv (DST-aware) formatting ---
    fun formatKyivHms(utcMillis: Long): String =
        Instant.ofEpochMilli(utcMillis).atZone(kyivZone).format(kyivHmsFormatter)

    fun formatKyivHm(utcMillis: Long): String =
        Instant.ofEpochMilli(utcMillis).atZone(kyivZone).format(kyivHmFormatter)

    fun formatKyivWithZone(utcMillis: Long): String =
        Instant.ofEpochMilli(utcMillis).atZone(kyivZone).format(kyivDateTimeFormatter)

    private val compassPointsUk = arrayOf("Пн", "ПнСх", "Сх", "ПдСх", "Пд", "ПдЗх", "Зх", "ПнЗх")

    fun formatCompassCardinal(headingDeg: Float?): String {
        if (headingDeg == null) return "—"
        val norm = ((headingDeg % 360f) + 360f) % 360f
        val idx = (((norm + 22.5f) / 45f).toInt()) % 8
        return compassPointsUk[idx]
    }

    fun formatTacticalHeading(headingDeg: Float?): String {
        if (headingDeg == null) return "—"
        val norm = ((kotlin.math.round(headingDeg).toInt() % 360) + 360) % 360
        return "${norm.toString().padStart(3, '0')}° ${formatCompassCardinal(headingDeg)}"
    }

    fun formatSourceConfidenceTag(corroboratingCount: Int, isUnconfirmed: Boolean, isStale: Boolean = false): String = when {
        isStale -> "ОСТ. ТОЧКА"
        corroboratingCount >= 2 -> "ПІДТВ. ×$corroboratingCount"
        isUnconfirmed -> "РОЗРАХ."
        else -> "1 ДЖЕР."
    }

    fun formatCompactLatLon(lat: Double, lon: Double): String {
        val ns = if (lat >= 0.0) "N" else "S"
        val ew = if (lon >= 0.0) "E" else "W"
        return String.format(Locale.US, "%.3f°%s  %.3f°%s", abs(lat), ns, abs(lon), ew)
    }

    fun estimateEtaMinutes(distanceKm: Double, speedKmh: Int, threatType: ThreatType? = null): Int? {
        if (distanceKm < 0.5) return 0
        val effectiveSpeed = when {
            speedKmh in 40..6000 -> speedKmh
            threatType == ThreatType.BALLISTIC -> 3600
            threatType == ThreatType.CRUISE_MISSILE -> 850
            threatType == ThreatType.CAB_GLIDE_BOMB -> 700
            threatType == ThreatType.REACTIVE_UAV -> 520
            threatType == ThreatType.AVIATION -> 900
            threatType == ThreatType.HELICOPTER -> 240
            threatType == ThreatType.UAV -> 175
            threatType == ThreatType.RECON_DRONE -> 110
            else -> return null
        }
        return ((distanceKm / effectiveSpeed.toDouble()) * 60.0).let { kotlin.math.round(it).toInt().coerceAtLeast(1) }
    }

    data class ClosestThreatInfo(
        val target: RadarTarget,
        val distanceKm: Int,
        val bearingFromHomeDeg: Float,
        val bearingLabel: String,
        val etaMinutes: Int?,
        val isUrgent: Boolean
    )

    /**
     * Closing-speed aware ETA: returns null when the target is clearly flying away (> 100° off bearing to home)
     * and scales ETA by radial closing velocity when approaching at an oblique angle.
     */
    fun computeClosingEtaMinutes(
        distanceKm: Double,
        bearingFromTargetToHomeDeg: Float,
        targetHeadingDeg: Float?,
        speedKmh: Int,
        threatType: ThreatType? = null
    ): Int? {
        if (!distanceKm.isFinite() || distanceKm < 0.0) return null
        if (distanceKm < 0.5) return 0
        if (targetHeadingDeg == null || !targetHeadingDeg.isFinite()) {
            return estimateEtaMinutes(distanceKm, speedKmh, threatType)
        }
        val offAngleDeg = abs(TargetFlightPhysics.shortestAngleDelta(targetHeadingDeg, bearingFromTargetToHomeDeg))
        if (offAngleDeg >= 100f) return null
        val closingFactor = cos(Math.toRadians(offAngleDeg.toDouble())).coerceAtLeast(0.32)
        val baseEta = estimateEtaMinutes(distanceKm, speedKmh, threatType) ?: return null
        return kotlin.math.round(baseEta / closingFactor).toInt().coerceAtLeast(1)
    }

    /**
     * Circular weighted blend of measured ground-track bearing and explicitly stated cardinal heading.
     */
    fun blendHeadingsDeg(
        observedDeg: Float?,
        explicitDeg: Float?,
        observedWeight: Float = 0.65f
    ): Float? {
        val obs = observedDeg?.takeIf { it.isFinite() }
        val exp = explicitDeg?.takeIf { it.isFinite() }
        if (obs == null) return exp?.let { TargetFlightPhysics.normalizeDegrees(it) }
        if (exp == null) return TargetFlightPhysics.normalizeDegrees(obs)

        val wObs = observedWeight.coerceIn(0f, 1f).toDouble()
        val wExp = 1.0 - wObs
        val obsRad = Math.toRadians(obs.toDouble())
        val expRad = Math.toRadians(exp.toDouble())
        val sinSum = sin(obsRad) * wObs + sin(expRad) * wExp
        val cosSum = cos(obsRad) * wObs + cos(expRad) * wExp
        if (sinSum * sinSum + cosSum * cosSum < 1e-8) {
            return TargetFlightPhysics.normalizeDegrees(obs)
        }
        return TargetFlightPhysics.normalizeDegrees(Math.toDegrees(atan2(sinSum, cosSum)).toFloat())
    }

    fun computeMidpoint(a: LatLon, b: LatLon): LatLon =
        TargetFlightPhysics.greatCircleInterpolate(a, b, 0.5)

    fun findClosestThreat(
        targets: List<RadarTarget>,
        homeCoord: LatLon?
    ): ClosestThreatInfo? {
        if (homeCoord == null || targets.isEmpty()) return null
        val candidates = targets.filter {
            it.status != com.example.data.model.TrackStatus.STALE &&
                !it.isDowned &&
                it.threatType != ThreatType.ALL_CLEAR
        }
        if (candidates.isEmpty()) return null
        var bestTarget: RadarTarget? = null
        var bestDistKm = Double.MAX_VALUE
        for (t in candidates) {
            val d = TargetFlightPhysics.greatCircleDistanceKm(homeCoord, t.coordinate)
            if (d < bestDistKm) {
                bestDistKm = d
                bestTarget = t
            }
        }
        val winner = bestTarget ?: return null
        val bearingFromHome = TargetFlightPhysics.initialBearingDegrees(homeCoord, winner.coordinate)
        val eta = estimateEtaMinutes(bestDistKm, winner.calculatedSpeedKmh, winner.threatType)
        val urgent = bestDistKm <= 65.0 || (eta != null && eta <= 15) ||
            winner.threatType == ThreatType.BALLISTIC || winner.threatType == ThreatType.CRUISE_MISSILE
        return ClosestThreatInfo(
            target = winner,
            distanceKm = kotlin.math.round(bestDistKm).toInt(),
            bearingFromHomeDeg = bearingFromHome,
            bearingLabel = formatTacticalHeading(bearingFromHome),
            etaMinutes = eta,
            isUrgent = urgent
        )
    }

    // --- #1 α-β (Kalman-style) smoothing ---
    data class SmoothedPoint(
        val coord: LatLon,
        val timestampMillis: Long,
        val speedKmh: Double,
        val headingDeg: Float?
    )

    fun smoothTrackPoints(
        rawPoints: List<LatLon>,
        timestampsMillis: List<Long>,
        alpha: Double = 0.62,
        beta: Double = 0.28,
        maxPlausibleSpeedKmh: Double = 5600.0
    ): List<SmoothedPoint> {
        if (rawPoints.isEmpty()) return emptyList()
        val firstValidIdx = rawPoints.indexOfFirst { it.lat.isFinite() && it.lon.isFinite() }
        if (firstValidIdx < 0) return emptyList()

        val firstPt = rawPoints[firstValidIdx]
        val firstTs = timestampsMillis.getOrElse(firstValidIdx) { 0L }
        val out = ArrayList<SmoothedPoint>(rawPoints.size)
        out.add(SmoothedPoint(firstPt, firstTs, 0.0, null))
        if (firstValidIdx == rawPoints.lastIndex) return out

        var estLat = firstPt.lat
        var estLon = firstPt.lon
        var velLatPerSec = 0.0
        var velLonPerSec = 0.0
        var velocityInitialized = false

        for (i in (firstValidIdx + 1) until rawPoints.size) {
            val raw = rawPoints[i]
            if (!raw.lat.isFinite() || !raw.lon.isFinite()) continue
            val prevOut = out.last()
            val prevT = prevOut.timestampMillis
            val currT = timestampsMillis.getOrElse(i) { prevT + 60_000L }
            val dtSec = ((currT - prevT).coerceAtLeast(1_000L)) / 1000.0

            // Reject physically impossible single-report spikes (typo/misparse)
            val rawStepKm = TargetFlightPhysics.greatCircleDistanceKm(prevOut.coord, raw)
            val rawSpeedKmh = rawStepKm / (dtSec / 3600.0)
            if (rawSpeedKmh > maxPlausibleSpeedKmh && rawStepKm > 45.0) {
                continue
            }

            if (!velocityInitialized && dtSec >= 1.0) {
                velLatPerSec = (raw.lat - estLat) / dtSec
                velLonPerSec = (raw.lon - estLon) / dtSec
                velocityInitialized = true
                val hdg = if (rawStepKm > 0.05) TargetFlightPhysics.initialBearingDegrees(prevOut.coord, raw) else null
                estLat = raw.lat
                estLon = raw.lon
                out.add(SmoothedPoint(raw, currT, rawSpeedKmh.coerceIn(0.0, maxPlausibleSpeedKmh), hdg))
                continue
            }

            val predLat = estLat + velLatPerSec * dtSec
            val predLon = estLon + velLonPerSec * dtSec
            val resLat = raw.lat - predLat
            val resLon = raw.lon - predLon
            val nextLat = predLat + alpha * resLat
            val nextLon = predLon + alpha * resLon
            if (!nextLat.isFinite() || !nextLon.isFinite()) continue

            estLat = nextLat
            estLon = nextLon
            velLatPerSec += (beta / dtSec) * resLat
            velLonPerSec += (beta / dtSec) * resLon

            val prevCoord = prevOut.coord
            val currCoord = LatLon(estLat, estLon)
            val distKm = TargetFlightPhysics.greatCircleDistanceKm(prevCoord, currCoord)
            val speedKmh = (distKm / (dtSec / 3600.0)).coerceIn(0.0, maxPlausibleSpeedKmh)
            val hdg = if (distKm > 0.05) TargetFlightPhysics.initialBearingDegrees(prevCoord, currCoord) else prevOut.headingDeg
            out.add(SmoothedPoint(currCoord, currT, speedKmh, hdg))
        }
        return out
    }

    // --- #2 Per-channel publication latency tracker ---
    class ChannelLatencyTracker(private val maxSamplesPerChannel: Int = 25) {
        private val samplesByChannel = HashMap<String, ArrayDeque<Long>>()

        fun recordSample(channel: String, eventTimeMillis: Long, receivedTimeMillis: Long) {
            val lag = (receivedTimeMillis - eventTimeMillis).coerceIn(0L, 15 * 60_000L)
            val key = channel.lowercase(Locale.ROOT).trim()
            val q = samplesByChannel.getOrPut(key) { ArrayDeque() }
            if (q.size >= maxSamplesPerChannel) q.removeFirst()
            q.addLast(lag)
        }

        fun typicalDelayMs(channel: String): Long {
            val q = samplesByChannel[channel.lowercase(Locale.ROOT).trim()] ?: return 0L
            if (q.isEmpty()) return 0L
            val sorted = q.sorted()
            return sorted[sorted.size / 2]
        }

        fun compensateCoordinate(
            coord: LatLon,
            headingDeg: Float?,
            speedKmh: Int,
            channel: String
        ): LatLon {
            val delayMs = typicalDelayMs(channel)
            if (delayMs <= 5_000L || headingDeg == null || speedKmh <= 0) return coord
            val hours = delayMs / 3_600_000.0
            val distKm = (speedKmh * hours).coerceAtMost(28.0)
            return TargetFlightPhysics.destinationPoint(coord, headingDeg, distKm)
        }
    }

    // --- #3 Location precision level from wording ---
    private val explicitDistanceRegex = Regex("""(?<!\d)(\d{1,3}(?:[.,]\d)?)\s*км(?![а-яіїєґёa-z0-9])""")
    private val courseClauseSplitRegex = Regex("""(?:,\s*|\s+)(курс(?:ом)?\s+|в\s+напрямку\s+|напрям(?:ок|ом)?\s+|летит[ьи]?\s+на\s+|рухає?ться\s+на\s+|вектор\s+|->|→)""")

    fun extractLocationClauseBeforeCourse(lowerText: String): String {
        val match = courseClauseSplitRegex.find(lowerText) ?: return lowerText
        return lowerText.substring(0, match.range.first).trim().ifEmpty { lowerText }
    }

    fun parseLocationPrecision(lowerText: String, hasCityMatch: Boolean, hasOblastOnly: Boolean): LocationPrecisionLevel {
        val t = " $lowerText "
        return when {
            explicitDistanceRegex.containsMatchIn(t) && hasCityMatch ->
                LocationPrecisionLevel.NEARBY
            Regex("""[\s,.;:()\-](над|прямо\s+над|над\s+самим|в\s+центрі|в\s+межах\s+міста|центр)\s*[а-яіїєґ]""").containsMatchIn(t) ->
                LocationPrecisionLevel.DIRECT_OVER
            Regex("""[\s,.;:()\-](біля|поблизу|возле|около|рядом\s+с|неподалік|під|в\s+околицях|на\s+околиці|околиці)\s*[а-яіїєґ]""").containsMatchIn(t) ->
                LocationPrecisionLevel.NEARBY
            Regex("""[\s,.;:()\-](в\s+районі|в\s+районе|р-н|району|районі)[\s,.;:()\-]""").containsMatchIn(t) ->
                LocationPrecisionLevel.IN_RAION
            hasOblastOnly || Regex("""[\s,.;:()\-](на\s+[а-яіїєґ]+щин[іие]|в\s+[а-яіїєґ]+ській\s+області|[а-яіїєґ]+ська\s+обл)""").containsMatchIn(t) ->
                LocationPrecisionLevel.IN_OBLAST
            hasCityMatch -> LocationPrecisionLevel.DIRECT_OVER
            else -> LocationPrecisionLevel.IN_RAION
        }
    }

    /**
     * Computes a refined uncertainty radius (km) combining explicit coordinates, explicit km offsets,
     * and wording precision so map uncertainty circles faithfully reflect real report accuracy.
     */
    fun computeRefinedPrecisionRadiusKm(
        precisionLevel: LocationPrecisionLevel,
        relativeOffset: RelativeOffset?,
        hasExplicitCoord: Boolean
    ): Double = when {
        hasExplicitCoord -> 0.5
        relativeOffset != null && relativeOffset.isExplicitDistance ->
            (relativeOffset.distanceKm * 0.25).coerceIn(2.5, 8.0)
        relativeOffset != null -> minOf(precisionLevel.defaultRadiusKm, 10.0)
        else -> precisionLevel.defaultRadiusKm
    }

    // --- #4 Relative spatial offset from cardinal/intercardinal modifiers + explicit km distances ---
    data class RelativeOffset(
        val bearingDeg: Float,
        val distanceKm: Double,
        val isExplicitDistance: Boolean = false
    )

    fun parseRelativeOffset(lowerText: String, isOblastLevel: Boolean = false): RelativeOffset? {
        val clause = extractLocationClauseBeforeCourse(lowerText)
        val explicitKm = explicitDistanceRegex.find(clause)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace(',', '.')
            ?.toDoubleOrNull()
            ?.takeIf { it in 1.0..180.0 }
        val baseKm = explicitKm ?: if (isOblastLevel) 42.0 else 12.0
        val hasExplicit = explicitKm != null
        return when {
            clause.contains("північно-схід") || clause.contains("північний схід") || clause.contains("північного сходу") ||
                clause.contains("северо-восток") || clause.contains("на північному сході") ||
                clause.contains("пн-сх") || clause.contains("пн.-сх.") || clause.contains("св від") ->
                RelativeOffset(45f, baseKm, hasExplicit)
            clause.contains("південно-схід") || clause.contains("південний схід") || clause.contains("південного сходу") ||
                clause.contains("юго-восток") || clause.contains("на південному сході") ||
                clause.contains("пд-сх") || clause.contains("пд.-сх.") || clause.contains("юв від") ->
                RelativeOffset(135f, baseKm, hasExplicit)
            clause.contains("південно-захід") || clause.contains("південний захід") || clause.contains("південного заходу") ||
                clause.contains("юго-запад") || clause.contains("на південному заході") ||
                clause.contains("пд-зх") || clause.contains("пд.-зх.") || clause.contains("юз від") ->
                RelativeOffset(225f, baseKm, hasExplicit)
            clause.contains("північно-захід") || clause.contains("північний захід") || clause.contains("північного заходу") ||
                clause.contains("северо-запад") || clause.contains("на північному заході") ||
                clause.contains("пн-зх") || clause.contains("пн.-зх.") || clause.contains("сз від") ->
                RelativeOffset(315f, baseKm, hasExplicit)
            clause.contains("північніше") || clause.contains("на північ від") || clause.contains("до півночі від") ||
                clause.contains("севернее") || clause.contains("северней") || clause.contains("к северу от") ||
                clause.contains("на півночі") || clause.contains("на севере") ->
                RelativeOffset(0f, baseKm, hasExplicit)
            clause.contains("східніше") || clause.contains("на схід від") || clause.contains("восточнее") ||
                clause.contains("восточней") || clause.contains("к востоку от") ||
                clause.contains("на сході") || clause.contains("на востоке") ->
                RelativeOffset(90f, baseKm, hasExplicit)
            clause.contains("південніше") || clause.contains("на південь від") || clause.contains("южнее") ||
                clause.contains("южней") || clause.contains("к югу от") ||
                clause.contains("на півдні") || clause.contains("на юге") ->
                RelativeOffset(180f, baseKm, hasExplicit)
            clause.contains("західніше") || clause.contains("на захід від") || clause.contains("западнее") ||
                clause.contains("западней") || clause.contains("к западу от") ||
                clause.contains("на заході") || clause.contains("на западе") ->
                RelativeOffset(270f, baseKm, hasExplicit)
            else -> null
        }
    }

    fun applyRelativeOffset(anchor: LatLon, offset: RelativeOffset?): LatLon {
        if (offset == null || offset.distanceKm <= 0.1) return anchor
        return TargetFlightPhysics.destinationPoint(anchor, offset.bearingDeg, offset.distanceKm)
    }

    // --- #5 Retrospective trail correction ---
    fun refineTrailRetrospectively(
        waypoints: List<LatLon>,
        confirmedCoord: LatLon,
        blendStrength: Double = 0.35
    ): List<LatLon> {
        if (waypoints.size < 2) return listOf(confirmedCoord)
        val last = waypoints.last()
        val deltaLat = confirmedCoord.lat - last.lat
        val deltaLon = confirmedCoord.lon - last.lon
        return waypoints.mapIndexed { idx, p ->
            val progress = idx.toDouble() / waypoints.lastIndex.coerceAtLeast(1)
            val w = progress * progress * blendStrength
            if (idx == waypoints.lastIndex) confirmedCoord
            else LatLon(p.lat + deltaLat * w, p.lon + deltaLon * w)
        }
    }

    // --- #6 Outlier quarantine requiring a 2nd corroborating report ---
    data class QuarantinedCandidate(val coord: LatLon, val channel: String, val timestampMillis: Long)

    class OutlierQuarantineTracker(private val windowMs: Long = 180_000L, private val confirmRadiusKm: Double = 28.0) {
        private val pendingByTrack = HashMap<String, QuarantinedCandidate>()

        /** Returns true if the point should be ACCEPTED (either plausible or corroborated by a 2nd report). */
        fun evaluate(
            trackKey: String,
            previousCoord: LatLon?,
            candidate: LatLon,
            elapsedMillis: Long,
            threatType: ThreatType,
            channel: String,
            nowMillis: Long
        ): Boolean {
            if (previousCoord == null) return true
            if (TargetFlightPhysics.isPlausibleStep(previousCoord, candidate, elapsedMillis, threatType)) {
                pendingByTrack.remove(trackKey)
                return true
            }
            val existing = pendingByTrack[trackKey]
            if (existing != null &&
                (nowMillis - existing.timestampMillis) <= windowMs &&
                TargetFlightPhysics.greatCircleDistanceKm(existing.coord, candidate) <= confirmRadiusKm
            ) {
                pendingByTrack.remove(trackKey)
                return true
            }
            pendingByTrack[trackKey] = QuarantinedCandidate(candidate, channel, nowMillis)
            return false
        }

        fun quarantinedCount(): Int = pendingByTrack.size
    }

    // --- #7 Auto-calibration of speeds by type and time-of-day (day/night) ---
    data class SpeedObservation(val threatType: ThreatType, val speedKmh: Int, val isNight: Boolean)

    fun autoCalibrateSpeeds(observations: List<SpeedObservation>): Map<String, Int> {
        return observations
            .filter { it.speedKmh in 60..6000 }
            .groupBy { it.threatType.name }
            .mapValues { (_, list) ->
                val sorted = list.map { it.speedKmh }.sorted()
                val trimmed = if (sorted.size >= 8) {
                    val drop = (sorted.size * 0.1).toInt().coerceAtLeast(1)
                    sorted.subList(drop, sorted.size - drop)
                } else {
                    sorted
                }
                trimmed[trimmed.size / 2]
            }
    }

    // --- #8 Discrepancy log (admin QA metrics) ---
    data class DiscrepancyRecord(
        val trackId: String,
        val threatType: ThreatType,
        val predictedCoord: LatLon,
        val confirmedCoord: LatLon,
        val errorKm: Double,
        val recordedAtUtcMillis: Long
    )

    class DiscrepancyTracker(private val maxRecords: Int = 200) {
        private val records = ArrayDeque<DiscrepancyRecord>()

        fun record(trackId: String, threatType: ThreatType, predicted: LatLon, confirmed: LatLon, nowUtcMillis: Long) {
            val errKm = TargetFlightPhysics.greatCircleDistanceKm(predicted, confirmed)
            if (records.size >= maxRecords) records.removeFirst()
            records.addLast(DiscrepancyRecord(trackId, threatType, predicted, confirmed, errKm, nowUtcMillis))
        }

        fun averageErrorKmByType(): Map<ThreatType, Double> =
            records.groupBy { it.threatType }.mapValues { (_, list) -> list.map { it.errorKm }.average() }

        fun snapshot(): List<DiscrepancyRecord> = records.toList()
    }

    // --- #9 Weighted channel conflict resolution ---
    sealed class ConflictOutcome {
        data class Winner(val optionKey: String, val confidenceRatio: Double) : ConflictOutcome()
        data class NeedsAdminReview(val candidates: List<String>) : ConflictOutcome()
    }

    data class ChannelVote(val channel: String, val optionKey: String, val reliabilityWeight: Double, val timestampMillis: Long)

    fun resolveChannelConflict(votes: List<ChannelVote>, windowMillis: Long = 120_000L): ConflictOutcome {
        if (votes.isEmpty()) return ConflictOutcome.NeedsAdminReview(emptyList())
        val latest = votes.maxOf { it.timestampMillis }
        val inWindow = votes.filter { latest - it.timestampMillis <= windowMillis }
        val totals = inWindow.groupBy { it.optionKey }
            .mapValues { (_, list) -> list.sumOf { it.reliabilityWeight.coerceAtLeast(0.1) } }
            .entries.sortedByDescending { it.value }
        if (totals.size == 1) return ConflictOutcome.Winner(totals[0].key, 1.0)
        val top = totals[0]
        val second = totals[1]
        val sum = totals.sumOf { it.value }.coerceAtLeast(0.001)
        return if (abs(top.value - second.value) <= 0.15 * sum) {
            ConflictOutcome.NeedsAdminReview(totals.map { it.key })
        } else {
            ConflictOutcome.Winner(top.key, top.value / sum)
        }
    }

    // --- #11 Orbit / circling mode detection & kinematics ---
    private val circlingTokens = listOf(
        "кружляє", "кружит", "крутиться", "круги", "накручує", "маневрує", "маневрирует", "висить", "висячий", "баражує", "барражирует"
    )

    fun isCirclingOrManeuveringPhrase(lowerText: String): Boolean =
        circlingTokens.any { lowerText.contains(it) }

    data class OrbitState(val coord: LatLon, val tangentHeadingDeg: Float)

    fun computeOrbitState(
        center: LatLon,
        radiusKm: Double,
        nowMillis: Long,
        periodSeconds: Double = 36.0
    ): OrbitState {
        val omega = (2.0 * PI) / (periodSeconds * 1000.0)
        val angleRad = (nowMillis * omega) % (2.0 * PI)
        val bearingDeg = Math.toDegrees(angleRad).toFloat()
        val pos = TargetFlightPhysics.destinationPoint(center, bearingDeg, radiusKm.coerceIn(1.5, 18.0))
        val tangentHeading = TargetFlightPhysics.normalizeDegrees(bearingDeg + 90f)
        return OrbitState(pos, tangentHeading)
    }

    // --- #12 Group split / merge phrase detection ---
    enum class GroupAction { NONE, SPLIT, MERGE }

    fun detectGroupAction(lowerText: String): GroupAction = when {
        lowerText.contains("розділил") || lowerText.contains("разделил") || lowerText.contains("розбіг") -> GroupAction.SPLIT
        lowerText.contains("об'єднал") || lowerText.contains("объединил") || lowerText.contains("злилис") || lowerText.contains("слилис") -> GroupAction.MERGE
        else -> GroupAction.NONE
    }

    // --- #13 Track continuation ("та сама ціль", "продовжує рух") ---
    private val continuationTokens = listOf(
        "та сама ціль", "та же цель", "продовжує рух", "продолжает движение", "повторно", "на тому ж курсі", "на том же курсе", "та ж сама"
    )

    fun isSameTargetContinuationPhrase(lowerText: String): Boolean =
        continuationTokens.any { lowerText.contains(it) }

    // --- #15 Launch / takeoff event phrase detection ---
    private val launchTokens = listOf(
        "пуск", "пуски", "зліт", "взлёт", "взлет", "підняття", "піднялись", "злетів", "взлетел"
    )

    fun isLaunchOrTakeoffPhrase(lowerText: String): Boolean =
        launchTokens.any { lowerText.contains(it) }

    // --- #16 Anti-overlap screen de-confliction (keeps real geo coordinate!) ---
    fun resolveAntiOverlapPositions(
        xs: FloatArray,
        ys: FloatArray,
        count: Int,
        minSeparationPx: Float = 38f,
        iterations: Int = 3
    ) {
        if (count < 2) return
        val minSepSq = minSeparationPx * minSeparationPx
        repeat(iterations) {
            for (i in 0 until count) {
                for (j in i + 1 until count) {
                    val dx = xs[j] - xs[i]
                    val dy = ys[j] - ys[i]
                    val dSq = dx * dx + dy * dy
                    if (dSq < minSepSq) {
                        val d = if (dSq > 0.001f) hypot(dx, dy) else 0.01f
                        val push = (minSeparationPx - d) * 0.5f
                        val ux = if (dSq > 0.001f) dx / d else cos((i + j).toFloat())
                        val uy = if (dSq > 0.001f) dy / d else sin((i + j).toFloat())
                        xs[i] -= ux * push
                        ys[i] -= uy * push
                        xs[j] += ux * push
                        ys[j] += uy * push
                    }
                }
            }
        }
    }

    // --- #17 Layer priority sorting (lowest priority drawn first -> closest & highest danger on TOP) ---
    fun sortTargetsForLayerPriority(
        targets: List<RadarTarget>,
        homeCoord: LatLon?
    ): List<RadarTarget> {
        return targets.sortedWith(
            compareBy<RadarTarget> { it.threatType.priority }
                .thenByDescending { t ->
                    homeCoord?.let { TargetFlightPhysics.greatCircleDistanceKm(it, t.coordinate) } ?: 1000.0
                }
        )
    }

    // --- #19 Merge candidate detection for admin ---
    data class MergeCandidate(val idA: String, val idB: String, val distanceKm: Double, val headingDiffDeg: Float)

    fun detectMergeCandidates(
        targets: List<RadarTarget>,
        maxDistanceKm: Double = 14.0,
        maxHeadingDiffDeg: Float = 28f
    ): List<MergeCandidate> {
        val out = mutableListOf<MergeCandidate>()
        for (i in targets.indices) {
            for (j in i + 1 until targets.size) {
                val a = targets[i]
                val b = targets[j]
                if (a.threatType != b.threatType || a.isDowned || b.isDowned) continue
                val dist = TargetFlightPhysics.greatCircleDistanceKm(a.coordinate, b.coordinate)
                if (dist > maxDistanceKm) continue
                val ha = a.headingDegrees ?: continue
                val hb = b.headingDegrees ?: continue
                val hDiff = abs(TargetFlightPhysics.shortestAngleDelta(ha, hb))
                if (hDiff <= maxHeadingDiffDeg) {
                    out.add(MergeCandidate(a.id, b.id, dist, hDiff))
                }
            }
        }
        return out
    }
}
