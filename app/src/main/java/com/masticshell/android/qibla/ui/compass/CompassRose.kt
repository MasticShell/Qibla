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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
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
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.Azimuth
import com.masticshell.android.qibla.ui.TestConstants
import com.masticshell.android.qibla.ui.theme.AppTheme
import com.masticshell.android.qibla.ui.theme.LocalQiblaSemanticColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CompassRose(
    azimuth: Azimuth,
    modifier: Modifier = Modifier,
    qiblaDialAzimuth: Azimuth? = null,
    isQiblaAligned: Boolean = false,
) {
    val drawData = rememberCompassDrawData(azimuth, qiblaDialAzimuth, isQiblaAligned)

    Box(modifier = modifier) {
        Canvas(
            modifier =
                Modifier.fillMaxSize().testTag(TestConstants.COMPASS_ROSE).semantics {
                    contentDescription = drawData.description
                    stateDescription = drawData.stateDescription
                },
        ) {
            val metrics =
                CompassMetrics(
                    canvasSize = minOf(size.width, size.height),
                    center = Offset(size.width / 2f, size.height / 2f),
                )
            val styles =
                CompassStyles(
                    cardinalStyle =
                        TextStyle(
                            fontSize = (metrics.canvasSize * 0.048f).toSp(),
                            fontWeight = FontWeight.Bold,
                        ),
                    degreeStyle = TextStyle(fontSize = (metrics.canvasSize * 0.026f).toSp()),
                    kaabaStyle = TextStyle(fontSize = (metrics.canvasSize * 0.052f).toSp()),
                )

            drawRotatingRose(metrics, styles, drawData)
            drawHeadingIndicator(metrics, drawData)
        }
    }
}

@Composable
private fun rememberCompassDrawData(
    azimuth: Azimuth,
    qiblaDialAzimuth: Azimuth?,
    isQiblaAligned: Boolean,
): CompassDrawData {
    val textMeasurer = rememberTextMeasurer(cacheSize = 32)
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val semanticColors = LocalQiblaSemanticColors.current
    val northAbbreviation = stringResource(R.string.cardinal_direction_north_abbreviation)
    val eastAbbreviation = stringResource(R.string.cardinal_direction_east_abbreviation)
    val southAbbreviation = stringResource(R.string.cardinal_direction_south_abbreviation)
    val westAbbreviation = stringResource(R.string.cardinal_direction_west_abbreviation)
    val azimuthText = stringResource(R.string.degrees, azimuth.roundedDegrees)
    val cardinalDirectionText = stringResource(azimuth.cardinalDirection.labelResourceId)
    val description = stringResource(R.string.compass_rose_image_description)
    val stateDescription = stringResource(R.string.compass_rose_state_description, cardinalDirectionText, azimuthText)

    return CompassDrawData(
        textMeasurer = textMeasurer,
        primaryColor = primaryColor,
        errorColor = errorColor,
        onSurfaceColor = onSurfaceColor,
        alignedColor = semanticColors.aligned,
        alignedContainerColor = semanticColors.alignedContainer,
        azimuthDegrees = azimuth.degrees,
        qiblaDialDegrees = qiblaDialAzimuth?.degrees,
        isQiblaAligned = isQiblaAligned && qiblaDialAzimuth != null,
        northAbbreviation = northAbbreviation,
        eastAbbreviation = eastAbbreviation,
        southAbbreviation = southAbbreviation,
        westAbbreviation = westAbbreviation,
        description = description,
        stateDescription = stateDescription,
    )
}

private fun DrawScope.drawHeadingIndicator(metrics: CompassMetrics, drawData: CompassDrawData) {
    val indicatorColor = if (drawData.isQiblaAligned) drawData.alignedColor else drawData.primaryColor

    // Bold top arrowhead (matching upstream Compass weight) just outside the Kaaba track + green halo.
    val triangleTipY = metrics.center.y - metrics.canvasSize * 0.498f
    val triangleBaseY = metrics.center.y - metrics.canvasSize * 0.460f
    val triangleHalfWidth = metrics.canvasSize * 0.033f

    val indicatorPath =
        Path().apply {
            moveTo(metrics.center.x, triangleTipY)
            lineTo(metrics.center.x - triangleHalfWidth, triangleBaseY)
            lineTo(metrics.center.x + triangleHalfWidth, triangleBaseY)
            close()
        }
    drawPath(path = indicatorPath, color = indicatorColor)

    // Matching bold index needle on the tick ring (unobstructed Kaaba track between arrowhead and needle).
    val lineTopY =
        if (drawData.qiblaDialDegrees == null) {
            triangleBaseY
        } else {
            metrics.center.y - metrics.outerRadius * 1.18f
        }
    drawLine(
        color = indicatorColor,
        start = Offset(metrics.center.x, lineTopY),
        end = Offset(metrics.center.x, metrics.center.y - metrics.outerRadius * 0.92f),
        strokeWidth = metrics.canvasSize * 0.019f,
        cap = if (drawData.qiblaDialDegrees == null) StrokeCap.Square else StrokeCap.Round,
    )
}

