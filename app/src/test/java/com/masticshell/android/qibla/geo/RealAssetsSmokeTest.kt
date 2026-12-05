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

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Smoke test against the actual generated binary assets bundled in `app/src/main/assets/`. */
class RealAssetsSmokeTest {

    private fun assetFile(name: String): File {
        val direct = File("src/main/assets/$name")
        if (direct.isFile) return direct
        return File("app/src/main/assets/$name")
    }

    @Test
    fun bundledCitiesAndWorldMapLoadSearchAndReverseGeocode() {
        val core = assetFile("cities_core.bin.gz").inputStream().use(CityDatabase::loadCore)
        val aliases = assetFile("cities_aliases.bin.gz").inputStream().use(CityDatabase::loadAliases)
        val map = assetFile("world_map_50m.bin.gz").inputStream().use(WorldMapDatabase::load)

        assertTrue("Expected > 200k cities, got ${core.cityCount}", core.cityCount > 200_000)
        assertTrue("Expected > 1000 rings, got ${map.ringCount}", map.ringCount > 1_000)

        // Multilingual alias searches
        val london = core.search("Londres", aliases, limit = 5).firstOrNull()
        assertNotNull(london)
        assertEquals("London", london!!.name)
        assertEquals("GB", london.countryCode)

        val karachi = core.search("کراچی", aliases, limit = 5).firstOrNull()
        assertNotNull(karachi)
        assertEquals("Karachi", karachi!!.name)
        assertEquals("PK", karachi.countryCode)

        val delhi = core.search("दिल्ली", aliases, limit = 10)
        assertTrue("Expected Delhi/New Delhi for Hindi query दिल्ली, got $delhi", delhi.any { it.countryCode == "IN" })

        val saintEtienne = core.search("saint etienne", aliases, limit = 5)
        assertTrue(saintEtienne.any { it.countryCode == "FR" })

        // Reverse geocode Lyon & mid-Pacific antipode
        val lyon = core.nearestCity(45.7640, 4.8357)
        assertNotNull(lyon)
        assertTrue("Expected Lyon or Lyon arrondissement, got ${lyon!!.cityName}", lyon.cityName.startsWith("Lyon"))
        assertEquals("FR", lyon.countryCode)
        assertTrue(lyon.distanceMeters < 3_000.0)

        val ocean = core.nearestCity(-45.0, -135.0)
        assertTrue(ocean == null || ocean.distanceMeters > 100_000.0)
    }
}
