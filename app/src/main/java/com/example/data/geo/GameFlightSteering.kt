package com.example.data.geo

import com.example.data.model.ThreatType
import kotlin.math.abs
import kotlin.math.cos

/**
 * Per-target continuous kinematic flight state inspired by arcade/tactical radar games.
 * Each track owns its own position, nose heading, roll/bank angle, goal city, and curved wake trail,
 * so updating one target never resets or snaps another target mid-turn.
 */
class TrackFlightState(
    var currentCoord: LatLon,
    var currentHeadingDeg: Float,
    var goalCoord: LatLon,
    var baseReportedCoord: LatLon,
    var reportedHeadingDeg: Float?,
    var speedKmh: Int,
    var threatType: ThreatType,
    var isReactive: Boolean,
    var isStationary: Boolean,
    var lastReportMillis: Long,
    var currentBankDeg: Float = 0f,
    var isTurning: Boolean = false,
    var turnDirection: Int = 0, // -1 left, 0 straight, +1 right
    var hasAlignedWithGoal: Boolean = true,
    val wakeTrail: ArrayDeque<LatLon> = ArrayDeque(24)
) {
    init {
        wakeTrail.addLast(currentCoord)
    }

    fun pushWakePoint(point: LatLon) {
        val last = wakeTrail.lastOrNull()
        if (last == null || GeoMath.distanceKm(last, point) >= 0.45) {
            wakeTrail.addLast(point)
            while (wakeTrail.size > MAX_WAKE_POINTS) {
                wakeTrail.removeFirst()
            }
        }
    }

    companion object {
        const val MAX_WAKE_POINTS = 22
    }
}

/**
 * Stateless pure-Kotlin steering & banking controller for game-like smooth radar target flight.
 * - Flies straight along [TrackFlightState.currentHeadingDeg].
 * - When a new city off to the side is reported, smoothly banks and curves toward that city
 *   instead of snapping or sliding sideways.
 * - Levels out wings when heading aligns with the destination city.
 */
object GameFlightSteering {

    /**
     * Visual time compression factor so real-world 165–850 km/h movement reads smoothly and
     * clearly as alive flight while remaining strictly bounded around the reported city.
     */
    const val VISUAL_TURN_SPEED_BOOST = 2.6f
    const val MAX_BANK_DEG = 28f
    private const val GOAL_ARRIVAL_RADIUS_KM = 1.6

    /**
     * Updates or initializes a track's goal when a new target snapshot arrives.
     * Never snaps a flying target backward unless the jump is physically implausible (teleport).
     */
    fun applyTargetReport(
        existing: TrackFlightState?,
        trackCoord: LatLon,
        headingDeg: Float?,
        speedKmh: Int,
        threatType: ThreatType,
        isReactive: Boolean,
        isStationary: Boolean,
        lastReportMillis: Long,
        nowMillis: Long,
        speedOverrides: Map<String, Int> = emptyMap()
    ): TrackFlightState {
        val safeCoord = if (trackCoord.lat.isFinite() && trackCoord.lon.isFinite()) {
            trackCoord
        } else {
            existing?.currentCoord ?: LatLon(48.62, 31.35)
        }
        val safeHeading = headingDeg?.takeIf { it.isFinite() }?.let { TargetFlightPhysics.normalizeDegrees(it) }
        if (existing == null) {
            val initHdg = safeHeading ?: 0f
            return TrackFlightState(
                currentCoord = safeCoord,
                currentHeadingDeg = TargetFlightPhysics.normalizeDegrees(initHdg),
                goalCoord = safeCoord,
                baseReportedCoord = safeCoord,
                reportedHeadingDeg = safeHeading,
                speedKmh = speedKmh,
                threatType = threatType,
                isReactive = isReactive,
                isStationary = isStationary,
                lastReportMillis = lastReportMillis,
                hasAlignedWithGoal = true
            )
        }

        existing.threatType = threatType
        existing.isReactive = isReactive
        existing.speedKmh = speedKmh
        existing.isStationary = isStationary

        if (isStationary) {
            existing.currentCoord = safeCoord
            existing.goalCoord = safeCoord
            existing.baseReportedCoord = safeCoord
            existing.reportedHeadingDeg = safeHeading
            existing.currentBankDeg = 0f
            existing.isTurning = false
            existing.turnDirection = 0
            existing.hasAlignedWithGoal = true
            existing.lastReportMillis = lastReportMillis
            return existing
        }

        val jumpFromCurrentKm = GeoMath.distanceKm(existing.currentCoord, safeCoord)
        val reportMovedKm = GeoMath.distanceKm(existing.baseReportedCoord, safeCoord)

        // Snap only if the target jumped unrealistically far (e.g. completely different oblast / reassignment)
        val elapsedMs = (lastReportMillis - existing.lastReportMillis).coerceIn(15_000L, 600_000L)
        val maxPlausibleJump = !TargetFlightPhysics.isPlausibleStep(
            from = existing.currentCoord,
            to = safeCoord,
            elapsedMillis = maxOf(elapsedMs, (nowMillis - existing.lastReportMillis).coerceAtLeast(30_000L)),
            threatType = threatType,
            isReactiveFlag = isReactive,
            speedOverrides = speedOverrides,
            knownSpeedKmh = speedKmh.takeIf { it > 40 }
        ) && jumpFromCurrentKm > 120.0

        if (maxPlausibleJump) {
            existing.currentCoord = safeCoord
            existing.goalCoord = safeCoord
            existing.baseReportedCoord = safeCoord
            existing.reportedHeadingDeg = safeHeading
            existing.currentHeadingDeg = TargetFlightPhysics.normalizeDegrees(safeHeading ?: existing.currentHeadingDeg)
            existing.currentBankDeg = 0f
            existing.isTurning = false
            existing.turnDirection = 0
            existing.hasAlignedWithGoal = true
            existing.wakeTrail.clear()
            existing.wakeTrail.addLast(safeCoord)
            existing.lastReportMillis = lastReportMillis
            return existing
        }

        if (reportMovedKm > 0.35 || lastReportMillis > existing.lastReportMillis) {
            existing.baseReportedCoord = safeCoord
            existing.goalCoord = safeCoord
            existing.reportedHeadingDeg = safeHeading ?: existing.reportedHeadingDeg
            existing.lastReportMillis = lastReportMillis
            if (jumpFromCurrentKm > GOAL_ARRIVAL_RADIUS_KM) {
                // New city reported! Enter smooth turn-and-intercept mode toward that city.
                existing.hasAlignedWithGoal = false
            }
        } else if (safeHeading != null) {
            existing.reportedHeadingDeg = safeHeading
        }

        return existing
    }

