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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaCalculatorTest {

    @Test
    fun parisBearingAndDistance() {
        val info = QiblaCalculator.calculate(48.8566, 2.3522)
        assertFalse(info.isAtKaaba)
        assertEquals(119.16f, info.trueAzimuth.degrees, 0.3f)
        assertEquals(4_497_000.0, info.distanceMeters, 15_000.0)
    }

    @Test
    fun lyonBearingAndDistance() {
        val info = QiblaCalculator.calculate(45.7640, 4.8357)
        assertFalse(info.isAtKaaba)
        assertEquals(118.4f, info.trueAzimuth.degrees, 0.5f)
        assertEquals(4_166_000.0, info.distanceMeters, 10_000.0)
    }

    @Test
    fun newYorkBearingAndDistance() {
        val info = QiblaCalculator.calculate(40.7128, -74.0060)
        assertFalse(info.isAtKaaba)
        assertEquals(58.48f, info.trueAzimuth.degrees, 0.3f)
        assertEquals(10_305_000.0, info.distanceMeters, 25_000.0)
    }

    @Test
    fun tokyoBearingAndDistance() {
        val info = QiblaCalculator.calculate(35.6762, 139.6503)
        assertFalse(info.isAtKaaba)
        assertEquals(293.02f, info.trueAzimuth.degrees, 0.4f)
        assertEquals(9_478_000.0, info.distanceMeters, 25_000.0)
    }

    @Test
    fun sydneyBearingAndDistance() {
        val info = QiblaCalculator.calculate(-33.8688, 151.2093)
        assertFalse(info.isAtKaaba)
        assertEquals(277.50f, info.trueAzimuth.degrees, 0.4f)
        assertEquals(13_235_000.0, info.distanceMeters, 30_000.0)
    }

    @Test
    fun jakartaBearingAndDistance() {
        val info = QiblaCalculator.calculate(-6.2088, 106.8456)
        assertFalse(info.isAtKaaba)
        assertEquals(295.15f, info.trueAzimuth.degrees, 0.3f)
        assertEquals(7_918_000.0, info.distanceMeters, 20_000.0)
    }

    @Test
    fun jeddahBearingAndNearMeccaDistance() {
        val info = QiblaCalculator.calculate(21.4858, 39.1925)
        assertFalse(info.isAtKaaba)
        assertEquals(96.1f, info.trueAzimuth.degrees, 0.6f)
        assertEquals(66_000.0, info.distanceMeters, 3_000.0)
    }

    @Test
    fun atKaabaWithin100MetersSetsFlag() {
        val exact = QiblaCalculator.calculate(QiblaCalculator.KAABA_LAT, QiblaCalculator.KAABA_LON)
        assertTrue(exact.isAtKaaba)
        assertEquals(0.0, exact.distanceMeters, 0.1)
        assertTrue(exact.trueAzimuth.degrees.isFinite())

        val fiftyMetersNorth = QiblaCalculator.calculate(QiblaCalculator.KAABA_LAT + 0.00045, QiblaCalculator.KAABA_LON)
        assertTrue(fiftyMetersNorth.isAtKaaba)

        val twoHundredMetersNorth =
            QiblaCalculator.calculate(QiblaCalculator.KAABA_LAT + 0.0018, QiblaCalculator.KAABA_LON)
        assertFalse(twoHundredMetersNorth.isAtKaaba)
    }

    @Test
    fun antipodeReturnsFiniteBearingWithoutNaN() {
        val antipode = QiblaCalculator.calculate(-QiblaCalculator.KAABA_LAT, QiblaCalculator.KAABA_LON - 180.0)
        assertFalse(antipode.isAtKaaba)
        assertTrue(antipode.trueAzimuth.degrees.isFinite())
        assertEquals(20_015_000.0, antipode.distanceMeters, 30_000.0)
    }

    @Test
    fun dialAzimuthCompensatesNegativePositiveAndZeroDeclination() {
        val trueQibla = Azimuth(58f)
        // New York: declination -13° -> magnetic compass reads 71° when facing true 58°
        assertEquals(58f, QiblaCalculator.dialAzimuth(trueQibla, -13f, trueNorthEnabled = true).degrees, 0.001f)
        assertEquals(71f, QiblaCalculator.dialAzimuth(trueQibla, -13f, trueNorthEnabled = false).degrees, 0.001f)

        // New Zealand style: declination +20° -> magnetic reads 38° when facing true 58°
        assertEquals(38f, QiblaCalculator.dialAzimuth(trueQibla, 20f, trueNorthEnabled = false).degrees, 0.001f)

        // Wrap across 0°/360°
        assertEquals(350f, QiblaCalculator.dialAzimuth(Azimuth(10f), 20f, trueNorthEnabled = false).degrees, 0.001f)
        assertEquals(5f, QiblaCalculator.dialAzimuth(Azimuth(350f), -15f, trueNorthEnabled = false).degrees, 0.001f)

        // Zero declination
        assertEquals(58f, QiblaCalculator.dialAzimuth(trueQibla, 0f, trueNorthEnabled = false).degrees, 0.001f)
    }

    @Test
    fun alignmentDeltaIsInvariantBetweenTrueAndMagneticModes() {
        val rawMagneticHeading = 71.5f
        val declination = -13f
        val qiblaTrue = Azimuth(58f)

        val trueHeading = Azimuth(rawMagneticHeading + declination)
        val deltaTrue =
            QiblaCalculator.signedDelta(
                trueHeading.degrees - QiblaCalculator.dialAzimuth(qiblaTrue, declination, true).degrees,
            )

        val magHeading = Azimuth(rawMagneticHeading)
        val deltaMag =
            QiblaCalculator.signedDelta(
                magHeading.degrees - QiblaCalculator.dialAzimuth(qiblaTrue, declination, false).degrees,
            )

        assertEquals(0.5f, deltaTrue, 0.001f)
        assertEquals(deltaTrue, deltaMag, 0.001f)
    }

    @Test
    fun signedDeltaWrapsAcrossZeroBoundary() {
        assertEquals(-2f, QiblaCalculator.signedDelta(359f - 1f), 0.001f)
        assertEquals(2f, QiblaCalculator.signedDelta(1f - 359f), 0.001f)
        assertEquals(0f, QiblaCalculator.signedDelta(360f), 0.001f)
    }
}
