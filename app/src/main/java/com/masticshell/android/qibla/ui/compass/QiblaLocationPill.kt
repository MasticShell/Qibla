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

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.GpsCheckState
import com.masticshell.android.qibla.data.SavedLocation
import com.masticshell.android.qibla.ui.TestConstants
import com.masticshell.android.qibla.ui.theme.LocalQiblaSemanticColors

/**
 * Unified top location slot placed above the compass for all states:
 * - Empty: prominent button "Set my location to find the Qibla" (with subtle spinner while initial GPS runs).
 * - Set & normal: clickable city pill (`📍 Lyon, FR`).
 * - Set & discordant/error: orange warning pill (`⚠ Lyon, FR`) paired with a rotating `[↻]` GPS refresh button.
 */
@Composable
fun QiblaLocationPill(
    savedLocation: SavedLocation?,
    gpsCheckState: GpsCheckState,
    gpsRefreshInProgress: Boolean,
    onOpenLocationPicker: () -> Unit,
    onRefreshGps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalQiblaSemanticColors.current

    if (savedLocation == null) {
        val isInitialLoading = gpsRefreshInProgress || gpsCheckState is GpsCheckState.Loading
        FilledTonalButton(
            onClick = onOpenLocationPicker,
            shapes = ButtonDefaults.shapes(),
            modifier = modifier.testTag(TestConstants.LOCATION_PILL),
        ) {
            if (isInitialLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_location_on),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
            }
            Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
            Text(
                text = stringResource(R.string.set_location_for_qibla),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }

    val isWarning = gpsCheckState is GpsCheckState.Discordant || gpsCheckState is GpsCheckState.Error
    val label = formatSavedLocationLabel(savedLocation)
    val discordantA11y = stringResource(R.string.location_discordant_description)

    val containerColor =
        if (isWarning) semanticColors.warningContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (isWarning) semanticColors.onWarningContainer else MaterialTheme.colorScheme.onSurface
    val borderColor = if (isWarning) semanticColors.warning else MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(
            onClick = onOpenLocationPicker,
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(1.dp, borderColor),
            modifier =
                Modifier.widthIn(max = 280.dp).testTag(TestConstants.LOCATION_PILL).semantics {
                    contentDescription = if (isWarning) "$label. $discordantA11y" else label
                },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(if (isWarning) R.drawable.ic_warning else R.drawable.ic_location_on),
                    contentDescription = null,
                    tint = if (isWarning) semanticColors.warning else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (isWarning || gpsRefreshInProgress) {
            Spacer(modifier = Modifier.width(8.dp))
            val rotation =
                if (gpsRefreshInProgress) {
                    val infinite = rememberInfiniteTransition(label = "gps-refresh-spin")
                    val angle by
                        infinite.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec =
                                infiniteRepeatable(
                                    animation = tween(durationMillis = 900, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart,
                                ),
                            label = "gps-refresh-angle",
                        )
                    angle
                } else {
                    0f
                }

            FilledTonalIconButton(
                onClick = onRefreshGps,
                enabled = !gpsRefreshInProgress,
                colors =
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = semanticColors.warningContainer,
                        contentColor = semanticColors.warning,
                        disabledContainerColor = semanticColors.warningContainer.copy(alpha = 0.7f),
                        disabledContentColor = semanticColors.warning,
                    ),
                modifier = Modifier.size(40.dp).testTag(TestConstants.LOCATION_REFRESH_BUTTON),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.location_refresh_gps),
                    modifier = Modifier.size(20.dp).rotate(rotation),
                )
            }
        }
    }
}

@Composable
fun NearMeccaWarningBanner(
    onRequestPreciseGps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalQiblaSemanticColors.current

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semanticColors.warningContainer,
        contentColor = semanticColors.onWarningContainer,
        border = BorderStroke(1.dp, semanticColors.warning.copy(alpha = 0.7f)),
        modifier = modifier.testTag(TestConstants.NEAR_MECCA_WARNING),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = null,
                tint = semanticColors.warning,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.near_mecca_approx_warning),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onRequestPreciseGps,
                colors = ButtonDefaults.textButtonColors(contentColor = semanticColors.warning),
            ) {
                Text(
                    text = stringResource(R.string.enable_precise_location),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
