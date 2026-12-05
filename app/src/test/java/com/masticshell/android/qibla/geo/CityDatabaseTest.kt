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
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CityDatabaseTest {

    private data class FixtureCity(
        val name: String,
        val lat: Double,
        val lon: Double,
        val cc: String,
        val admin1: String?,
        val pop: Int,
        val aliases: List<String>,
    )

    private fun buildFixtures(cities: List<FixtureCity>): Pair<ByteArray, ByteArray> {
        val countries = cities.map { it.cc }.distinct()
        val admins = cities.mapNotNull { it.admin1 }.distinct()

        val coreRaw = ByteArrayOutputStream()
        val aliasRaw = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(coreRaw)).use { core ->
            DataOutputStream(GZIPOutputStream(aliasRaw)).use { alias ->
                core.writeBytes("QBLC")
                core.writeByte(1)
                core.writeInt(cities.size)
                core.writeShort(countries.size)
                for (cc in countries) {
                    core.writeByte(cc[0].code)
                    core.writeByte(cc[1].code)
                }
                core.writeShort(admins.size)
                for (a in admins) {
                    val ab = a.toByteArray(StandardCharsets.UTF_8)
                    core.writeByte(ab.size)
                    core.write(ab)
                }

                alias.writeBytes("QBLA")
                alias.writeByte(1)
                alias.writeInt(cities.size)

                for (c in cities) {
                    val latE4 = Math.round(c.lat * 10_000.0).toInt()
                    val lonE4 = Math.round(c.lon * 10_000.0).toInt()
                    core.writeByte((latE4 shr 16) and 0xFF)
                    core.writeByte((latE4 shr 8) and 0xFF)
                    core.writeByte(latE4 and 0xFF)
                    core.writeByte((lonE4 shr 16) and 0xFF)
                    core.writeByte((lonE4 shr 8) and 0xFF)
                    core.writeByte(lonE4 and 0xFF)
                    core.writeShort(countries.indexOf(c.cc))
                    core.writeShort(c.admin1?.let { admins.indexOf(it) } ?: 0xFFFF)
                    core.writeInt(c.pop)
                    val nb = c.name.toByteArray(StandardCharsets.UTF_8)
                    core.writeByte(nb.size)
                    core.write(nb)

                    val ab =
                        if (c.aliases.isEmpty()) {
                            ByteArray(0)
                        } else {
                            c.aliases.joinToString("\u0000").toByteArray(StandardCharsets.UTF_8)
                        }
                    var u = ab.size
                    while ((u and 0x7F.inv()) != 0) {
                        alias.writeByte((u and 0x7F) or 0x80)
                        u = u ushr 7
                    }
                    alias.writeByte(u)
                    alias.write(ab)
                }
            }
        }
        return coreRaw.toByteArray() to aliasRaw.toByteArray()
    }

    @Test
    fun searchRanksExactThenPrefixThenWordStartThenSubstring() {
        val (coreBytes, aliasBytes) =
            buildFixtures(
                listOf(
                    FixtureCity("Saint-Denis", 48.9362, 2.3574, "FR", "Île-de-France", 113_000, emptyList()),
                    FixtureCity("Denisville", 45.0, 2.0, "FR", "Auvergne", 80_000, emptyList()),
                    FixtureCity("Xdenisburg", 46.0, 3.0, "DE", "Bayern", 200_000, emptyList()),
                    FixtureCity("Denis", 44.0, 1.0, "FR", null, 5_000, emptyList()),
                ),
            )
        val db = CityDatabase.loadCore(ByteArrayInputStream(coreBytes))
        val aliases = CityDatabase.loadAliases(ByteArrayInputStream(aliasBytes))

        val results = db.search("denis", aliases, limit = 10)
        assertEquals(listOf("Denis", "Denisville", "Saint-Denis", "Xdenisburg"), results.map { it.name })
    }

    @Test
    fun searchMatchesMultilingualAliasesAndReturnsOfficialName() {
        val (coreBytes, aliasBytes) =
            buildFixtures(
                listOf(
                    FixtureCity("London", 51.5074, -0.1278, "GB", "England", 8_900_000, listOf("londres", "لندن")),
                    FixtureCity("Karachi", 24.8607, 67.0011, "PK", "Sindh", 14_900_000, listOf("كراچي")),
                ),
            )
        val db = CityDatabase.loadCore(ByteArrayInputStream(coreBytes))
        val aliases = CityDatabase.loadAliases(ByteArrayInputStream(aliasBytes))

        assertEquals("London", db.search("Londres", aliases).first().name)
        assertEquals("London", db.search("لندن", aliases).first().name)
        assertEquals("Karachi", db.search("کراچی", aliases).first().name)
    }

    @Test
    fun nearestCityAndBoundsQueriesWorkViaSpatialGrid() {
        val (coreBytes, _) =
            buildFixtures(
                listOf(
                    FixtureCity("Paris", 48.8566, 2.3522, "FR", "Île-de-France", 2_100_000, emptyList()),
                    FixtureCity("Lyon", 45.7640, 4.8357, "FR", "Auvergne-Rhône-Alpes", 520_000, emptyList()),
                ),
            )
        val db = CityDatabase.loadCore(ByteArrayInputStream(coreBytes))

        val nearLyon = db.nearestCity(45.77, 4.84)
        assertNotNull(nearLyon)
        assertEquals("Lyon", nearLyon!!.cityName)
        assertEquals("FR", nearLyon.countryCode)
        assertTrue(nearLyon.distanceMeters < 2_000.0)

        val inNorth = db.citiesInBounds(minLon = 0.0, minLat = 47.0, maxLon = 5.0, maxLat = 50.0, maxCount = 10)
        assertEquals(listOf("Paris"), inNorth.map { it.name })
    }
}
