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

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.sqrt

/** Ratio of the green highlight circle radius to the emoji's exact opaque-pixel circumradius (preset C). */
internal const val KAABA_HALO_MARGIN_MULTIPLIER = 1.38f

private const val PROBE_FONT_SIZE_PX = 96f
private const val PROBE_PADDING_PX = 48
private const val PROBE_ALPHA_THRESHOLD = 20

/**
 * Device-exact normalized ink bounds of [KAABA_EMOJI] inside Compose's [TextLayoutResult] box.
 *
 * Emoji fonts (notably Android's Noto Color Emoji) sit below the vertical midpoint of their font-metric ascent/descent
 * box, causing a circle centered on `measured.size / 2` to appear shifted upward relative to the visible glyph.
 * Measuring the actual opaque pixels once guarantees pixel-true centering across all OEM fonts and ROMs.
 */
@Immutable
internal data class KaabaGlyphMetrics(
    val inkCenterXFraction: Float,
    val inkCenterYFraction: Float,
    val inkRadiusFraction: Float,
) {
    companion object {
        val FALLBACK =
            KaabaGlyphMetrics(
                inkCenterXFraction = 0.5f,
                inkCenterYFraction = 0.5f,
                inkRadiusFraction = 0.52f,
            )
    }
}

@Composable
internal fun rememberKaabaGlyphMetrics(textMeasurer: TextMeasurer): KaabaGlyphMetrics {
    val density = LocalDensity.current
    return remember(textMeasurer, density) { measureKaabaGlyphMetrics(textMeasurer, density) }
}

private fun measureKaabaGlyphMetrics(
    textMeasurer: TextMeasurer,
    density: Density,
): KaabaGlyphMetrics = runCatching {
    val probeStyle = TextStyle(fontSize = with(density) { PROBE_FONT_SIZE_PX.toSp() })
    val measured = textMeasurer.measure(text = KAABA_EMOJI, style = probeStyle)
    val layoutW = measured.size.width
    val layoutH = measured.size.height
    if (layoutW <= 0 || layoutH <= 0) return@runCatching KaabaGlyphMetrics.FALLBACK

    val bmpW = layoutW + PROBE_PADDING_PX * 2
    val bmpH = layoutH + PROBE_PADDING_PX * 2
    val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
    try {
        val drawScope = CanvasDrawScope()
        drawScope.draw(
            density = density,
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap.asImageBitmap()),
            size = Size(bmpW.toFloat(), bmpH.toFloat()),
        ) {
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(PROBE_PADDING_PX.toFloat(), PROBE_PADDING_PX.toFloat()),
            )
        }

        val pixels = IntArray(bmpW * bmpH)
        bitmap.getPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)

        var minX = bmpW
        var maxX = -1
        var minY = bmpH
        var maxY = -1
        for (y in 0 until bmpH) {
            val rowOffset = y * bmpW
            for (x in 0 until bmpW) {
                val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (alpha > PROBE_ALPHA_THRESHOLD) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return@runCatching KaabaGlyphMetrics.FALLBACK

        val inkCx = (minX + maxX) / 2f
        val inkCy = (minY + maxY) / 2f
        var maxDistSq = 0f
        for (y in minY..maxY) {
            val rowOffset = y * bmpW
            val dy = y - inkCy
            val dySq = dy * dy
            for (x in minX..maxX) {
                val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (alpha > PROBE_ALPHA_THRESHOLD) {
                    val dx = x - inkCx
                    val dSq = dx * dx + dySq
                    if (dSq > maxDistSq) maxDistSq = dSq
                }
            }
        }

        val maxDim = maxOf(layoutW, layoutH).toFloat()
        KaabaGlyphMetrics(
            inkCenterXFraction = (inkCx - PROBE_PADDING_PX) / layoutW.toFloat(),
            inkCenterYFraction = (inkCy - PROBE_PADDING_PX) / layoutH.toFloat(),
            inkRadiusFraction = (sqrt(maxDistSq) / maxDim).coerceIn(0.30f, 0.85f),
        )
    } finally {
        bitmap.recycle()
    }
}
    .getOrDefault(KaabaGlyphMetrics.FALLBACK)

/**
 * Draws [measuredKaaba] with its visible opaque ink centered exactly at [center], optionally surrounded by a green halo
 * circle sized to [KAABA_HALO_MARGIN_MULTIPLIER] × exact ink circumradius.
 */
internal fun DrawScope.drawCenteredKaabaGlyph(
    measuredKaaba: TextLayoutResult,
    glyphMetrics: KaabaGlyphMetrics,
    center: Offset,
    showHalo: Boolean,
    haloFillColor: Color,
    haloStrokeColor: Color,
    haloStrokeWidth: Float,
    maxHaloRadius: Float = Float.POSITIVE_INFINITY,
) {
    if (showHalo) {
        val maxDim = maxOf(measuredKaaba.size.width, measuredKaaba.size.height).toFloat()
        val haloRadius =
            (maxDim * glyphMetrics.inkRadiusFraction * KAABA_HALO_MARGIN_MULTIPLIER).coerceAtMost(maxHaloRadius)
        drawCircle(color = haloFillColor, radius = haloRadius, center = center)
        drawCircle(
            color = haloStrokeColor,
            radius = haloRadius,
            center = center,
            style = Stroke(width = haloStrokeWidth),
        )
    }
    drawText(
        textLayoutResult = measuredKaaba,
        topLeft =
            Offset(
                x = center.x - measuredKaaba.size.width * glyphMetrics.inkCenterXFraction,
                y = center.y - measuredKaaba.size.height * glyphMetrics.inkCenterYFraction,
            ),
    )
}
