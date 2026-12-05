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

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class WorldMapDatabaseTest {

    private fun writeSVarInt(out: DataOutputStream, v: Int) {
        var u = (v shl 1) xor (v shr 31)
        while ((u and 0x7F.inv()) != 0) {
            out.writeByte((u and 0x7F) or 0x80)
            u = u ushr 7
        }
        out.writeByte(u)
    }

    @Test
    fun decodesDeltaEncodedRingsAndBoundingBoxes() {
        val raw = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(raw)).use { out ->
            out.writeBytes("QBLM")
            out.writeByte(1)
            out.writeInt(1)
            // Triangle: (1.0, 2.0), (4.5, 2.5), (1.0, 5.0)
            out.writeInt(1000)
            out.writeInt(2000)
            out.writeInt(4500)
            out.writeInt(5000)
            out.writeInt(3)
            out.writeInt(1000)
            out.writeInt(2000)
            writeSVarInt(out, 3500)
            writeSVarInt(out, 500)
            writeSVarInt(out, -3500)
            writeSVarInt(out, 2500)
        }

        val map = WorldMapDatabase.load(ByteArrayInputStream(raw.toByteArray()))
        assertEquals(1, map.ringCount)
        val ring = map.rings[0]
        assertEquals(1.0f, ring.minLon, 0.001f)
        assertEquals(5.0f, ring.maxLat, 0.001f)
        assertEquals(6, ring.lonLatPairs.size)
        assertEquals(4.5f, ring.lonLatPairs[2], 0.001f)
        assertEquals(2.5f, ring.lonLatPairs[3], 0.001f)
    }
}
