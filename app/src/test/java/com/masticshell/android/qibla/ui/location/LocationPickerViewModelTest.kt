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

import com.masticshell.android.qibla.data.CitySearchResult
import com.masticshell.android.qibla.data.MapCityMarker
import com.masticshell.android.qibla.data.ReverseGeocodeResult
import com.masticshell.android.qibla.geo.GeoRepository
import com.masticshell.android.qibla.geo.WorldMapDatabase
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocationPickerViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher(TestCoroutineScheduler())
    private lateinit var geo: StubGeoRepository
    private lateinit var viewModel: LocationPickerViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        geo = StubGeoRepository()
        viewModel = LocationPickerViewModel(geo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun searchIsDebouncedAndClearsOnBlankQuery() =
        runTest(testDispatcher) {
            val paris = CitySearchResult("Paris", "Île-de-France", "FR", 48.8566, 2.3522, 2_100_000)
            geo.results = listOf(paris)

            viewModel.onQueryChange("Par")
            advanceTimeBy(100.milliseconds)
            assertTrue(viewModel.searchResults.value.isEmpty())

            advanceTimeBy(100.milliseconds)
            assertEquals(listOf(paris), viewModel.searchResults.value)

            viewModel.onQueryChange("")
            assertTrue(viewModel.searchResults.value.isEmpty())
        }

    @Test
    fun manualLatAcceptsPastedCombinedPairAndValidatesRange() {
        viewModel.onManualLatChange("48.8566, 2.3522")
        assertEquals("48.8566", viewModel.manualLat.value)
        assertEquals("2.3522", viewModel.manualLon.value)
        assertEquals(48.8566 to 2.3522, viewModel.parseAndValidateManual())
        assertFalse(viewModel.manualError.value)

        viewModel.onManualLatChange("95.0")
        assertNull(viewModel.parseAndValidateManual())
        assertTrue(viewModel.manualError.value)
    }

    @Test
    fun tappingMapComputesQiblaAndReverseGeocodes() =
        runTest(testDispatcher) {
            geo.reverse = ReverseGeocodeResult("Lyon", "FR", 5)
            viewModel.onMapPointTapped(45.7640, 4.8357)
            advanceUntilIdle()

            val preview = viewModel.mapSelection.value
            assertNotNull(preview)
            assertEquals("Lyon", preview!!.geocode.cityName)
            assertEquals(5, preview.geocode.offsetKm)
            assertEquals(118.4f, preview.qiblaInfo.trueAzimuth.degrees, 0.5f)
        }

    @Test
    fun resetSessionClearsStateAndReleasesSearchCache() =
        runTest(testDispatcher) {
            viewModel.onQueryChange("Lyon")
            viewModel.onManualLatChange("45.0")
            viewModel.resetSession()

            assertEquals("", viewModel.query.value)
            assertEquals("", viewModel.manualLat.value)
            assertEquals(1, geo.cacheCleared)
        }
}

private class StubGeoRepository : GeoRepository {
    var results: List<CitySearchResult> = emptyList()
    var reverse = ReverseGeocodeResult(null, null, null)
    var cacheCleared = 0

    override suspend fun searchCities(query: String, limit: Int): List<CitySearchResult> = results

    override suspend fun reverseGeocode(latitude: Double, longitude: Double): ReverseGeocodeResult = reverse

    override suspend fun getWorldMap(): WorldMapDatabase = error("unused")

    override suspend fun getCitiesInBounds(
        minLon: Double,
        minLat: Double,
        maxLon: Double,
        maxLat: Double,
        maxCount: Int,
    ): List<MapCityMarker> = emptyList()

    override fun clearSearchCache() {
        cacheCleared++
    }
}
