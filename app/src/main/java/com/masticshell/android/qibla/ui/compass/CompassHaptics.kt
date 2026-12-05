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
package com.masticshell.android.qibla.ui.compass

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import com.masticshell.android.qibla.util.QiblaAlignmentTracker

/**
 * Fires a single gentle haptic pulse when the active compass heading enters within `±2°` of the Qibla (re-arming only
 * after moving beyond `±4°`).
 *
 * Replaces upstream Compass's continuous 2° tick feedback. Re-seeds silently when disabled or settling across regimes
 * so no spurious buzz fires when already aligned.
 */
@Composable
fun QiblaAlignmentHapticFeedback(
    enabled: Boolean,
    alignmentDeltaDegrees: Float?,
) {
    val view = LocalView.current
    val tracker = remember { QiblaAlignmentTracker() }

    LaunchedEffect(enabled, alignmentDeltaDegrees) {
        if (tracker.update(enabled, alignmentDeltaDegrees)) {
            val constant =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.CLOCK_TICK
                }
            view.performHapticFeedback(constant)
        }
    }
}
