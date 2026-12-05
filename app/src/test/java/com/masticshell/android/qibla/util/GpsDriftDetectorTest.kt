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

import com.masticshell.android.qibla.data.LocationSource
import com.masticshell.android.qibla.data.SavedLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsDriftDetectorTest {

    @Test
    fun distanceBelow10KmInEuropeIsMatching() {
        // Paris center vs ~9.5 km north (0.085 deg lat ≈ 9.45 km)
        val result = GpsDriftDetector.evaluate(48.8566, 2.3522, 48.9416, 2.3522, 20f)
        assertEquals(DriftEvaluation.Matching, result)
    }

    @Test
    fun distanceAtOrAbove10KmIsDiscordant() {
        // Paris center vs ~10.2 km north (0.092 deg lat ≈ 10.23 km)
        val result = GpsDriftDetector.evaluate(48.8566, 2.3522, 48.9486, 2.3522, 20f)
        assertTrue("Expected Discordant but got $result", result is DriftEvaluation.Discordant)
        val discordant = result as DriftEvaluation.Discordant
        assertTrue(discordant.distanceKm >= 10.0)
    }

    @Test
    fun angleDeltaAtLeastOneDegreeNearMeccaTriggersDiscordantEvenUnder10Km() {
        // ~20 km west of Kaaba, shifted ~1 km north -> bearing changes by ~2.9°
        val savedLat = QiblaCalculator.KAABA_LAT
        val savedLon = QiblaCalculator.KAABA_LON - 0.193 // ~20 km west
        val candLat = savedLat + 0.009 // ~1 km north
        val result = GpsDriftDetector.evaluate(savedLat, savedLon, candLat, savedLon, 15f)
        assertTrue("Expected Discordant but got $result", result is DriftEvaluation.Discordant)
        assertTrue((result as DriftEvaluation.Discordant).qiblaDeltaDegrees >= 1.0f)
    }

    @Test
    fun ignoresImpreciseCandidateWhoseAccuracyExceedsThreshold() {
        // 10.5 km away but candidate accuracy is 8,000 m (10.5 km <= 8 km * 1.5 = 12 km)
        val distantCoarse = GpsDriftDetector.evaluate(48.8566, 2.3522, 48.9510, 2.3522, 8_000f)
        assertEquals(DriftEvaluation.Inconclusive, distantCoarse)

        // Near Mecca (~20 km west), 1 km shift, but cell tower accuracy is 1,200 m -> angular uncertainty ~3.4° >= 0.5°
        val savedLat = QiblaCalculator.KAABA_LAT
        val savedLon = QiblaCalculator.KAABA_LON - 0.193
        val nearMeccaCoarse = GpsDriftDetector.evaluate(savedLat, savedLon, savedLat + 0.009, savedLon, 1_200f)
        assertEquals(DriftEvaluation.Inconclusive, nearMeccaCoarse)
    }

    @Test
    fun isPreciseGpsRequiresFinePermissionAndAccuracyAtMost200Meters() {
        assertTrue(SavedLocation.computeIsPreciseGps(LocationSource.GPS, fineGranted = true, accuracyMeters = 15f))
        assertTrue(SavedLocation.computeIsPreciseGps(LocationSource.GPS, fineGranted = true, accuracyMeters = 200f))
        assertFalse(SavedLocation.computeIsPreciseGps(LocationSource.GPS, fineGranted = true, accuracyMeters = 201f))
        assertFalse(SavedLocation.computeIsPreciseGps(LocationSource.GPS, fineGranted = true, accuracyMeters = null))
        assertFalse(SavedLocation.computeIsPreciseGps(LocationSource.GPS, fineGranted = false, accuracyMeters = 10f))
        assertFalse(SavedLocation.computeIsPreciseGps(LocationSource.CITY, fineGranted = true, accuracyMeters = 5f))
    }
}
