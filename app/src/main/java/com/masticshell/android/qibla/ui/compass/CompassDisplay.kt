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

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.Azimuth
import com.masticshell.android.qibla.data.CompassReading
import com.masticshell.android.qibla.data.CompassRegime
import com.masticshell.android.qibla.ui.theme.AppTheme
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private const val REGIME_CROSSFADE_MILLIS = 250
private const val HINT_ROSE_ALPHA = 0.28f

@Composable
fun CompassDisplay(
    viewModel: ICompassViewModel,
    modifier: Modifier = Modifier,
) {
    val reading by viewModel.getCompassReadingFlow().collectAsState()
    val qiblaReading by viewModel.getQiblaReadingFlow().collectAsState()
    val hapticFeedbackEnabled by viewModel.getHapticFeedbackFlow().collectAsState()

    val directionalQibla = qiblaReading?.takeUnless { it.isAtKaaba }

    // Keep the last rose heading & Qibla dial azimuth so HINT freezes them cleanly instead of spinning.
    var frozenRoseAzimuth by remember { mutableStateOf(reading.azimuth) }
    var frozenQiblaAzimuth by remember { mutableStateOf(directionalQibla?.dialAzimuth) }
    if (reading.regime != CompassRegime.HINT) {
        frozenRoseAzimuth = reading.azimuth
        frozenQiblaAzimuth = directionalQibla?.dialAzimuth
    }

    // Derive synchronously during composition so there is zero 1-frame window for a spurious haptic pulse.
    var settledRegime by remember { mutableStateOf(reading.regime) }
    val regimeSettling = reading.regime != settledRegime
    LaunchedEffect(reading.regime) {
        delay(REGIME_CROSSFADE_MILLIS.milliseconds)
        settledRegime = reading.regime
    }

    val hapticsActive =
        hapticFeedbackEnabled &&
            reading.reliable &&
            !regimeSettling &&
            reading.regime != CompassRegime.HINT &&
            directionalQibla != null

    QiblaAlignmentHapticFeedback(
        enabled = hapticsActive,
        alignmentDeltaDegrees = directionalQibla?.alignmentDeltaDegrees,
    )

    val aligned = directionalQibla?.isAligned == true && reading.regime != CompassRegime.HINT

    Crossfade(
        targetState = reading.regime,
        animationSpec = tween(REGIME_CROSSFADE_MILLIS),
        label = "compass-regime",
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) { regime ->
        when (regime) {
            CompassRegime.ROSE ->
                CompassRose(
                    azimuth = reading.azimuth,
                    qiblaDialAzimuth = directionalQibla?.dialAzimuth,
                    isQiblaAligned = aligned,
                    modifier = Modifier.fillMaxSize(),
                )

            CompassRegime.SIGHTING ->
                CompassStrip(
                    bearing = reading.sightingBearing,
                    qiblaDialAzimuth = directionalQibla?.dialAzimuth,
                    isQiblaAligned = aligned,
                    showReadout = false,
                    modifier = Modifier.fillMaxSize(),
                )

            CompassRegime.HINT ->
                HoldLevelHint(
                    frozenAzimuth = frozenRoseAzimuth,
                    frozenQiblaAzimuth = frozenQiblaAzimuth,
                    modifier = Modifier.fillMaxSize(),
                )
        }
    }
}

@Composable
private fun HoldLevelHint(
    frozenAzimuth: Azimuth,
    frozenQiblaAzimuth: Azimuth?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CompassRose(
            azimuth = frozenAzimuth,
            qiblaDialAzimuth = frozenQiblaAzimuth,
            isQiblaAligned = false,
            modifier = Modifier.fillMaxSize().alpha(HINT_ROSE_ALPHA),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.ic_explore),
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.compass_hold_level),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
@Preview(widthDp = 360, heightDp = 420, showBackground = true)
private fun CompassDisplayPreview(
    @PreviewParameter(CompassDisplayReadingProvider::class) reading: CompassReading,
) {
    AppTheme {
        CompassDisplay(viewModel = ComposeCompassViewModel(compassReading = reading))
    }
}

private class CompassDisplayReadingProvider : PreviewParameterProvider<CompassReading> {
    override val values: Sequence<CompassReading> =
        sequenceOf(
            CompassReadingShowcase.ROSE,
            CompassReadingShowcase.SIGHTING,
            CompassReadingShowcase.HINT,
        )
}
