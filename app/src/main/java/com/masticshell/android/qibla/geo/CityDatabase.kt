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
package com.masticshell.android.qibla.geo

import com.masticshell.android.qibla.data.CitySearchResult
import com.masticshell.android.qibla.data.MapCityMarker
import com.masticshell.android.qibla.data.NearestCityMatch
import com.masticshell.android.qibla.util.QiblaCalculator
import com.masticshell.android.qibla.util.TextNormalizer
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor

private const val GRID_COLS = 180 // 2° longitude cells [-180, 180)
private const val GRID_ROWS = 90 // 2° latitude cells [-90, 90)
private const val GRID_CELL_COUNT = GRID_COLS * GRID_ROWS
private const val NONE_U16 = 0xFFFF
private const val FORMAT_VERSION = 1

/** Packed normalized aliases (magic `QBLA`, v1) indexed 1:1 with [CityDatabase]. */
class CityAliasIndex
internal constructor(
    val cityCount: Int,
    internal val packed: ByteArray,
    internal val offsets: IntArray,
)

/**
 * Compact flat-array offline city database (`QBLC` v1, sorted by population descending) with a 2° × 2° spatial grid for
 * fast reverse geocoding and map viewport queries, plus zero-allocation UTF-8 byte search.
 */
class CityDatabase
private constructor(
    val cityCount: Int,
    private val countries: Array<String>,
    private val admin1Names: Array<String>,
    private val latE4: IntArray,
    private val lonE4: IntArray,
    private val countryIdx: ShortArray,
    private val admin1Idx: ShortArray,
    private val population: IntArray,
    private val namesPacked: ByteArray,
    private val nameOffsets: IntArray,
    private val cellStarts: IntArray,
    private val cellIndices: IntArray,
) {
    @Volatile private var normNamesPacked: ByteArray? = null
    @Volatile private var normNameOffsets: IntArray? = null

    fun clearNormalizedNameCache() {
        normNamesPacked = null
        normNameOffsets = null
    }

    private fun ensureNormalizedNames(): Pair<ByteArray, IntArray> {
        val existingPacked = normNamesPacked
        val existingOffsets = normNameOffsets
        if (existingPacked != null && existingOffsets != null) {
            return existingPacked to existingOffsets
        }
        synchronized(this) {
            val p2 = normNamesPacked
            val o2 = normNameOffsets
            if (p2 != null && o2 != null) return p2 to o2

            val offsets = IntArray(cityCount + 1)
            val baos = ByteArrayOutputStream(namesPacked.size)
            for (i in 0 until cityCount) {
                offsets[i] = baos.size()
                val raw = readName(i)
                val norm = TextNormalizer.normalize(raw)
                if (norm.isNotEmpty()) {
                    baos.write(norm.toByteArray(StandardCharsets.UTF_8))
                }
            }
            offsets[cityCount] = baos.size()
            val packed = baos.toByteArray()
            normNamesPacked = packed
            normNameOffsets = offsets
            return packed to offsets
        }
    }

    fun search(query: String, aliases: CityAliasIndex?, limit: Int = 50): List<CitySearchResult> {
        val normQuery = TextNormalizer.normalize(query)
        if (normQuery.isEmpty() || limit <= 0) return emptyList()

        val qBytes = normQuery.toByteArray(StandardCharsets.UTF_8)
        val allowSubstring = normQuery.length >= 3
        val (normPacked, normOffsets) = ensureNormalizedNames()
        val aliasPacked = aliases?.takeIf { it.cityCount == cityCount }?.packed
        val aliasOffsets = aliases?.takeIf { it.cityCount == cityCount }?.offsets

        val exact = IntArray(limit)
        val prefix = IntArray(limit)
        val wordStart = IntArray(limit)
        val substring = IntArray(limit)
        var exactCount = 0
        var prefixCount = 0
        var wordStartCount = 0
        var subCount = 0

        for (i in 0 until cityCount) {
            var bestRank = matchSegment(normPacked, normOffsets[i], normOffsets[i + 1], qBytes, allowSubstring)

            if (bestRank != 0 && aliasPacked != null && aliasOffsets != null) {
                val aStart = aliasOffsets[i]
                val aEnd = aliasOffsets[i + 1]
                if (aStart < aEnd) {
                    var segStart = aStart
                    var p = aStart
                    while (p <= aEnd) {
                        if (p == aEnd || aliasPacked[p] == 0.toByte()) {
                            if (p > segStart) {
                                val r = matchSegment(aliasPacked, segStart, p, qBytes, allowSubstring)
                                if (r < bestRank) {
                                    bestRank = r
                                    if (bestRank == 0) break
                                }
                            }
                            segStart = p + 1
                        }
                        p++
                    }
                }
            }

            when (bestRank) {
                0 -> {
                    exact[exactCount++] = i
                    if (exactCount == limit) break
                }
                1 -> if (exactCount + prefixCount < limit) prefix[prefixCount++] = i
                2 -> if (exactCount + prefixCount + wordStartCount < limit) wordStart[wordStartCount++] = i
                3 -> if (exactCount + prefixCount + wordStartCount + subCount < limit) substring[subCount++] = i
            }
        }

        val total = minOf(limit, exactCount + prefixCount + wordStartCount + subCount)
        val results = ArrayList<CitySearchResult>(total)
        appendBucket(results, exact, exactCount, limit)
        appendBucket(results, prefix, prefixCount, limit)
        appendBucket(results, wordStart, wordStartCount, limit)
        appendBucket(results, substring, subCount, limit)
        return results
    }

    private fun appendBucket(out: MutableList<CitySearchResult>, bucket: IntArray, count: Int, limit: Int) {
        for (k in 0 until count) {
            if (out.size >= limit) return
            val idx = bucket[k]
            val cIdx = countryIdx[idx].toInt() and 0xFFFF
            val aIdx = admin1Idx[idx].toInt() and 0xFFFF
            out.add(
                CitySearchResult(
                    name = readName(idx),
                    admin1 = if (aIdx != NONE_U16 && aIdx < admin1Names.size) admin1Names[aIdx] else null,
                    countryCode = if (cIdx != NONE_U16 && cIdx < countries.size) countries[cIdx] else null,
                    latitude = latE4[idx] / 10_000.0,
                    longitude = lonE4[idx] / 10_000.0,
                    population = population[idx],
                ),
            )
        }
    }

    /**
     * Finds the nearest city within [maxSearchRadiusKm] (default 250 km, plenty above the 100 km reverse-geocode
     * cutoff). Returns `null` if no settlement exists inside that radius (e.g. open ocean).
     */
    fun nearestCity(lat: Double, lon: Double, maxSearchRadiusKm: Double = 250.0): NearestCityMatch? {
        if (cityCount == 0) return null
        val centerRow = latToRow(lat)
        val centerCol = lonToCol(lon)

        val latDeg = maxSearchRadiusKm / 111.0
        val rowRadius = ceil(latDeg / 2.0).toInt().coerceIn(1, GRID_ROWS)
        val cosLat = cos(Math.toRadians(lat.coerceIn(-89.0, 89.0))).coerceAtLeast(0.05)
        val lonDeg = maxSearchRadiusKm / (111.0 * cosLat)
        val colRadius = ceil(lonDeg / 2.0).toInt().coerceIn(1, GRID_COLS / 2)

        var bestIdx = -1
        var bestDist = Double.POSITIVE_INFINITY

        val maxRing = maxOf(rowRadius, colRadius)
        for (ring in 0..maxRing) {
            val rMin = (centerRow - minOf(ring, rowRadius)).coerceAtLeast(0)
            val rMax = (centerRow + minOf(ring, rowRadius)).coerceAtMost(GRID_ROWS - 1)
            val cSpan = minOf(ring, colRadius)

            for (r in rMin..rMax) {
                for (dc in -cSpan..cSpan) {
                    val onRingEdge = kotlin.math.abs(r - centerRow) == ring || kotlin.math.abs(dc) == ring
                    if (ring > 0 && !onRingEdge) continue

                    val c = ((centerCol + dc) % GRID_COLS + GRID_COLS) % GRID_COLS
                    val cell = r * GRID_COLS + c
                    val start = cellStarts[cell]
                    val end = cellStarts[cell + 1]
                    for (k in start until end) {
                        val idx = cellIndices[k]
                        val d = QiblaCalculator.haversineMeters(lat, lon, latE4[idx] / 10_000.0, lonE4[idx] / 10_000.0)
                        if (d < bestDist) {
                            bestDist = d
                            bestIdx = idx
                        }
                    }
                }
            }

            // Safe early stop once we have checked at least 1 outer buffer ring beyond current best distance
            if (bestIdx != -1 && ring >= 1) {
                val minRingDistMeters = (ring - 1) * 2.0 * 111_000.0 * cosLat
                if (minRingDistMeters > bestDist) break
            }
        }

        if (bestIdx == -1 || bestDist > maxSearchRadiusKm * 1_000.0) return null
        val cIdx = countryIdx[bestIdx].toInt() and 0xFFFF
        return NearestCityMatch(
            cityName = readName(bestIdx),
            countryCode = if (cIdx != NONE_U16 && cIdx < countries.size) countries[cIdx] else null,
            distanceMeters = bestDist,
        )
    }

    /** Returns up to [maxCount] most populous cities inside the given lon/lat bounding box (population desc). */
    fun citiesInBounds(
        minLon: Double,
        minLat: Double,
        maxLon: Double,
        maxLat: Double,
        maxCount: Int,
    ): List<MapCityMarker> {
        if (cityCount == 0 || maxCount <= 0) return emptyList()
        val clampedMinLat = minLat.coerceIn(-90.0, 90.0)
        val clampedMaxLat = maxLat.coerceIn(-90.0, 90.0)
        val clampedMinLon = minLon.coerceIn(-180.0, 180.0)
        val clampedMaxLon = maxLon.coerceIn(-180.0, 180.0)
        if (clampedMinLat > clampedMaxLat || clampedMinLon > clampedMaxLon) return emptyList()

        val minLatE4 = floor(clampedMinLat * 10_000.0).toInt()
        val maxLatE4 = ceil(clampedMaxLat * 10_000.0).toInt()
        val minLonE4 = floor(clampedMinLon * 10_000.0).toInt()
        val maxLonE4 = ceil(clampedMaxLon * 10_000.0).toInt()

        // Wide viewport: scanning top-population rows directly is sub-millisecond
        if ((clampedMaxLon - clampedMinLon) > 60.0 && (clampedMaxLat - clampedMinLat) > 30.0) {
            val out = ArrayList<MapCityMarker>(maxCount)
            for (i in 0 until cityCount) {
                if (latE4[i] in minLatE4..maxLatE4 && lonE4[i] in minLonE4..maxLonE4) {
                    out.add(toMapMarker(i))
                    if (out.size >= maxCount) break
                }
            }
            return out
        }

        val rMin = latToRow(clampedMinLat)
        val rMax = latToRow(clampedMaxLat)
        val cMin = lonToCol(clampedMinLon)
        val cMax = lonToCol(clampedMaxLon)
        val candidateIndices = ArrayList<Int>(maxCount * 4)
        val perCellCap = maxOf(6, maxCount / maxOf(1, (rMax - rMin + 1) * (cMax - cMin + 1) / 3))

        for (r in rMin..rMax) {
            for (c in cMin..cMax) {
                val cell = r * GRID_COLS + c
                val start = cellStarts[cell]
                val end = cellStarts[cell + 1]
                var taken = 0
                for (k in start until end) {
                    val idx = cellIndices[k]
                    if (latE4[idx] in minLatE4..maxLatE4 && lonE4[idx] in minLonE4..maxLonE4) {
                        candidateIndices.add(idx)
                        taken++
                        if (taken >= perCellCap) break
                    }
                }
            }
        }

        // Smaller index == higher population because QBLC is sorted by population descending
        candidateIndices.sort()
        val count = minOf(maxCount, candidateIndices.size)
        val out = ArrayList<MapCityMarker>(count)
        for (k in 0 until count) {
            out.add(toMapMarker(candidateIndices[k]))
        }
        return out
    }

    private fun toMapMarker(idx: Int): MapCityMarker {
        val cIdx = countryIdx[idx].toInt() and 0xFFFF
        return MapCityMarker(
            name = readName(idx),
            countryCode = if (cIdx != NONE_U16 && cIdx < countries.size) countries[cIdx] else null,
            latitude = latE4[idx] / 10_000.0,
            longitude = lonE4[idx] / 10_000.0,
            population = population[idx],
        )
    }

    private fun readName(idx: Int): String {
        val start = nameOffsets[idx]
        val len = nameOffsets[idx + 1] - start
        return String(namesPacked, start, len, StandardCharsets.UTF_8)
    }

    companion object {
        private const val RANK_NONE = Int.MAX_VALUE

        fun loadCore(input: InputStream): CityDatabase {
            DataInputStream(BufferedInputStream(GZIPInputStream(input, 1 shl 16), 1 shl 16)).use { dis ->
                val magic = ByteArray(4)
                dis.readFully(magic)
                require(String(magic, StandardCharsets.US_ASCII) == "QBLC") { "Invalid cities_core magic" }
                val version = dis.readUnsignedByte()
                require(version == FORMAT_VERSION) { "Unsupported cities_core version: $version" }

                val count = dis.readInt()
                val countryCount = dis.readUnsignedShort()
                val countries =
                    Array(countryCount) {
                        val c0 = dis.readUnsignedByte().toChar()
                        val c1 = dis.readUnsignedByte().toChar()
                        "$c0$c1"
                    }
                val adminCount = dis.readUnsignedShort()
                val admin1Names =
                    Array(adminCount) {
                        val len = dis.readUnsignedByte()
                        val buf = ByteArray(len)
                        dis.readFully(buf)
                        String(buf, StandardCharsets.UTF_8)
                    }

                val latE4 = IntArray(count)
                val lonE4 = IntArray(count)
                val countryIdx = ShortArray(count)
                val admin1Idx = ShortArray(count)
                val population = IntArray(count)
                val nameOffsets = IntArray(count + 1)
                val namesOut = ByteArrayOutputStream(maxOf(256, count * 12))
                val nameBuf = ByteArray(256)
                val cellCounts = IntArray(GRID_CELL_COUNT)

                for (i in 0 until count) {
                    val la = readS24(dis)
                    val lo = readS24(dis)
                    latE4[i] = la
                    lonE4[i] = lo
                    countryIdx[i] = dis.readUnsignedShort().toShort()
                    admin1Idx[i] = dis.readUnsignedShort().toShort()
                    population[i] = dis.readInt()
                    val nLen = dis.readUnsignedByte()
                    dis.readFully(nameBuf, 0, nLen)
                    nameOffsets[i] = namesOut.size()
                    namesOut.write(nameBuf, 0, nLen)

                    val cell = latToRow(la / 10_000.0) * GRID_COLS + lonToCol(lo / 10_000.0)
                    cellCounts[cell]++
                }
                nameOffsets[count] = namesOut.size()

                // Two-pass counting sort preserves population-descending order inside every cell
                val cellStarts = IntArray(GRID_CELL_COUNT + 1)
                for (c in 0 until GRID_CELL_COUNT) {
                    cellStarts[c + 1] = cellStarts[c] + cellCounts[c]
                }
                val cellCursor = cellStarts.copyOf(GRID_CELL_COUNT)
                val cellIndices = IntArray(count)
                for (i in 0 until count) {
                    val cell = latToRow(latE4[i] / 10_000.0) * GRID_COLS + lonToCol(lonE4[i] / 10_000.0)
                    cellIndices[cellCursor[cell]++] = i
                }

                return CityDatabase(
                    cityCount = count,
                    countries = countries,
                    admin1Names = admin1Names,
                    latE4 = latE4,
                    lonE4 = lonE4,
                    countryIdx = countryIdx,
                    admin1Idx = admin1Idx,
                    population = population,
                    namesPacked = namesOut.toByteArray(),
                    nameOffsets = nameOffsets,
                    cellStarts = cellStarts,
                    cellIndices = cellIndices,
                )
            }
        }

        fun loadAliases(input: InputStream): CityAliasIndex {
            DataInputStream(BufferedInputStream(GZIPInputStream(input, 1 shl 16), 1 shl 16)).use { dis ->
                val magic = ByteArray(4)
                dis.readFully(magic)
                require(String(magic, StandardCharsets.US_ASCII) == "QBLA") { "Invalid cities_aliases magic" }
                val version = dis.readUnsignedByte()
                require(version == FORMAT_VERSION) { "Unsupported cities_aliases version: $version" }

                val count = dis.readInt()
                val offsets = IntArray(count + 1)
                val out = ByteArrayOutputStream(maxOf(256, count * 24))
                var buf = ByteArray(4096)
                for (i in 0 until count) {
                    val len = readUVarInt(dis)
                    offsets[i] = out.size()
                    if (len > 0) {
                        if (len > buf.size) buf = ByteArray(len)
                        dis.readFully(buf, 0, len)
                        out.write(buf, 0, len)
                    }
                }
                offsets[count] = out.size()
                return CityAliasIndex(cityCount = count, packed = out.toByteArray(), offsets = offsets)
            }
        }

        private fun readS24(dis: DataInputStream): Int {
            val b0 = dis.readUnsignedByte()
            val b1 = dis.readUnsignedByte()
            val b2 = dis.readUnsignedByte()
            val raw = (b0 shl 16) or (b1 shl 8) or b2
            return if ((raw and 0x800000) != 0) raw or -0x1000000 else raw
        }

        private fun readUVarInt(dis: DataInputStream): Int {
            var result = 0
            var shift = 0
            while (true) {
                val b = dis.readUnsignedByte()
                result = result or ((b and 0x7F) shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
                require(shift <= 28) { "Malformed varint" }
            }
        }

        private fun latToRow(lat: Double): Int = floor((lat + 90.0) / 2.0).toInt().coerceIn(0, GRID_ROWS - 1)

        private fun lonToCol(lon: Double): Int = floor((lon + 180.0) / 2.0).toInt().coerceIn(0, GRID_COLS - 1)

        /**
         * Returns `0` (exact), `1` (prefix), `2` (word start after space), `3` (substring when allowed), or
         * [RANK_NONE]. Operates directly on UTF-8 bytes without allocating strings.
         */
        private fun matchSegment(
            data: ByteArray,
            start: Int,
            end: Int,
            query: ByteArray,
            allowSubstring: Boolean,
        ): Int {
            val qLen = query.size
            val segLen = end - start
            if (qLen == 0 || segLen < qLen) return RANK_NONE

            if (regionEquals(data, start, query)) {
                return if (segLen == qLen) 0 else 1
            }

            val first = query[0]
            val lastStart = end - qLen
            var foundSubstring = false
            var pos = start + 1
            while (pos <= lastStart) {
                if (data[pos] == first && regionEquals(data, pos, query)) {
                    if (data[pos - 1] == ' '.code.toByte()) {
                        return 2
                    }
                    foundSubstring = true
                }
                pos++
            }
            return if (allowSubstring && foundSubstring) 3 else RANK_NONE
        }

        private fun regionEquals(data: ByteArray, offset: Int, query: ByteArray): Boolean {
            for (k in query.indices) {
                if (data[offset + k] != query[k]) return false
            }
            return true
        }
    }
}
