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

import com.masticshell.android.qibla.data.WorldMapRing
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

private const val MAP_FORMAT_VERSION = 1

/** Decodes `world_map_50m.bin.gz` (`QBLM` v1) containing Natural Earth 1:50m country/island exterior polygon rings. */
class WorldMapDatabase
private constructor(
    val rings: Array<WorldMapRing>,
) {
    val ringCount: Int
        get() = rings.size

    companion object {
        fun load(input: InputStream): WorldMapDatabase {
            DataInputStream(BufferedInputStream(GZIPInputStream(input, 1 shl 16), 1 shl 16)).use { dis ->
                val magic = ByteArray(4)
                dis.readFully(magic)
                require(String(magic, StandardCharsets.US_ASCII) == "QBLM") { "Invalid world_map_50m magic" }
                val version = dis.readUnsignedByte()
                require(version == MAP_FORMAT_VERSION) { "Unsupported world_map_50m version: $version" }

                val ringCount = dis.readInt()
                val rings =
                    Array(ringCount) {
                        val minLon = dis.readInt() / 1_000f
                        val minLat = dis.readInt() / 1_000f
                        val maxLon = dis.readInt() / 1_000f
                        val maxLat = dis.readInt() / 1_000f
                        val vCount = dis.readInt()
                        val pairs = FloatArray(vCount * 2)
                        var prevLon = dis.readInt()
                        var prevLat = dis.readInt()
                        pairs[0] = prevLon / 1_000f
                        pairs[1] = prevLat / 1_000f
                        var k = 2
                        for (v in 1 until vCount) {
                            prevLon += readSVarInt(dis)
                            prevLat += readSVarInt(dis)
                            pairs[k++] = prevLon / 1_000f
                            pairs[k++] = prevLat / 1_000f
                        }
                        WorldMapRing(minLon, minLat, maxLon, maxLat, pairs)
                    }
                return WorldMapDatabase(rings)
            }
        }

        private fun readSVarInt(dis: DataInputStream): Int {
            var u = 0
            var shift = 0
            while (true) {
                val b = dis.readUnsignedByte()
                u = u or ((b and 0x7F) shl shift)
                if ((b and 0x80) == 0) break
                shift += 7
                require(shift <= 32) { "Malformed signed varint" }
            }
            return (u ushr 1) xor -(u and 1)
        }
    }
}