    /**
     * Advances a single target by [dtSeconds] (clamped to <= 0.1s for frame-drop safety).
     * Returns true if the target moved or rotated noticeably this frame.
     */
    fun step(
        state: TrackFlightState,
        dtSeconds: Float,
        nowMillis: Long,
        speedOverrides: Map<String, Int> = emptyMap()
    ): Boolean {
        if (state.isStationary) {
            state.currentBankDeg = 0f
            state.isTurning = false
            state.turnDirection = 0
            return false
        }
        val dt = dtSeconds.coerceIn(0.001f, 0.10f)
        val tuning = TargetFlightPhysics.defaultTuning(
            threatType = state.threatType,
            isReactiveFlag = state.isReactive,
            speedOverrides = speedOverrides
        )
        val baseTurnRate = (tuning.turnRateDegPerSec * VISUAL_TURN_SPEED_BOOST).coerceIn(28f, 115f)
        val distToGoalKm = GeoMath.distanceKm(state.currentCoord, state.goalCoord)
        val effSpeedKmh = state.speedKmh.takeIf { it > 0 } ?: tuning.speedKmh

        if (!state.hasAlignedWithGoal && distToGoalKm > GOAL_ARRIVAL_RADIUS_KM) {
            // --- INTERCEPT / TURN TOWARD NEW CITY ---
            val desiredBearing = TargetFlightPhysics.initialBearingDegrees(state.currentCoord, state.goalCoord)
            val deltaDeg = TargetFlightPhysics.shortestAngleDelta(state.currentHeadingDeg, desiredBearing)
            val absDelta = abs(deltaDeg)

            // Turn harder when the target city is closer & sharply to the side (prevents wide orbiting misses)
            val proximityBoost = (14.0 / distToGoalKm.coerceAtLeast(3.0)).toFloat().coerceIn(1.0f, 3.2f)
            val dynamicTurnRate = (baseTurnRate * proximityBoost).coerceAtMost(210f)

            val prevHdg = state.currentHeadingDeg
            val nextHdg = TargetFlightPhysics.stepHeadingToward(
                currentDeg = prevHdg,
                targetDeg = desiredBearing,
                dtSec = dt,
                maxTurnRateDegPerSec = dynamicTurnRate
            )
            val actualTurnDelta = TargetFlightPhysics.shortestAngleDelta(prevHdg, nextHdg)
            state.currentHeadingDeg = nextHdg
            state.isTurning = absDelta > 4f
            state.turnDirection = when {
                actualTurnDelta > 0.05f -> 1
                actualTurnDelta < -0.05f -> -1
                else -> 0
            }

            // Smooth arcade roll/bank into the turn
            val turnRatio = (actualTurnDelta / (dynamicTurnRate * dt).coerceAtLeast(0.01f)).coerceIn(-1f, 1f)
            val targetBank = (turnRatio * MAX_BANK_DEG * (absDelta / 30f).coerceIn(0.25f, 1.0f))
            state.currentBankDeg += (targetBank - state.currentBankDeg) * (dt * 6.5f).coerceIn(0f, 1f)

            // Move FORWARD along the nose direction (curves smoothly into the city!)
            // Gently slow down while turning > 55 deg so the arc stays tight and readable like a game.
            val cornerSlowdown = if (absDelta > 55f) 0.58f else if (absDelta > 25f) 0.82f else 1.0f
            // Fast responsive catch-up speed scaled to distance so turns complete in ~1.5–4.5s visually
            val catchUpSpeedKmh = (distToGoalKm * 1500.0).coerceIn(
                minOf(effSpeedKmh * 18.0, 4200.0),
                22000.0
            )
            val stepDistKm = (catchUpSpeedKmh * cornerSlowdown * (dt / 3600.0))
                .coerceAtMost(distToGoalKm)
                .coerceAtLeast(0.0)

            // Blend tiny alignment nudge only when nearly lined up (< 10 deg) so it cleanly arrives
            val moveBearing = if (absDelta < 10f) desiredBearing else state.currentHeadingDeg
            state.currentCoord = TargetFlightPhysics.destinationPoint(state.currentCoord, moveBearing, stepDistKm)
            state.pushWakePoint(state.currentCoord)

            if (GeoMath.distanceKm(state.currentCoord, state.goalCoord) <= GOAL_ARRIVAL_RADIUS_KM) {
                state.hasAlignedWithGoal = true
                // Keep the arrival heading toward the city unless an explicit new course was given
                val repHdg = state.reportedHeadingDeg
                if (repHdg != null && repHdg.isFinite()) {
                    val repDelta = abs(TargetFlightPhysics.shortestAngleDelta(state.currentHeadingDeg, repHdg))
                    if (repDelta < 25f) {
                        state.currentHeadingDeg = repHdg
                    }
                }
            }
            return true
        }

        // --- STRAIGHT CRUISE MODE (aligned with city, gently glides forward along heading) ---
        state.hasAlignedWithGoal = true
        val cruiseHeading = state.reportedHeadingDeg ?: state.currentHeadingDeg
        val deltaCruise = TargetFlightPhysics.shortestAngleDelta(state.currentHeadingDeg, cruiseHeading)
        val absCruiseDelta = abs(deltaCruise)

        if (absCruiseDelta > 0.5f) {
            val prevHdg = state.currentHeadingDeg
            val nextHdg = TargetFlightPhysics.stepHeadingToward(
                currentDeg = prevHdg,
                targetDeg = cruiseHeading,
                dtSec = dt,
                maxTurnRateDegPerSec = baseTurnRate * 0.75f
            )
            val turnStep = TargetFlightPhysics.shortestAngleDelta(prevHdg, nextHdg)
            state.currentHeadingDeg = nextHdg
            state.isTurning = absCruiseDelta > 5f
            state.turnDirection = if (turnStep > 0.05f) 1 else if (turnStep < -0.05f) -1 else 0
            val targetBank = (turnStep / (baseTurnRate * dt).coerceAtLeast(0.01f)).coerceIn(-1f, 1f) * MAX_BANK_DEG * 0.8f
            state.currentBankDeg += (targetBank - state.currentBankDeg) * (dt * 5.0f).coerceIn(0f, 1f)
        } else {
            state.isTurning = false
            state.turnDirection = 0
            // Smoothly level wings to 0 deg when flying straight
            state.currentBankDeg *= (1f - (dt * 5.5f).coerceIn(0f, 1f))
            if (abs(state.currentBankDeg) < 0.2f) state.currentBankDeg = 0f
        }

        val elapsedSinceReportMs = (nowMillis - state.lastReportMillis).coerceAtLeast(0L)
        if (effSpeedKmh > 0 && elapsedSinceReportMs in 0L..240_000L) {
            val (cruiseTarget, cruiseDistKm) = TargetFlightPhysics.computeBoundedVisualCruiseCoord(
                origin = state.baseReportedCoord,
                headingDeg = cruiseHeading,
                speedKmh = effSpeedKmh,
                elapsedSinceReportMs = elapsedSinceReportMs,
                threatType = state.threatType,
                isReactiveFlag = state.isReactive
            )
            val remainKm = GeoMath.distanceKm(state.currentCoord, cruiseTarget)
            if (cruiseDistKm > 0.2 && remainKm > 0.12) {
                val glideBearing = TargetFlightPhysics.initialBearingDegrees(state.currentCoord, cruiseTarget)
                val stepKm = minOf(remainKm, maxOf(0.05, remainKm * (dt * 2.2)))
                state.currentCoord = TargetFlightPhysics.destinationPoint(state.currentCoord, glideBearing, stepKm)
                state.pushWakePoint(state.currentCoord)
                return true
            }
        }
        return abs(state.currentBankDeg) > 0.2f || absCruiseDelta > 0.5f
    }

    /**
     * Visual horizontal scale factor simulating aircraft banking/roll into a turn.
     */
    fun bankForeshortenScaleX(bankAngleDeg: Float): Float {
        val clamped = bankAngleDeg.coerceIn(-MAX_BANK_DEG, MAX_BANK_DEG)
        return cos(Math.toRadians(clamped.toDouble())).toFloat().coerceIn(0.84f, 1.0f)
    }
}
