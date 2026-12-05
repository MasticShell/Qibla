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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.Azimuth
import com.masticshell.android.qibla.ui.TestConstants
import com.masticshell.android.qibla.ui.theme.AppTheme
import com.masticshell.android.qibla.ui.theme.LocalQiblaSemanticColors
import com.masticshell.android.qibla.util.QiblaCalculator
import kotlin.math.abs

/** Degrees of heading visible across the full width of the strip. */
private const val VISIBLE_SPAN_DEGREES = 90f

/**
 * The sighting compass: a horizontal ruler that scrolls under a fixed reticle showing where the phone's back points.
 * Displays `🕋` along the ruler when within ±45°, or an edge badge (`◀ 🕋` / `🕋 ▶`) when outside the visible span.
 */
@Composable
fun CompassStrip(
    bearing: Azimuth,
    modifier: Modifier = Modifier,
    qiblaDialAzimuth: Azimuth? = null,
    isQiblaAligned: Boolean = false,
) {
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val surfaceContainerHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val semanticColors = LocalQiblaSemanticColors.current
    val aligned = isQiblaAligned && qiblaDialAzimuth != null

    val cardinalDirectionText = stringResource(bearing.cardinalDirection.labelResourceId)
    val bearingText = stringResource(R.string.degrees, bearing.roundedDegrees)
    val description = stringResource(R.string.compass_strip_image_description)
    val stateDescription = stringResource(R.string.compass_strip_state_description, cardinalDirectionText, bearingText)
    val cardinalLabels =
        mapOf(
            0 to stringResource(R.string.cardinal_direction_north_abbreviation),
            90 to stringResource(R.string.cardinal_direction_east_abbreviation),
            180 to stringResource(R.string.cardinal_direction_south_abbreviation),
            270 to stringResource(R.string.cardinal_direction_west_abbreviation),
        )

    val degreeStyle = MaterialTheme.typography.labelMedium.copy(color = onSurfaceColor)
    val cardinalStyle =
        MaterialTheme.typography.titleMedium.copy(
            color = onSurfaceColor,
            fontWeight = FontWeight.Bold,
        )
    val kaabaStyle = TextStyle(fontSize = 22.sp)
    val edgeIndicatorStyle =
        MaterialTheme.typography.labelLarge.copy(
            color = onSurfaceColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )

    // Degrees always increase clockwise; the ruler and edge badges must stay LTR in right-to-left locales.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val textMeasurer = rememberTextMeasurer(cacheSize = 32)
        Column(
            modifier =
                modifier.semantics {
                    contentDescription = description
                    this.stateDescription = stateDescription
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(
                modifier = Modifier.fillMaxWidth().height(136.dp).testTag(TestConstants.COMPASS_STRIP),
            ) {
                val data =
                    CompassStripDrawData(
                        textMeasurer = textMeasurer,
                        bearingDegrees = bearing.degrees,
                        qiblaDialDegrees = qiblaDialAzimuth?.degrees,
                        isQiblaAligned = aligned,
                        onSurfaceColor = onSurfaceColor,
                        primaryColor = primaryColor,
                        errorColor = errorColor,
                        surfaceContainerHigh = surfaceContainerHigh,
                        alignedColor = semanticColors.aligned,
                        alignedContainerColor = semanticColors.alignedContainer,
                        degreeStyle = degreeStyle,
                        cardinalStyle = cardinalStyle,
                        kaabaStyle = kaabaStyle,
                        edgeIndicatorStyle = edgeIndicatorStyle,
                        cardinalLabels = cardinalLabels,
                    )
                drawRuler(data)
                drawReticle(data)
                drawQiblaOnStrip(data)
            }

            Text(
                text = bearingText,
                style = MaterialTheme.typography.displaySmall,
                color = if (aligned) semanticColors.aligned else onSurfaceColor,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = cardinalDirectionText,
                style = MaterialTheme.typography.titleLarge,
                color = onSurfaceColor,
            )
        }
    }
}

private fun DrawScope.drawRuler(data: CompassStripDrawData) {
    val centerX = size.width / 2f
    val baselineY = size.height * 0.74f
    val pixelsPerDegree = size.width / VISIBLE_SPAN_DEGREES
    val halfSpan = VISIBLE_SPAN_DEGREES / 2f + 4f

    for (degree in 0 until 360 step 2) {
        val delta = QiblaCalculator.signedDelta(degree - data.bearingDegrees)
        if (abs(delta) > halfSpan) continue

        val x = centerX + delta * pixelsPerDegree
        val major = degree % 30 == 0
        val tickLength = if (major) size.height * 0.19f else size.height * 0.10f
        val color =
            when {
                degree == 0 -> data.errorColor
                major -> data.onSurfaceColor
                else -> data.onSurfaceColor.copy(alpha = 0.6f)
            }

        drawLine(
            color = color,
            start = Offset(x, baselineY),
            end = Offset(x, baselineY - tickLength),
            strokeWidth = if (major) size.height * 0.017f else size.height * 0.007f,
            cap = StrokeCap.Round,
        )

        if (major) {
            val cardinal = data.cardinalLabels[degree]
            val style =
                when {
                    degree == 0 -> data.cardinalStyle.copy(color = data.errorColor)
                    cardinal != null -> data.cardinalStyle
                    else -> data.degreeStyle
                }
            val measured = data.textMeasurer.measure(cardinal ?: degree.toString(), style)
            drawText(
                measured,
                topLeft = Offset(x - measured.size.width / 2f, baselineY + size.height * 0.05f),
            )
        }
    }

    drawLine(
        color = data.onSurfaceColor.copy(alpha = 0.4f),
        start = Offset(0f, baselineY),
        end = Offset(size.width, baselineY),
        strokeWidth = size.height * 0.006f,
    )
}