private fun DrawScope.drawRotatingRose(
    metrics: CompassMetrics,
    styles: CompassStyles,
    drawData: CompassDrawData,
) {
    withTransform({ rotate(-drawData.azimuthDegrees, pivot = metrics.center) }) {
        drawTickMarks(metrics, drawData)
        drawDegreeLabels(metrics, styles, drawData)
        drawCardinalAbbreviations(metrics, styles, drawData)
        drawData.qiblaDialDegrees?.let { qiblaDeg ->
            drawQiblaMarker(metrics, styles, drawData, qiblaDeg)
        }
    }
}

private fun DrawScope.drawQiblaMarker(
    metrics: CompassMetrics,
    styles: CompassStyles,
    drawData: CompassDrawData,
    qiblaDegrees: Float,
) {
    val angleRadians = qiblaDegrees * PI.toFloat() / 180f
    val sinAngle = sin(angleRadians)
    val cosAngle = cos(angleRadians)
    val accentColor = if (drawData.isQiblaAligned) drawData.alignedColor else drawData.primaryColor

    // Precision radial tick connecting the graduation ring toward the Kaaba icon
    val tickInner = metrics.outerRadius * 0.96f
    val tickOuter = metrics.outerRadius * 1.18f
    drawLine(
        color = accentColor,
        start = Offset(metrics.center.x + tickInner * sinAngle, metrics.center.y - tickInner * cosAngle),
        end = Offset(metrics.center.x + tickOuter * sinAngle, metrics.center.y - tickOuter * cosAngle),
        strokeWidth = metrics.canvasSize * 0.014f,
        cap = StrokeCap.Round,
    )

    // Kaaba emoji placed radially: base points toward circle center, top points outward.
    // Inside the -azimuthDegrees rotating group, rotating locally by +qiblaDegrees makes it upright at 12 o'clock.
    val tx = metrics.center.x + metrics.qiblaRadius * sinAngle
    val ty = metrics.center.y - metrics.qiblaRadius * cosAngle
    val measuredKaaba = drawData.textMeasurer.measure(text = KAABA_EMOJI, style = styles.kaabaStyle)
    val haloRadius = maxOf(measuredKaaba.size.width, measuredKaaba.size.height) * 0.63f

    withTransform({
        translate(tx, ty)
        rotate(degrees = qiblaDegrees, pivot = Offset.Zero)
    }) {
        if (drawData.isQiblaAligned) {
            drawCircle(
                color = drawData.alignedContainerColor,
                radius = haloRadius,
                center = Offset.Zero,
            )
            drawCircle(
                color = drawData.alignedColor,
                radius = haloRadius,
                center = Offset.Zero,
                style = Stroke(width = metrics.canvasSize * 0.0065f),
            )
        }
        drawText(
            textLayoutResult = measuredKaaba,
            topLeft = Offset(-measuredKaaba.size.width / 2f, -measuredKaaba.size.height / 2f),
        )
    }
}

