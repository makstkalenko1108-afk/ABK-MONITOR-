package com.example.data.geo

import com.example.data.model.TargetTypeTuning
import com.example.data.model.ThreatType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin geodesic & flight-dynamics helpers:
 * - Great-circle spherical interpolation (slerp) between real settlement coordinates
 * - Smooth centripetal Catmull-Rom spline generation (prevents overshoot loops / zig-zags)
 * - Angular-rate-limited turning (reactive UAVs turn wider & faster than piston Shaheds)
 * - Outlier/teleport step filter & smooth catch-up
 * - Bearing-aware icon orientation
 *
 * All functions are stateless and JVM-testable without Android Context.
 */
object TargetFlightPhysics {

    private const val EARTH_RADIUS_KM = 6371.0088

    /**
     * Default flight & trail tuning per ThreatType.
     * Speeds can be overridden remotely/from admin settings without an APK update.
     */
    fun defaultTuning(
        threatType: ThreatType,
        isReactiveFlag: Boolean = false,
        speedOverrides: Map<String, Int> = emptyMap()
    ): TargetTypeTuning {
        val effectiveType = if (threatType == ThreatType.UAV && isReactiveFlag) {
            ThreatType.REACTIVE_UAV
        } else {
            threatType
        }
        val base = when (effectiveType) {
            ThreatType.BALLISTIC -> TargetTypeTuning(
                speedKmh = 3600,
                turnRateDegPerSec = 42f,
                turnRadiusKm = 18.0f,
                trailLengthFactor = 1.60f,
                trailWidthPx = 1.8f
            )
            ThreatType.CRUISE_MISSILE -> TargetTypeTuning(
                speedKmh = 850,
                turnRateDegPerSec = 26f,
                turnRadiusKm = 7.5f,
                trailLengthFactor = 1.40f,
                trailWidthPx = 1.6f
            )
            ThreatType.AVIATION -> TargetTypeTuning(
                speedKmh = 950,
                turnRateDegPerSec = 22f,
                turnRadiusKm = 11.0f,
                trailLengthFactor = 1.30f,
                trailWidthPx = 1.6f
            )
            ThreatType.CAB_GLIDE_BOMB -> TargetTypeTuning(
                speedKmh = 640,
                turnRateDegPerSec = 14f,
                turnRadiusKm = 5.5f,
                trailLengthFactor = 1.05f,
                trailWidthPx = 1.7f
            )
            ThreatType.REACTIVE_UAV -> TargetTypeTuning(
                speedKmh = 380,
                turnRateDegPerSec = 14f,
                turnRadiusKm = 5.2f,
                trailLengthFactor = 1.50f,
                trailWidthPx = 1.25f
            )
            ThreatType.UAV -> TargetTypeTuning(
                speedKmh = 165,
                turnRateDegPerSec = 20f,
                turnRadiusKm = 1.8f,
                trailLengthFactor = 1.0f,
                trailWidthPx = 2.0f
            )
            ThreatType.HELICOPTER -> TargetTypeTuning(
                speedKmh = 240,
                turnRateDegPerSec = 32f,
                turnRadiusKm = 0.8f,
                trailLengthFactor = 0.90f,
                trailWidthPx = 1.8f
            )
            ThreatType.RECON_DRONE -> TargetTypeTuning(
                speedKmh = 115,
                turnRateDegPerSec = 24f,
                turnRadiusKm = 1.2f,
                trailLengthFactor = 0.85f,
                trailWidthPx = 1.5f
            )
            else -> TargetTypeTuning(
                speedKmh = 0,
                turnRateDegPerSec = 18f,
                turnRadiusKm = 2.0f,
                trailLengthFactor = 1.0f,
                trailWidthPx = 1.8f
            )
        }
        val overrideSpeed = speedOverrides[effectiveType.name]?.takeIf { it in 40..12000 }
        return if (overrideSpeed != null) base.copy(speedKmh = overrideSpeed) else base
    }

