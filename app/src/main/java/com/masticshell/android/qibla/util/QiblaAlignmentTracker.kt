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

/**
 * Pure stateful hysteresis detector for the single soft haptic pulse on Qibla alignment.
 *
 * Fires once when `|deltaDegrees|` enters `≤ enterDegrees` (2°), and rearms only after exiting beyond `exitDegrees`
 * (4°). Whenever disabled or freshly initialized, re-seeds silently so starting or re-enabling while already aligned
 * never fires a spurious buzz.
 */
class QiblaAlignmentTracker(
    private val enterDegrees: Float = QiblaCalculator.ALIGNMENT_ENTER_DEGREES,
    private val exitDegrees: Float = QiblaCalculator.ALIGNMENT_EXIT_DEGREES,
) {
    private var initialized = false
    private var armed = false

    fun update(enabled: Boolean, deltaDegrees: Float?): Boolean {
        if (!enabled || deltaDegrees == null || !deltaDegrees.isFinite()) {
            initialized = false
            armed = false
            return false
        }

        val absDelta = abs(deltaDegrees)
        if (!initialized) {
            initialized = true
            armed = absDelta > exitDegrees
            return false
        }

        if (armed && absDelta <= enterDegrees) {
            armed = false
            return true
        }

        if (!armed && absDelta > exitDegrees) {
            armed = true
        }
        return false
    }
}
