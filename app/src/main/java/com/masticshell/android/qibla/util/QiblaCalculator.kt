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

import com.masticshell.android.qibla.data.Azimuth
import com.masticshell.android.qibla.data.QiblaInfo
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure Kotlin great-circle bearing and distance calculations toward the Kaaba in Mecca (WGS84 center). */
object QiblaCalculator {

    const val KAABA_LAT = 21.422487
    const val KAABA_LON = 39.826206

    const val AT_KAABA_RADIUS_METERS = 100.0
    const val NEAR_MECCA_WARNING_METERS = 50_000.0
    const val ALIGNMENT_ENTER_DEGREES = 2.0f
    const val ALIGNMENT_EXIT_DEGREES = 4.0f

    private const val EARTH_MEAN_RADIUS_METERS = 6_371_008.8

    fun calculate(latitude: Double, longitude: Double): QiblaInfo {
        val distance = haversineMeters(latitude, longitude, KAABA_LAT, KAABA_LON)
        if (distance < AT_KAABA_RADIUS_METERS) {
            return QiblaInfo(
                trueAzimuth = Azimuth(0f),
                distanceMeters = distance,
                isAtKaaba = true,
            )
        }

        val phi1 = Math.toRadians(latitude)
        val phi2 = Math.toRadians(KAABA_LAT)
        val dLambda = Math.toRadians(KAABA_LON - longitude)

        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)

        val rawDegrees =
            if (abs(x) < 1e-12 && abs(y) < 1e-12) {
                0f
            } else {
                Math.toDegrees(atan2(y, x)).toFloat()
            }
        val normalized = ((rawDegrees % 360f) + 360f) % 360f

        return QiblaInfo(
            trueAzimuth = Azimuth(normalized),
            distanceMeters = distance,
            isAtKaaba = false,
        )
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dPhi = Math.toRadians(lat2 - lat1)
        val dLambda = Math.toRadians(lon2 - lon1)
        val sinDPhi = sin(dPhi / 2.0)
        val sinDLambda = sin(dLambda / 2.0)
        val a = (sinDPhi * sinDPhi + cos(phi1) * cos(phi2) * sinDLambda * sinDLambda).coerceIn(0.0, 1.0)
        return 2.0 * EARTH_MEAN_RADIUS_METERS * asin(sqrt(a))
    }

    /**
     * Converts the geographic true-north [trueAzimuth] into the angle to plot on the active dial.
     *
     * When [trueNorthEnabled] is `false`, the dial displays magnetic north (`true = magnetic + declination`), so the
     * Kaaba is plotted at `trueAzimuth - declination` to keep the physical direction toward Mecca exact.
     */
    fun dialAzimuth(trueAzimuth: Azimuth, declinationDegrees: Float, trueNorthEnabled: Boolean): Azimuth {
        if (trueNorthEnabled) return trueAzimuth
        val safeDeclination = if (declinationDegrees.isFinite()) declinationDegrees else 0f
        val shifted = ((trueAzimuth.degrees - safeDeclination) % 360f + 360f) % 360f
        return Azimuth(shifted)
    }

    /** Wraps an angular difference into `(-180, 180]`. */
    fun signedDelta(rawDegrees: Float): Float {
        var delta = rawDegrees % 360f
        if (delta > 180f) delta -= 360f
        if (delta <= -180f) delta += 360f
        return if (delta == -0f) 0f else delta
    }

    /** Samples intermediate `(lon, lat)` degree pairs along the great circle between a point and the Kaaba. */
    fun geodesicArcToKaaba(latitude: Double, longitude: Double, steps: Int = 48): List<Pair<Double, Double>> {
        val lat1 = Math.toRadians(latitude)
        val lon1 = Math.toRadians(longitude)
        val lat2 = Math.toRadians(KAABA_LAT)
        val lon2 = Math.toRadians(KAABA_LON)

        val x1 = cos(lat1) * cos(lon1)
        val y1 = cos(lat1) * sin(lon1)
        val z1 = sin(lat1)

        val x2 = cos(lat2) * cos(lon2)
        val y2 = cos(lat2) * sin(lon2)
        val z2 = sin(lat2)

        val dot = (x1 * x2 + y1 * y2 + z1 * z2).coerceIn(-1.0, 1.0)
        val omega = kotlin.math.acos(dot)
        if (omega < 1e-6 || kotlin.math.PI - omega < 1e-4) {
            return listOf(longitude to latitude, KAABA_LON to KAABA_LAT)
        }
        val sinOmega = sin(omega)
        val result = ArrayList<Pair<Double, Double>>(steps + 1)
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            val a = sin((1.0 - t) * omega) / sinOmega
            val b = sin(t * omega) / sinOmega
            val x = a * x1 + b * x2
            val y = a * y1 + b * y2
            val z = a * z1 + b * z2
            val lat = Math.toDegrees(atan2(z, sqrt(x * x + y * y)))
            val lon = Math.toDegrees(atan2(y, x))
            result.add(lon to lat)
        }
        return result
    }
}
