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
package com.masticshell.android.qibla.ui.location

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.MapCityMarker
import com.masticshell.android.qibla.geo.WorldMapDatabase
import com.masticshell.android.qibla.ui.compass.KAABA_EMOJI
import com.masticshell.android.qibla.ui.compass.drawCenteredKaabaGlyph
import com.masticshell.android.qibla.ui.compass.rememberKaabaGlyphMetrics
import com.masticshell.android.qibla.ui.theme.LocalQiblaSemanticColors
import com.masticshell.android.qibla.util.QiblaCalculator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 250f
private const val MAX_MERCATOR_LAT = 85.0

private class ProjectedRing(
    val minNx: Float,
    val minNy: Float,
    val maxNx: Float,
    val maxNy: Float,
    val nxNyPairs: FloatArray,
)

/**
 * Interactive 100% offline vector world map drawn directly on a Compose [Canvas] using Natural Earth 1:50m country
 * boundaries, Web Mercator projection, progressive `cities500` markers with label collision rejection, a Mecca `🕋`
 * pin, and a subtle dashed geodesic great-circle arc from the selected point to the Kaaba.
 */
@Composable
fun WorldMapCanvas(
    worldMap: WorldMapDatabase?,
    visibleCities: List<MapCityMarker>,
    selectedLat: Double?,
    selectedLon: Double?,
    onViewportChanged: (minLon: Double, minLat: Double, maxLon: Double, maxLat: Double) -> Unit,
    onPointTapped: (lat: Double, lon: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val oceanColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val landColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val labelHaloColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val semanticColors = LocalQiblaSemanticColors.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 160)
    val kaabaGlyphMetrics = rememberKaabaGlyphMetrics(textMeasurer)

    // Normalized Web Mercator center in [0..1] × [0..1] (initially centered near Europe/Middle East/Africa)
    var centerNx by remember { mutableFloatStateOf(lonToNx(selectedLon ?: 20.0)) }
    var centerNy by remember { mutableFloatStateOf(latToNy(selectedLat ?: 28.0)) }
    var zoom by remember { mutableFloatStateOf(if (selectedLat != null) 4f else 1.4f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    fun baseScale(size: IntSize): Float = maxOf(size.width.toFloat(), 1f)

    fun screenToNormalized(offset: Offset, size: IntSize): Pair<Float, Float> {
        val worldPx = baseScale(size) * zoom
        val nx = centerNx + (offset.x - size.width / 2f) / worldPx
        val ny = centerNy + (offset.y - size.height / 2f) / worldPx
        return nx to ny
    }

    fun clampCamera(nx: Float, ny: Float, z: Float): Triple<Float, Float, Float> {
        val cz = z.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val cnx = nx.coerceIn(0f, 1f)
        val cny = ny.coerceIn(0.05f, 0.95f)
        return Triple(cnx, cny, cz)
    }

    LaunchedEffect(worldMap, centerNx, centerNy, zoom, canvasSize) {
        if (worldMap == null || canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        val (leftNx, topNy) = screenToNormalized(Offset.Zero, canvasSize)
        val (rightNx, bottomNy) =
            screenToNormalized(Offset(canvasSize.width.toFloat(), canvasSize.height.toFloat()), canvasSize)
        val minLon = nxToLon(leftNx.coerceIn(0f, 1f))
        val maxLon = nxToLon(rightNx.coerceIn(0f, 1f))
        val maxLat = nyToLat(topNy.coerceIn(0f, 1f))
        val minLat = nyToLat(bottomNy.coerceIn(0f, 1f))
        onViewportChanged(minLon, minLat, maxLon, maxLat)
    }

    val cityLabelStyle =
        MaterialTheme.typography.labelSmall.copy(
            color = onSurfaceColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    val kaabaStyle = TextStyle(fontSize = 18.sp)

    val geodesicArc =
        remember(selectedLat, selectedLon) {
            if (selectedLat != null && selectedLon != null) {
                QiblaCalculator.geodesicArcToKaaba(selectedLat, selectedLon, steps = 56)
            } else {
                emptyList()
            }
        }

    val projectedRings =
        remember(worldMap) {
            worldMap?.rings?.mapNotNull { ring ->
                val pairs = ring.lonLatPairs
                if (pairs.size < 6) return@mapNotNull null
                val out = FloatArray(pairs.size)
                var i = 0
                while (i < pairs.size) {
                    out[i] = lonToNx(pairs[i].toDouble())
                    out[i + 1] = latToNy(pairs[i + 1].toDouble())
                    i += 2
                }
                ProjectedRing(
                    minNx = lonToNx(ring.minLon.toDouble()),
                    minNy = latToNy(ring.maxLat.toDouble()),
                    maxNx = lonToNx(ring.maxLon.toDouble()),
                    maxNy = latToNy(ring.minLat.toDouble()),
                    nxNyPairs = out,
                )
            } ?: emptyList()
        }

    val reusablePath = remember { Path() }

    Box(
        modifier = modifier.background(oceanColor).clipToBounds().onSizeChanged { canvasSize = it },
    ) {
        if (worldMap == null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            Canvas(
                modifier =
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, gestureZoom, _ ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val oldWorldPx = w * zoom
                                val newZoom = (zoom * gestureZoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                                val newWorldPx = w * newZoom

                                // Keep centroid anchored during pinch-to-zoom, then apply pan
                                val focusNx = centerNx + (centroid.x - w / 2f) / oldWorldPx
                                val focusNy = centerNy + (centroid.y - h / 2f) / oldWorldPx
                                val nextNx = focusNx - (centroid.x + pan.x - w / 2f) / newWorldPx
                                val nextNy = focusNy - (centroid.y + pan.y - h / 2f) / newWorldPx

                                val (cnx, cny, cz) = clampCamera(nextNx, nextNy, newZoom)
                                centerNx = cnx
                                centerNy = cny
                                zoom = cz
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { tapOffset ->
                                    val (tapNx, tapNy) = screenToNormalized(tapOffset, size)
                                    val (cnx, cny, cz) = clampCamera(tapNx, tapNy, zoom * 2.4f)
                                    centerNx = cnx
                                    centerNy = cny
                                    zoom = cz
                                },
                                onTap = { tapOffset ->
                                    val (tapNx, tapNy) = screenToNormalized(tapOffset, size)
                                    val lon = nxToLon(tapNx.coerceIn(0f, 1f))
                                    val lat = nyToLat(tapNy.coerceIn(0.001f, 0.999f))
                                    onPointTapped(lat, lon)
                                },
                            )
                        },
            ) {
                val worldPx = size.width.coerceAtLeast(1f) * zoom
                val halfW = size.width / 2f
                val halfH = size.height / 2f

                fun toScreenX(lon: Double): Float = halfW + (lonToNx(lon) - centerNx) * worldPx
                fun toScreenY(lat: Double): Float = halfH + (latToNy(lat) - centerNy) * worldPx

                val viewMinNx = ((0f - halfW) / worldPx + centerNx).coerceIn(0f, 1f)
                val viewMaxNx = ((size.width - halfW) / worldPx + centerNx).coerceIn(0f, 1f)
                val viewMinNy = ((0f - halfH) / worldPx + centerNy).coerceIn(0f, 1f)
                val viewMaxNy = ((size.height - halfH) / worldPx + centerNy).coerceIn(0f, 1f)

                // Subtle graticule lines
                drawGraticule(worldPx, halfW, halfH, centerNx, centerNy, borderColor.copy(alpha = 0.25f))

                // Country / island polygons with pre-projected Web Mercator coordinates & frustum culling
                val borderStroke = Stroke(width = (0.8.dp.toPx()).coerceIn(0.6f, 2f))
                for (ring in projectedRings) {
                    if (
                        ring.maxNx < viewMinNx ||
                            ring.minNx > viewMaxNx ||
                            ring.maxNy < viewMinNy ||
                            ring.minNy > viewMaxNy
                    ) {
                        continue
                    }
                    // Skip tiny islets that occupy less than ~1 px at the current zoom
                    if ((ring.maxNx - ring.minNx) * worldPx < 0.8f && (ring.maxNy - ring.minNy) * worldPx < 0.8f) {
                        continue
                    }

                    val pairs = ring.nxNyPairs
                    reusablePath.rewind()
                    val firstX = halfW + (pairs[0] - centerNx) * worldPx
                    val firstY = halfH + (pairs[1] - centerNy) * worldPx
                    reusablePath.moveTo(firstX, firstY)
                    var lastX = firstX
                    var lastY = firstY
                    var i = 2
                    while (i < pairs.size) {
                        val x = halfW + (pairs[i] - centerNx) * worldPx
                        val y = halfH + (pairs[i + 1] - centerNy) * worldPx
                        if (abs(x - lastX) >= 0.75f || abs(y - lastY) >= 0.75f) {
                            reusablePath.lineTo(x, y)
                            lastX = x
                            lastY = y
                        }
                        i += 2
                    }
                    reusablePath.close()
                    drawPath(reusablePath, color = landColor)
                    drawPath(reusablePath, color = borderColor, style = borderStroke)
                }

                // Dashed geodesic arc from selected pin to Mecca
                if (geodesicArc.size >= 2) {
                    reusablePath.rewind()
                    var prevLon = geodesicArc[0].first
                    reusablePath.moveTo(toScreenX(prevLon), toScreenY(geodesicArc[0].second))
                    for (k in 1 until geodesicArc.size) {
                        val (lon, lat) = geodesicArc[k]
                        val sx = toScreenX(lon)
                        val sy = toScreenY(lat)
                        if (abs(lon - prevLon) > 180.0) {
                            reusablePath.moveTo(sx, sy)
                        } else {
                            reusablePath.lineTo(sx, sy)
                        }
                        prevLon = lon
                    }
                    drawPath(
                        path = reusablePath,
                        color = semanticColors.aligned,
                        style =
                            Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                            ),
                    )
                }

                // Progressive city dots and collision-free labels (ordered population desc)
                val placedBoxes = ArrayList<Rect>(48)
                val maxLabels =
                    when {
                        zoom < 2.5f -> 18
                        zoom < 8f -> 28
                        zoom < 25f -> 38
                        else -> 50
                    }
                val dotRadius = if (zoom > 15f) 3.dp.toPx() else 2.2.dp.toPx()
                val labelMargin = 4.dp.toPx()
                val labelHaloStroke = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round)

                for (city in visibleCities) {
                    val cx = toScreenX(city.longitude)
                    val cy = toScreenY(city.latitude)
                    if (cx < -10f || cx > size.width + 10f || cy < -10f || cy > size.height + 10f) continue

                    drawCircle(
                        color = onSurfaceVariant.copy(alpha = 0.7f),
                        radius = dotRadius,
                        center = Offset(cx, cy),
                    )

                    if (placedBoxes.size < maxLabels) {
                        val measured = textMeasurer.measure(city.name, cityLabelStyle, maxLines = 1)
                        val lx = cx + dotRadius + 3.dp.toPx()
                        val ly = cy - measured.size.height / 2f
                        val box =
                            Rect(
                                left = lx - labelMargin,
                                top = ly - labelMargin / 2f,
                                right = lx + measured.size.width + labelMargin,
                                bottom = ly + measured.size.height + labelMargin / 2f,
                            )
                        if (
                            box.left >= 0f &&
                                box.right <= size.width &&
                                box.top >= 0f &&
                                box.bottom <= size.height &&
                                placedBoxes.none { it.overlaps(box) }
                        ) {
                            placedBoxes.add(box)
                            val topLeft = Offset(lx, ly)
                            drawText(
                                textLayoutResult = measured,
                                color = labelHaloColor,
                                topLeft = topLeft,
                                drawStyle = labelHaloStroke,
                            )
                            drawText(measured, topLeft = topLeft)
                        }
                    }
                }

                // Kaaba marker at Mecca
                val mx = toScreenX(QiblaCalculator.KAABA_LON)
                val my = toScreenY(QiblaCalculator.KAABA_LAT)
                if (mx in -30f..(size.width + 30f) && my in -30f..(size.height + 30f)) {
                    val measuredKaaba = textMeasurer.measure(KAABA_EMOJI, kaabaStyle)
                    drawCenteredKaabaGlyph(
                        measuredKaaba = measuredKaaba,
                        glyphMetrics = kaabaGlyphMetrics,
                        center = Offset(mx, my),
                        showHalo = true,
                        haloFillColor = semanticColors.alignedContainer,
                        haloStrokeColor = semanticColors.aligned,
                        haloStrokeWidth = 1.5.dp.toPx(),
                        maxHaloRadius = 22.dp.toPx(),
                    )
                }

                // Selected location pin
                if (selectedLat != null && selectedLon != null) {
                    val px = toScreenX(selectedLon)
                    val py = toScreenY(selectedLat)
                    drawCircle(color = primaryColor.copy(alpha = 0.25f), radius = 14.dp.toPx(), center = Offset(px, py))
                    drawCircle(color = primaryColor, radius = 6.dp.toPx(), center = Offset(px, py))
                    drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = Offset(px, py))
                }
            }

            // Accessible zoom & reset controls
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilledTonalIconButton(
                    onClick = { zoom = (zoom * 2f).coerceIn(MIN_ZOOM, MAX_ZOOM) },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = stringResource(R.string.map_zoom_in),
                    )
                }
                FilledTonalIconButton(
                    onClick = { zoom = (zoom / 2f).coerceIn(MIN_ZOOM, MAX_ZOOM) },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_remove),
                        contentDescription = stringResource(R.string.map_zoom_out),
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        centerNx = lonToNx(20.0)
                        centerNy = latToNy(28.0)
                        zoom = 1.4f
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_public),
                        contentDescription = stringResource(R.string.map_reset_view),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawGraticule(
    worldPx: Float,
    halfW: Float,
    halfH: Float,
    centerNx: Float,
    centerNy: Float,
    color: Color,
) {
    val stroke = 0.6.dp.toPx()
    for (lon in -180..180 step 30) {
        val x = halfW + (lonToNx(lon.toDouble()) - centerNx) * worldPx
        if (x in 0f..size.width) {
            drawLine(color = color, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = stroke)
        }
    }
    for (lat in -60..60 step 30) {
        val y = halfH + (latToNy(lat.toDouble()) - centerNy) * worldPx
        if (y in 0f..size.height) {
            drawLine(color = color, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = stroke)
        }
    }
}

private fun lonToNx(lon: Double): Float = ((lon + 180.0) / 360.0).toFloat()

private fun nxToLon(nx: Float): Double = nx * 360.0 - 180.0

private fun latToNy(lat: Double): Float {
    val clamped = lat.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
    val rad = Math.toRadians(clamped)
    val merc = ln(tan(PI / 4.0 + rad / 2.0))
    return ((1.0 - merc / PI) / 2.0).toFloat()
}

private fun nyToLat(ny: Float): Double {
    val n = PI - 2.0 * PI * ny
    return Math.toDegrees(atan(sinh(n))).coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
}
