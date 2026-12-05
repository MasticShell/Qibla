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
package com.masticshell.android.qibla.settings

import com.masticshell.android.qibla.data.LocationSource
import com.masticshell.android.qibla.data.SavedLocation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DataStoreLocationRepositoryTest {

    private fun createRepo() = DataStoreLocationRepository(InMemoryPreferencesDataStore())

    @Test
    fun initiallyReturnsNull() = runTest {
        assertNull(createRepo().getSavedLocation().first())
    }

    @Test
    fun roundTripsFullSavedLocationAndClearsAtomically() = runTest {
        val repo = createRepo()
        val loc =
            SavedLocation(
                latitude = 45.7640,
                longitude = 4.8357,
                cityName = "Lyon",
                countryCode = "FR",
                offsetKm = 8,
                source = LocationSource.GPS,
                accuracyMeters = 18.5f,
                isPreciseGps = true,
            )
        repo.setSavedLocation(loc)
        assertEquals(loc, repo.getSavedLocation().first())

        repo.clearSavedLocation()
        assertNull(repo.getSavedLocation().first())
    }

    @Test
    fun roundTripsOceanLocationWithNullableMetadata() = runTest {
        val repo = createRepo()
        val ocean =
            SavedLocation(
                latitude = -21.42,
                longitude = -140.17,
                cityName = null,
                countryCode = null,
                offsetKm = null,
                source = LocationSource.MAP,
                accuracyMeters = null,
                isPreciseGps = false,
            )
        repo.setSavedLocation(ocean)
        assertEquals(ocean, repo.getSavedLocation().first())
    }
}