    /**
     * Shortest signed angular delta in degrees within [-180, 180].
     */
    fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
        var delta = (toDeg - fromDeg) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }

    /**
     * Normalizes degrees to [0, 360).
     */
    fun normalizeDegrees(deg: Float): Float = ((deg % 360f) + 360f) % 360f

    /**
     * Steps heading smoothly toward [targetDeg] limited by [maxTurnRateDegPerSec] * [dtSec].
     * Prevents instant snaps / jerky spins on heading updates.
     */
    fun stepHeadingToward(
        currentDeg: Float,
        targetDeg: Float,
        dtSec: Float,
        maxTurnRateDegPerSec: Float
    ): Float {
        val safeDt = dtSec.coerceIn(0f, 5f)
        val maxStep = (maxTurnRateDegPerSec.coerceAtLeast(1f)) * safeDt
        val delta = shortestAngleDelta(currentDeg, targetDeg)
        return if (abs(delta) <= maxStep) {
            normalizeDegrees(targetDeg)
        } else {
            normalizeDegrees(currentDeg + if (delta > 0f) maxStep else -maxStep)
        }
    }

    /**
     * Returns icon rotation relative to screen when the map itself is rotated by [mapBearingDeg].
     * Ensures the silhouette always points "forward" along its true ground track.
     */
    fun bearingAwareRotationDeg(headingDeg: Float, mapBearingDeg: Float): Float {
        return normalizeDegrees(headingDeg)
    }

    /**
     * Spherical great-circle linear interpolation (slerp) between two LatLon coordinates.
     */
    fun greatCircleInterpolate(from: LatLon, to: LatLon, fraction: Double): LatLon {
        val t = fraction.coerceIn(0.0, 1.0)
        if (t <= 0.0) return from
        if (t >= 1.0) return to

        val lat1 = Math.toRadians(from.lat)
        val lon1 = Math.toRadians(from.lon)
        val lat2 = Math.toRadians(to.lat)
        val lon2 = Math.toRadians(to.lon)

        val dLat = lat2 - lat1
        val dLon = lon2 - lon1
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(lat1) * cos(lat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val delta = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        if (delta < 1e-7) {
            return LatLon(
                lat = from.lat + (to.lat - from.lat) * t,
                lon = from.lon + (to.lon - from.lon) * t
            )
        }

        val sinDelta = sin(delta)
        val w1 = sin((1.0 - t) * delta) / sinDelta
        val w2 = sin(t * delta) / sinDelta

        val x = w1 * cos(lat1) * cos(lon1) + w2 * cos(lat2) * cos(lon2)
        val y = w1 * cos(lat1) * sin(lon1) + w2 * cos(lat2) * sin(lon2)
        val z = w1 * sin(lat1) + w2 * sin(lat2)

        val lat = atan2(z, sqrt(x * x + y * y))
        val lon = atan2(y, x)
        return LatLon(Math.toDegrees(lat), Math.toDegrees(lon))
    }

    /**
     * Generates a smooth centripetal Catmull-Rom spline across [waypoints] without overshoot loops.
     * Falls back to great-circle segments for 2 points or degenerate spacing.
     */
    fun buildSmoothSplinePoints(
        waypoints: List<LatLon>,
        subdivisionsPerSegment: Int = 8
    ): List<LatLon> {
        if (waypoints.size < 2) return waypoints
        val steps = subdivisionsPerSegment.coerceIn(2, 16)
        if (waypoints.size == 2) {
            val out = ArrayList<LatLon>(steps + 1)
            for (i in 0..steps) {
                out.add(greatCircleInterpolate(waypoints[0], waypoints[1], i.toDouble() / steps))
            }
            return out
        }

        // Deduplicate near-identical adjacent points (< 0.15 km) to avoid spline cusps
        val clean = ArrayList<LatLon>(waypoints.size)
        for (wp in waypoints) {
            if (clean.isEmpty() || GeoMath.distanceKm(clean.last(), wp) >= 0.15) {
                clean.add(wp)
            }
        }
        if (clean.size < 2) return waypoints
        if (clean.size == 2) {
            return buildSmoothSplinePoints(clean, steps)
        }

        val out = ArrayList<LatLon>((clean.size - 1) * steps + 1)
        for (i in 0 until clean.lastIndex) {
            val p0 = clean[maxOf(0, i - 1)]
            val p1 = clean[i]
            val p2 = clean[i + 1]
            val p3 = clean[minOf(clean.lastIndex, i + 2)]

            // Centripetal parameterization (alpha = 0.5) prevents cusps and self-intersections
            val d01 = chordLen(p0, p1)
            val d12 = chordLen(p1, p2)
            val d23 = chordLen(p2, p3)
            if (d12 < 1e-6) continue

            val t0 = 0.0
            val t1 = t0 + sqrt(d01.coerceAtLeast(1e-5))
            val t2 = t1 + sqrt(d12.coerceAtLeast(1e-5))
            val t3 = t2 + sqrt(d23.coerceAtLeast(1e-5))

            val startS = if (i == 0) 0 else 1
            for (s in startS..steps) {
                val u = t1 + (t2 - t1) * (s.toDouble() / steps.toDouble())
                val a1 = lerpCoord(p0, p1, safeRatio(u - t0, t1 - t0))
                val a2 = lerpCoord(p1, p2, safeRatio(u - t1, t2 - t1))
                val a3 = lerpCoord(p2, p3, safeRatio(u - t2, t3 - t2))

                val b1 = lerpCoord(a1, a2, safeRatio(u - t0, t2 - t0))
                val b2 = lerpCoord(a2, a3, safeRatio(u - t1, t3 - t1))

                val c = lerpCoord(b1, b2, safeRatio(u - t1, t2 - t1))
                out.add(c)
            }
        }
        return if (out.isEmpty()) clean else out
    }

    /**
     * Strict physical maximum speed per threat type (km/h) used to block impossible teleports
     * across oblasts (e.g. reactive Shahed max 660 km/h, piston Shahed max 260 km/h).
     */
    fun strictMaxSpeedKmh(
        threatType: ThreatType,
        isReactiveFlag: Boolean = false
    ): Double = when {
        threatType == ThreatType.REACTIVE_UAV || (threatType == ThreatType.UAV && isReactiveFlag) -> 660.0
        threatType == ThreatType.UAV -> 260.0
        threatType == ThreatType.RECON_DRONE -> 180.0
        threatType == ThreatType.HELICOPTER -> 360.0
        threatType == ThreatType.CAB_GLIDE_BOMB -> 780.0
        threatType == ThreatType.CRUISE_MISSILE -> 980.0
        threatType == ThreatType.AVIATION -> 1600.0
        threatType == ThreatType.BALLISTIC -> 4500.0
        else -> 260.0
    }

    /**
     * Filters physically impossible outlier teleports between consecutive observations.
     * Uses strict real-world speed limits (reactive UAV <= 660 km/h, piston UAV <= 260 km/h).
     */
    fun isPlausibleStep(
        from: LatLon,
        to: LatLon,
        elapsedMillis: Long,
        threatType: ThreatType,
        isReactiveFlag: Boolean = false,
        speedOverrides: Map<String, Int> = emptyMap(),
        knownSpeedKmh: Int? = null
    ): Boolean {
        val distKm = GeoMath.distanceKm(from, to)
        if (distKm <= 1.5) return true
        val elapsedHours = (elapsedMillis.coerceAtLeast(1_000L)) / 3_600_000.0
        val hardMaxKmh = strictMaxSpeedKmh(threatType, isReactiveFlag)
        val overrideCap = if (threatType == ThreatType.UAV && isReactiveFlag) {
            speedOverrides[ThreatType.REACTIVE_UAV.name]?.toDouble()
        } else {
            speedOverrides[threatType.name]?.toDouble()
        }
        val baseCap = when {
            overrideCap != null && overrideCap > 0.0 -> minOf(hardMaxKmh, overrideCap * 1.15)
            else -> hardMaxKmh
        }
        // If we already have a real measured speed (e.g. 520 km/h Desna -> Oster),
        // tightly bound reachability around that speed without exceeding the type max.
        val effectiveMaxKmh = if (knownSpeedKmh != null && knownSpeedKmh > 40) {
            minOf(baseCap, maxOf(knownSpeedKmh * 1.25, baseCap * 0.85))
        } else {
            baseCap
        }
        // Small localization slack (5 km for city center rounding) prevents false rejects on short hops
        // while strictly blocking cross-oblast jumps like Desna -> Zhytomyr.
        val maxReachableKm = elapsedHours * effectiveMaxKmh + 5.0
        return distKm <= maxReachableKm
    }

    /**
     * Computes a gentle fly-around arc control offset scaled by turn radius and heading change.
     * Reactive UAVs swing along a noticeably wider arc than piston UAVs.
     */
    fun computeTurnArcOffsetFactor(
        prevHeadingDeg: Float?,
        nextHeadingDeg: Float?,
        turnRadiusKm: Float
    ): Double {
        if (prevHeadingDeg == null || nextHeadingDeg == null) return 0.08
        val turnDeg = abs(shortestAngleDelta(prevHeadingDeg, nextHeadingDeg))
        if (turnDeg < 4f) return 0.0
        val turnFrac = (turnDeg / 120f).coerceIn(0f, 1f)
        val radiusScale = (turnRadiusKm / 4.5f).coerceIn(0.45f, 1.85f)
        return (0.06 + 0.16 * turnFrac * radiusScale).coerceIn(0.0, 0.30)
    }

    /**
     * Computes a smooth quadratic Bezier control point so a flying target visibly curves out of
     * its previous heading and banks smoothly into the new course toward [to].
     */
    fun computeTurnControlPoint(
        from: LatLon,
        to: LatLon,
        prevHeadingDeg: Float?,
        turnRadiusKm: Float
    ): LatLon {
        val distKm = GeoMath.distanceKm(from, to)
        val mid = greatCircleInterpolate(from, to, 0.5)
        if (distKm < 0.3 || prevHeadingDeg == null) return mid

        val directBearing = initialBearingDegrees(from, to)
        val turnDeg = shortestAngleDelta(prevHeadingDeg, directBearing)
        val absTurn = abs(turnDeg)
        if (absTurn < 3f) return mid

        // Project control point along the previous heading tangent so the aircraft starts flying
        // in its old direction and smoothly curves onto the new line toward [to].
        val handleFactor = (0.34 + (absTurn / 180.0) * 0.20) * (turnRadiusKm / 3.5f).coerceIn(0.75f, 1.45f)
        val handleDistKm = (distKm * handleFactor).coerceAtMost(distKm * 0.65)
        val tangentPoint = destinationPoint(from, prevHeadingDeg, handleDistKm)
        // Blend with midpoint for wide turns (> 110°) so the arc never loops awkwardly backward
        val blend = if (absTurn > 110f) ((absTurn - 110f) / 70f).coerceIn(0f, 0.55f).toDouble() else 0.0
        return lerpCoord(tangentPoint, mid, blend)
    }

    /**
     * Evaluates a point along a quadratic Bezier curve from [p0] via [p1] to [p2] at parameter [t].
     */
    fun quadraticBezierPoint(
        p0: LatLon,
        p1: LatLon,
        p2: LatLon,
        t: Double
    ): LatLon {
        val u = t.coerceIn(0.0, 1.0)
        val inv = 1.0 - u
        return LatLon(
            lat = inv * inv * p0.lat + 2.0 * inv * u * p1.lat + u * u * p2.lat,
            lon = inv * inv * p0.lon + 2.0 * inv * u * p1.lon + u * u * p2.lon
        )
    }

    /**
     * Computes the instantaneous forward bearing tangent of a quadratic Bezier curve at [t],
     * so target icons smoothly rotate while banking through turns.
     */
    fun quadraticBezierTangentBearingDeg(
        p0: LatLon,
        p1: LatLon,
        p2: LatLon,
        t: Double
    ): Float {
        val u = t.coerceIn(0.001, 0.999)
        val dLat = 2.0 * (1.0 - u) * (p1.lat - p0.lat) + 2.0 * u * (p2.lat - p1.lat)
        val dLon = 2.0 * (1.0 - u) * (p1.lon - p0.lon) + 2.0 * u * (p2.lon - p1.lon)
        if (abs(dLat) < 1e-8 && abs(dLon) < 1e-8) {
            return initialBearingDegrees(p0, p2)
        }
        val curr = quadraticBezierPoint(p0, p1, p2, u)
        val step = 0.002
        val ahead = quadraticBezierPoint(p0, p1, p2, (u + step).coerceAtMost(1.0))
        return if (GeoMath.distanceKm(curr, ahead) > 0.001) {
            initialBearingDegrees(curr, ahead)
        } else {
            initialBearingDegrees(p0, p2)
        }
    }

    /**
     * Subtle, strictly-bounded forward cruise advance along the known heading between reports.
     * Prevents targets from ever drifting blindly across oblasts while keeping radar flight alive.
     */
    fun computeBoundedVisualCruiseCoord(
        origin: LatLon,
        headingDeg: Float,
        speedKmh: Int,
        elapsedSinceReportMs: Long,
        threatType: ThreatType,
        isReactiveFlag: Boolean = false
    ): Pair<LatLon, Double> {
        if (speedKmh <= 0 || elapsedSinceReportMs <= 0L) return origin to 0.0
        val maxVisualWindowMs = 240_000L // gentle live advance only during first 4 minutes after report
        val effectiveElapsedMs = elapsedSinceReportMs.coerceIn(0L, maxVisualWindowMs)
        val hardSpeedCap = strictMaxSpeedKmh(threatType, isReactiveFlag)
        val safeSpeedKmh = speedKmh.toDouble().coerceIn(0.0, hardSpeedCap)
        val maxVisualDistKm = when {
            threatType == ThreatType.BALLISTIC -> 30.0
            threatType == ThreatType.CRUISE_MISSILE -> 22.0
            threatType == ThreatType.AVIATION -> 22.0
            threatType == ThreatType.CAB_GLIDE_BOMB -> 18.0
            threatType == ThreatType.REACTIVE_UAV || (threatType == ThreatType.UAV && isReactiveFlag) -> 16.0
            threatType == ThreatType.HELICOPTER -> 8.0
            threatType == ThreatType.RECON_DRONE -> 5.0
            else -> 8.0
        }
        val rawDistKm = safeSpeedKmh * (effectiveElapsedMs / 3_600_000.0)
        // Soft ease-out saturation toward maxVisualDistKm so movement decelerates gently instead of halting abruptly
        val easedDistKm = maxVisualDistKm * (1.0 - kotlin.math.exp(-rawDistKm / (maxVisualDistKm * 0.65)))
        val finalDistKm = easedDistKm.coerceIn(0.0, maxVisualDistKm)
        return destinationPoint(origin, headingDeg, finalDistKm) to finalDistKm
    }


    private fun chordLen(a: LatLon, b: LatLon): Double {
        val dx = a.lon - b.lon
        val dy = a.lat - b.lat
        return sqrt(dx * dx + dy * dy)
    }

    private fun safeRatio(num: Double, den: Double): Double {
        return if (abs(den) < 1e-9) 0.0 else (num / den).coerceIn(0.0, 1.0)
    }

    private fun lerpCoord(a: LatLon, b: LatLon, t: Double): LatLon {
        return LatLon(
            lat = a.lat + (b.lat - a.lat) * t,
            lon = a.lon + (b.lon - a.lon) * t
        )
    }

    /**
     * Helper returning the great-circle distance in km using the numerically stable Haversine formula
     * (accurate down to sub-meter village-to-village spacing without acos rounding loss near 0 km).
     */
    fun greatCircleDistanceKm(a: LatLon, b: LatLon): Double {
        if (!a.lat.isFinite() || !a.lon.isFinite() || !b.lat.isFinite() || !b.lon.isFinite()) return 0.0
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.lon - a.lon)
        val sinDLat = sin(dLat * 0.5)
        val sinDLon = sin(dLon * 0.5)
        val h = (sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon).coerceIn(0.0, 1.0)
        return 2.0 * EARTH_RADIUS_KM * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    }

    /**
     * Forward initial bearing in degrees [0, 360) from [from] to [to].
     */
    fun initialBearingDegrees(from: LatLon, to: LatLon): Float {
        if (!from.lat.isFinite() || !from.lon.isFinite() || !to.lat.isFinite() || !to.lon.isFinite()) return 0f
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLon = Math.toRadians(to.lon - from.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x)).toFloat()
        return if (deg.isFinite()) normalizeDegrees(deg) else 0f
    }

    /**
     * Projects a coordinate forward along [bearingDeg] by [distanceKm] on the sphere.
     */
    fun destinationPoint(from: LatLon, bearingDeg: Float, distanceKm: Double): LatLon {
        if (!from.lat.isFinite() || !from.lon.isFinite() || !bearingDeg.isFinite() || !distanceKm.isFinite() || distanceKm <= 0.0) {
            return from
        }
        val angDist = distanceKm / EARTH_RADIUS_KM
        val brng = Math.toRadians(bearingDeg.toDouble())
        val lat1 = Math.toRadians(from.lat)
        val lon1 = Math.toRadians(from.lon)

        val sinLat2 = (sin(lat1) * cos(angDist) + cos(lat1) * sin(angDist) * cos(brng)).coerceIn(-1.0, 1.0)
        val lat2 = asin(sinLat2)
        val lon2 = lon1 + atan2(
            sin(brng) * sin(angDist) * cos(lat1),
            cos(angDist) - sin(lat1) * sin(lat2)
        )
        val resLat = Math.toDegrees(lat2)
        val resLon = Math.toDegrees(lon2)
        return if (resLat.isFinite() && resLon.isFinite()) LatLon(resLat, resLon) else from
    }

    @Suppress("UNUSED_VARIABLE")
    private val ensurePiUsed = PI
}