private fun DrawScope.drawReticle(data: CompassStripDrawData) {
    val centerX = size.width / 2f
    val baselineY = size.height * 0.74f
    val reticleColor = if (data.isQiblaAligned) data.alignedColor else data.primaryColor
    val apexY = size.height * 0.39f
    val baseY = size.height * 0.48f
    val halfWidth = size.height * 0.05f

    val path =
        Path().apply {
            moveTo(centerX, apexY)
            lineTo(centerX - halfWidth, baseY)
            lineTo(centerX + halfWidth, baseY)
            close()
        }
    drawPath(path, color = reticleColor)
    drawLine(
        color = reticleColor,
        start = Offset(centerX, baseY),
        end = Offset(centerX, baselineY),
        strokeWidth = size.height * 0.018f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawQiblaOnStrip(data: CompassStripDrawData) {
    val qiblaDegrees = data.qiblaDialDegrees ?: return
    val centerX = size.width / 2f
    val baselineY = size.height * 0.74f
    val pixelsPerDegree = size.width / VISIBLE_SPAN_DEGREES
    val halfVisible = VISIBLE_SPAN_DEGREES / 2f
    val delta = QiblaCalculator.signedDelta(qiblaDegrees - data.bearingDegrees)

    val kaabaCenterY = size.height * 0.20f
    val edgePad = 8.dp.toPx()

    if (abs(delta) <= halfVisible - 2f) {
        val x = centerX + delta * pixelsPerDegree
        val accent = if (data.isQiblaAligned) data.alignedColor else data.primaryColor
        drawLine(
            color = accent,
            start = Offset(x, baselineY),
            end = Offset(x, baselineY - size.height * 0.25f),
            strokeWidth = size.height * 0.022f,
            cap = StrokeCap.Round,
        )

        val measured = data.textMeasurer.measure(KAABA_EMOJI, data.kaabaStyle)
        if (data.isQiblaAligned) {
            val radius = maxOf(measured.size.width, measured.size.height) * 0.62f
            drawCircle(color = data.alignedContainerColor, radius = radius, center = Offset(x, kaabaCenterY))
            drawCircle(
                color = data.alignedColor,
                radius = radius,
                center = Offset(x, kaabaCenterY),
                style = Stroke(width = 2.dp.toPx()),
            )
        }
        drawText(
            measured,
            topLeft = Offset(x - measured.size.width / 2f, kaabaCenterY - measured.size.height / 2f),
        )
    } else {
        val label = if (delta < 0f) "◀ $KAABA_EMOJI" else "$KAABA_EMOJI ▶"
        val measured =
            data.textMeasurer.measure(
                text = label,
                style = data.edgeIndicatorStyle,
                layoutDirection = LayoutDirection.Ltr,
            )
        val padH = 10.dp.toPx()
        val padV = 4.dp.toPx()
        val pillW = measured.size.width + padH * 2f
        val pillH = measured.size.height + padV * 2f
        val left = if (delta < 0f) edgePad else size.width - edgePad - pillW
        val top = kaabaCenterY - pillH / 2f

        drawRoundRect(
            color = data.surfaceContainerHigh,
            topLeft = Offset(left, top),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
        )
        drawRoundRect(
            color = data.primaryColor.copy(alpha = 0.45f),
            topLeft = Offset(left, top),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
            style = Stroke(width = 1.dp.toPx()),
        )
        drawText(
            measured,
            topLeft = Offset(left + padH, top + padV),
        )
    }
}

private class CompassStripDrawData(
    val textMeasurer: TextMeasurer,
    val bearingDegrees: Float,
    val qiblaDialDegrees: Float?,
    val isQiblaAligned: Boolean,
    val onSurfaceColor: Color,
    val primaryColor: Color,
    val errorColor: Color,
    val surfaceContainerHigh: Color,
    val alignedColor: Color,
    val alignedContainerColor: Color,
    val degreeStyle: TextStyle,
    val cardinalStyle: TextStyle,
    val kaabaStyle: TextStyle,
    val edgeIndicatorStyle: TextStyle,
    val cardinalLabels: Map<Int, String>,
)

@Composable
@Preview(widthDp = 360, heightDp = 240, showBackground = true)
private fun CompassStripPreview(
    @PreviewParameter(CompassStripBearingProvider::class) bearing: Azimuth,
) {
    AppTheme {
        CompassStrip(
            bearing = bearing,
            qiblaDialAzimuth = Azimuth(119f),
            isQiblaAligned = bearing.roundedDegrees == 119,
        )
    }
}

private class CompassStripBearingProvider : PreviewParameterProvider<Azimuth> {
    override val values: Sequence<Azimuth> =
        sequenceOf(
            Azimuth(119.0f),
            Azimuth(100.0f),
            Azimuth(10.0f),
            Azimuth(240.0f),
        )
}