private fun DrawScope.drawTickMarks(metrics: CompassMetrics, drawData: CompassDrawData) {
    for (degree in 0 until 360 step 2) {
        val angleRadians = degree * PI.toFloat() / 180f
        val sinAngle = sin(angleRadians)
        val cosAngle = cos(angleRadians)

        val tickLength: Float
        val strokeWidth: Float
        if (degree % 30 == 0) {
            tickLength = metrics.outerRadius * 0.14f
            strokeWidth = metrics.highlightedTickStroke
        } else {
            tickLength = metrics.outerRadius * 0.08f
            strokeWidth = metrics.smallTickStroke
        }

        val tickColor =
            when {
                degree == 0 -> drawData.errorColor
                degree % 30 == 0 -> drawData.onSurfaceColor
                else -> drawData.onSurfaceColor.copy(alpha = 0.85f)
            }
        val innerX = metrics.center.x + metrics.outerRadius * sinAngle
        val innerY = metrics.center.y - metrics.outerRadius * cosAngle
        val outerX = metrics.center.x + (metrics.outerRadius + tickLength) * sinAngle
        val outerY = metrics.center.y - (metrics.outerRadius + tickLength) * cosAngle

        drawLine(
            color = tickColor,
            start = Offset(innerX, innerY),
            end = Offset(outerX, outerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Square,
        )
    }
}

private fun DrawScope.drawDegreeLabels(
    metrics: CompassMetrics,
    styles: CompassStyles,
    drawData: CompassDrawData,
) {
    for (degree in 0 until 360 step 30) {
        val labelColor = if (degree == 0) drawData.errorColor else drawData.onSurfaceColor
        val measured =
            drawData.textMeasurer.measure(
                text = degree.toString(),
                style = styles.degreeStyle.copy(color = labelColor),
            )

        val angleRadians = degree * PI.toFloat() / 180f
        val tx = metrics.center.x + metrics.labelRadius * sin(angleRadians)
        val ty = metrics.center.y - metrics.labelRadius * cos(angleRadians)

        withTransform({
            translate(tx, ty)
            rotate(degrees = drawData.azimuthDegrees, pivot = Offset.Zero)
        }) {
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(-measured.size.width / 2f, -measured.size.height / 2f),
            )
        }
    }
}

private fun DrawScope.drawCardinalAbbreviations(
    metrics: CompassMetrics,
    styles: CompassStyles,
    drawData: CompassDrawData,
) {
    val cardinals =
        listOf(
            0 to drawData.northAbbreviation,
            90 to drawData.eastAbbreviation,
            180 to drawData.southAbbreviation,
            270 to drawData.westAbbreviation,
        )

    for ((degree, abbreviation) in cardinals) {
        val labelColor = if (degree == 0) drawData.errorColor else drawData.onSurfaceColor
        val measured =
            drawData.textMeasurer.measure(
                text = abbreviation,
                style = styles.cardinalStyle.copy(color = labelColor),
            )

        val angleRadians = degree * PI.toFloat() / 180f
        val tx = metrics.center.x + metrics.cardinalRadius * sin(angleRadians)
        val ty = metrics.center.y - metrics.cardinalRadius * cos(angleRadians)

        withTransform({
            translate(tx, ty)
            rotate(drawData.azimuthDegrees, pivot = Offset.Zero)
        }) {
            drawText(measured, topLeft = Offset(-measured.size.width / 2f, -measured.size.height / 2f))
        }
    }
}

private class CompassDrawData(
    val textMeasurer: TextMeasurer,
    val primaryColor: Color,
    val errorColor: Color,
    val onSurfaceColor: Color,
    val alignedColor: Color,
    val alignedContainerColor: Color,
    val azimuthDegrees: Float,
    val qiblaDialDegrees: Float?,
    val isQiblaAligned: Boolean,
    val northAbbreviation: String,
    val eastAbbreviation: String,
    val southAbbreviation: String,
    val westAbbreviation: String,
    val description: String,
    val stateDescription: String,
)

/**
 * Dedicated concentric rings preventing overlap between N/E/S/W, tick marks, degree numbers, radial `🕋` + green halo,
 * and the top heading arrowhead at every azimuth from 0° to 359°.
 */
private data class CompassMetrics(val canvasSize: Float, val center: Offset) {
    val cardinalRadius = canvasSize * 0.218f
    val outerRadius = canvasSize * 0.274f
    val labelRadius = canvasSize * 0.344f
    val qiblaRadius = canvasSize * 0.412f
    val highlightedTickStroke = canvasSize * 0.009f
    val smallTickStroke = canvasSize * 0.003f
}

private data class CompassStyles(
    val cardinalStyle: TextStyle,
    val degreeStyle: TextStyle,
    val kaabaStyle: TextStyle,
)

@Composable
@Preview(widthDp = 380, heightDp = 380, showBackground = true)
private fun CompassRosePreview(
    @PreviewParameter(CompassRoseAzimuthProvider::class) azimuth: Azimuth,
) {
    AppTheme {
        CompassRose(
            azimuth = azimuth,
            qiblaDialAzimuth = Azimuth(119f),
            isQiblaAligned = azimuth.roundedDegrees == 119,
        )
    }
}

private class CompassRoseAzimuthProvider : PreviewParameterProvider<Azimuth> {
    override val values: Sequence<Azimuth> =
        sequenceOf(
            Azimuth(0.0f),
            Azimuth(119.0f),
            Azimuth(268.1f),
        )
}
