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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaAlignmentTrackerTest {

    @Test
    fun firesOnceOnEnteringAlignmentZone() {
        val tracker = QiblaAlignmentTracker()
        assertFalse(tracker.update(enabled = true, deltaDegrees = 10f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = 2.1f))
        assertTrue(tracker.update(enabled = true, deltaDegrees = 2.0f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = 0.0f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = -1.5f))
    }

    @Test
    fun doesNotRefireOnJitterInsideHysteresisBand() {
        val tracker = QiblaAlignmentTracker()
        assertFalse(tracker.update(enabled = true, deltaDegrees = 15f))
        assertTrue(tracker.update(enabled = true, deltaDegrees = 1.8f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = 2.3f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = 1.9f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = 3.9f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = 1.5f))

        // Exiting past 4° rearms
        assertFalse(tracker.update(enabled = true, deltaDegrees = 4.1f))
        assertTrue(tracker.update(enabled = true, deltaDegrees = -1.9f))
    }

    @Test
    fun doesNotFireWhenReenabledWhileAlreadyAligned() {
        val tracker = QiblaAlignmentTracker()
        // First enabled sample already inside ±2° should not fire a burst
        assertFalse(tracker.update(enabled = true, deltaDegrees = 0.5f))
        // Move out past 4°, then align -> fires
        assertFalse(tracker.update(enabled = true, deltaDegrees = 6f))
        assertTrue(tracker.update(enabled = true, deltaDegrees = 0.2f))

        // Disable (e.g., regime settling or settings off) and re-enable while still aligned -> silent
        assertFalse(tracker.update(enabled = false, deltaDegrees = 0.2f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = 0.2f))
        assertFalse(tracker.update(enabled = true, deltaDegrees = null))
    }
}
