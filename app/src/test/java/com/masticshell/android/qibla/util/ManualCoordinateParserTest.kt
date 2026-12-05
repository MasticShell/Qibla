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
package com.masticshell.android.qibla.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManualCoordinateParserTest {

    @Test
    fun parsesValidDotAndCommaDecimals() {
        assertEquals(48.8566 to 2.3522, ManualCoordinateParser.parse("48.8566", "2.3522"))
        assertEquals(-33.8688 to 151.2093, ManualCoordinateParser.parse(" -33,8688 ", " 151,2093 "))
        assertEquals(90.0 to -180.0, ManualCoordinateParser.parse("90", "-180"))
    }

    @Test
    fun rejectsOutOfRangeAndInvalidInputs() {
        assertNull(ManualCoordinateParser.parse("90.1", "0"))
        assertNull(ManualCoordinateParser.parse("-91", "0"))
        assertNull(ManualCoordinateParser.parse("0", "180.1"))
        assertNull(ManualCoordinateParser.parse("0", "-181"))
        assertNull(ManualCoordinateParser.parse("NaN", "0"))
        assertNull(ManualCoordinateParser.parse("abc", "2.3"))
        assertNull(ManualCoordinateParser.parse("", "2.3"))
    }

    @Test
    fun splitsCombinedPastedCoordinates() {
        assertEquals("48.8566" to "2.3522", ManualCoordinateParser.splitCombined("48.8566, 2.3522"))
        assertEquals("21.4225" to "39.8262", ManualCoordinateParser.splitCombined("21.4225; 39.8262"))
        assertEquals("48,8566" to "2,3522", ManualCoordinateParser.splitCombined("48,8566; 2,3522"))
        assertNull(ManualCoordinateParser.splitCombined("48,8566"))
    }
}
