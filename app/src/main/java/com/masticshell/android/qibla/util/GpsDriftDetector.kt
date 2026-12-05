/*
 * This file is part of Qibla, a fork of Compass.
 * Copyright (C) 2026 MasticShell
 * Based on Compass, Copyright (C) 2021-2026 Philipp Bobek <philipp.bobek@mailbox.org>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Qibla is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.masticshell.android.qibla.util

import kotlin.math.abs
import kotlin.math.atan

sealed interface DriftEvaluation {
    data object Matching : DriftEvaluation

    data class Discordant(val distanceKm: Double, val qiblaDeltaDegrees: Float) : DriftEvaluation

    /** The candidate GPS fix is too uncertain to decide safely without risking false alarms. */
    data object Inconclusive : DriftEvaluation
}

/**
 * Evaluates whether a background GPS candidate fix meaningfully disagrees with the user's saved location.
 *
 * Flags [DriftEvaluation.Discordant] when:
 * - distance `≥ 10 km` AND `distance > accuracy * 1.5`, OR
 * - `|Δqibla| ≥ 1.0°` AND worst-case angular uncertainty from `accuracy` (`atan(accuracy / distToKaaba)`) `< 0.5°`.
 */
object GpsDriftDetector {

    const val DRIFT_DISTANCE_METERS = 10_000.0
    const val DRIFT_ANGLE_DEGREES = 1.0f
    private const val ACCURACY_DISTANCE_SAFETY_FACTOR = 1.5
    private const val MAX_ANGULAR_UNCERTAINTY_DEGREES = 0.5

    fun evaluate(
        savedLat: Double,
        savedLon: Double,
        candidateLat: Double,
        candidateLon: Double,
        candidateAccuracyMeters: Float?,
    ): DriftEvaluation {
        val distanceMeters = QiblaCalculator.haversineMeters(savedLat, savedLon, candidateLat, candidateLon)
        val distanceKm = distanceMeters / 1_000.0
        val savedQibla = QiblaCalculator.calculate(savedLat, savedLon)
        val candidateQibla = QiblaCalculator.calculate(candidateLat, candidateLon)
        val qiblaDelta =
            if (savedQibla.isAtKaaba || candidateQibla.isAtKaaba) {
                0f
            } else {
                abs(QiblaCalculator.signedDelta(savedQibla.trueAzimuth.degrees - candidateQibla.trueAzimuth.degrees))
            }

        val accuracy = candidateAccuracyMeters?.takeIf { it.isFinite() && it >= 0f }?.toDouble() ?: 0.0

        val distanceTriggered = distanceMeters >= DRIFT_DISTANCE_METERS
        val distanceReliable = accuracy == 0.0 || distanceMeters > accuracy * ACCURACY_DISTANCE_SAFETY_FACTOR

        val minDistToKaaba = minOf(savedQibla.distanceMeters, candidateQibla.distanceMeters)
        val angularUncertaintyDeg =
            when {
                accuracy == 0.0 -> 0.0
                minDistToKaaba <= 0.0 -> 180.0
                else -> Math.toDegrees(atan(accuracy / minDistToKaaba))
            }
        val angleTriggered = qiblaDelta >= DRIFT_ANGLE_DEGREES
        val angleReliable = angularUncertaintyDeg < MAX_ANGULAR_UNCERTAINTY_DEGREES
        val kaabaZoneTransition =
            savedQibla.isAtKaaba != candidateQibla.isAtKaaba &&
                distanceMeters >= QiblaCalculator.AT_KAABA_RADIUS_METERS * 2.0

        return when {
            (distanceTriggered && distanceReliable) ||
                (angleTriggered && angleReliable) ||
                (kaabaZoneTransition && distanceReliable) ->
                DriftEvaluation.Discordant(distanceKm = distanceKm, qiblaDeltaDegrees = qiblaDelta)

            distanceTriggered || angleTriggered || kaabaZoneTransition -> DriftEvaluation.Inconclusive

            else -> DriftEvaluation.Matching
        }
    }
}
