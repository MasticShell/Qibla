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

import com.masticshell.android.qibla.data.AppNightMode
import com.masticshell.android.qibla.data.CitySearchResult
import com.masticshell.android.qibla.data.CompassReading
import com.masticshell.android.qibla.data.CompassRegime
import com.masticshell.android.qibla.data.GpsCheckState
import com.masticshell.android.qibla.data.LocationSource
import com.masticshell.android.qibla.data.MapCityMarker
import com.masticshell.android.qibla.data.ReverseGeocodeResult
import com.masticshell.android.qibla.data.SavedLocation
import com.masticshell.android.qibla.data.SensorAccuracy
import com.masticshell.android.qibla.geo.GeoRepository
import com.masticshell.android.qibla.geo.WorldMapDatabase
import com.masticshell.android.qibla.settings.LocationRepository
import com.masticshell.android.qibla.settings.SettingsRepository
import com.masticshell.android.qibla.util.rotationMatrix
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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

private val DEBOUNCE = 1.seconds
private val SENSOR_ACCURACY_DEBOUNCE = 1.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class CompassViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher(TestCoroutineScheduler())

    private lateinit var fakeSettings: FakeSettingsRepository
    private lateinit var fakeLocations: FakeLocationRepository
    private lateinit var fakeGeo: FakeGeoRepository
    private var fakeClock: Long = 1_796_000_000_000L
    private var lastDeclinationTimestamp: Long = -1L
    private var stubDeclination: Float = 0f
    private lateinit var viewModel: CompassViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeSettings = FakeSettingsRepository()
        fakeLocations = FakeLocationRepository()
        fakeGeo = FakeGeoRepository()
        lastDeclinationTimestamp = -1L
        stubDeclination = 0f
        viewModel = createViewModel()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        settings: FakeSettingsRepository = fakeSettings,
        locations: FakeLocationRepository = fakeLocations,
        geo: FakeGeoRepository = fakeGeo,
    ): CompassViewModel =
        CompassViewModel(
            settingsRepository = settings,
            locationRepository = locations,
            geoRepository = geo,
            declinationProvider = { _, _, ts ->
                lastDeclinationTimestamp = ts
                stubDeclination
            },
            expectedFieldProvider = { _, _, _ -> 48.0f },
            clockMillis = { fakeClock },
        )

    @Test
    fun initialStateHasNoLocationNoQiblaAndTrueNorthEnabled() {
        assertEquals(CompassReading.INITIAL, viewModel.getCompassReadingFlow().value)
        assertEquals(SensorAccuracy.UNKNOWN, viewModel.getSensorAccuracyFlow().value)
        assertNull(viewModel.getSavedLocationFlow().value)
        assertNull(viewModel.getQiblaReadingFlow().value)
        assertTrue(viewModel.getLocationLoadedFlow().value)
        assertTrue(viewModel.getTrueNorthFlow().value)
        assertEquals(GpsCheckState.Idle, viewModel.getGpsCheckStateFlow().value)
    }

    @Test
    fun initialGpsRequestConsumedOnlyOnce() {
        assertTrue(viewModel.consumeInitialGpsRequest())
        assertFalse(viewModel.consumeInitialGpsRequest())
    }

    @Test
    fun selectingCityPersistsImmediatelyAndComputesQiblaWithLiveDeclinationClock() =
        runTest(testDispatcher) {
            stubDeclination = -13f // New York magnetic declination
            viewModel.selectCity(CitySearchResult("New York", "New York", "US", 40.7128, -74.0060, 8_800_000))
            // Point raw magnetic heading at 71.5° -> true heading = 71.5 - 13 = 58.5° (aligned with NYC Qibla!)
            viewModel.setDeviceRotation(rotationMatrix(yawDegrees = 71.5f))
            advanceUntilIdle()

            assertEquals(fakeClock, lastDeclinationTimestamp)
            val saved = viewModel.getSavedLocationFlow().value
            assertEquals("New York", saved?.cityName)
            assertEquals(LocationSource.CITY, saved?.source)
            assertEquals(saved, fakeLocations.current)

            val qiblaTrue = viewModel.getQiblaReadingFlow().value!!
            assertEquals(58.48f, qiblaTrue.trueAzimuth.degrees, 0.3f)
            assertEquals(58.48f, qiblaTrue.dialAzimuth.degrees, 0.3f)
            assertTrue(qiblaTrue.isAligned)

            // Switching True North OFF keeps Kaaba compensated (58.48 - (-13) = 71.48°) and STILL aligned!
            viewModel.setTrueNorth(false)
            advanceUntilIdle()
            val qiblaMag = viewModel.getQiblaReadingFlow().value!!
            assertEquals(58.48f, qiblaMag.trueAzimuth.degrees, 0.3f)
            assertEquals(71.48f, qiblaMag.dialAzimuth.degrees, 0.3f)
            assertTrue(qiblaMag.isAligned)
        }

    @Test
    fun silentGpsFixNeverOverwritesSavedCityAndFlagsDiscordantAt10Km() =
        runTest(testDispatcher) {
            viewModel.selectCity(CitySearchResult("Lyon", "Auvergne-Rhône-Alpes", "FR", 45.7640, 4.8357, 520_000))
            advanceUntilIdle()

            // Paris is ~392 km away
            viewModel.onSilentGpsFix(48.8566, 2.3522, accuracyMeters = 15f, fineGranted = true)
            assertEquals("Lyon", viewModel.getSavedLocationFlow().value?.cityName)
            assertTrue(viewModel.getGpsCheckStateFlow().value is GpsCheckState.Discordant)

            // Tapping refresh applies cached discordant fix while fresh (< 60 s)
            fakeGeo.nextReverse = ReverseGeocodeResult("Paris", "FR", null)
            assertTrue(viewModel.applyCachedDiscordantFixIfFresh())
            advanceUntilIdle()
            assertEquals("Paris", viewModel.getSavedLocationFlow().value?.cityName)
            assertEquals(GpsCheckState.Matching, viewModel.getGpsCheckStateFlow().value)
        }

    @Test
    fun staleCachedDiscordantFixReturnsFalseSoCallerRequestsFreshGps() =
        runTest(testDispatcher) {
            viewModel.selectCity(CitySearchResult("Lyon", null, "FR", 45.7640, 4.8357, 520_000))
            viewModel.onSilentGpsFix(48.8566, 2.3522, accuracyMeters = 15f, fineGranted = true)
            fakeClock += 61_000L
            assertFalse(viewModel.applyCachedDiscordantFixIfFresh())
        }

    @Test
    fun nearMeccaWarningShownWhenUnder50KmWithoutPreciseGps() =
        runTest(testDispatcher) {
            // ~28 km west of Kaaba with coarse GPS (accuracy 1500 m)
            viewModel.applyGpsFix(21.48, 39.55, accuracyMeters = 1_500f, fineGranted = true)
            advanceUntilIdle()
            assertFalse(viewModel.getSavedLocationFlow().value!!.isPreciseGps)
            assertTrue(viewModel.getQiblaReadingFlow().value!!.isNearMeccaWithoutPreciseGps)

            // Upgraded to precise GPS (accuracy 12 m)
            viewModel.applyGpsFix(21.48, 39.55, accuracyMeters = 12f, fineGranted = true)
            advanceUntilIdle()
            assertTrue(viewModel.getSavedLocationFlow().value!!.isPreciseGps)
            assertFalse(viewModel.getQiblaReadingFlow().value!!.isNearMeccaWithoutPreciseGps)
        }

    @Test
    fun clearSavedLocationHidesQiblaAndResetsCheckState() =
        runTest(testDispatcher) {
            viewModel.selectCity(CitySearchResult("Paris", null, "FR", 48.8566, 2.3522, 2_100_000))
            advanceUntilIdle()
            assertNotNull(viewModel.getQiblaReadingFlow().value)

            viewModel.clearSavedLocation()
            advanceUntilIdle()
            assertNull(viewModel.getSavedLocationFlow().value)
            assertNull(viewModel.getQiblaReadingFlow().value)
            assertNull(fakeLocations.current)
            assertEquals(GpsCheckState.Idle, viewModel.getGpsCheckStateFlow().value)
        }

    @Test
    fun expectedMagneticFieldFollowsSavedLocationRegardlessOfTrueNorth() =
        runTest(testDispatcher) {
            assertNull(viewModel.getExpectedMagneticFieldStrengthFlow().value)
            viewModel.selectCity(CitySearchResult("Berlin", null, "DE", 52.52, 13.405, 3_600_000))
            advanceUntilIdle()
            assertEquals(48.0f, viewModel.getExpectedMagneticFieldStrengthFlow().value!!, 0.01f)

            viewModel.setTrueNorth(false)
            advanceUntilIdle()
            assertEquals(48.0f, viewModel.getExpectedMagneticFieldStrengthFlow().value!!, 0.01f)
        }

    @Test
    fun sensorAccuracyDebouncedAndAutoShowsDialogOncePerDrop() =
        runTest(testDispatcher) {
            viewModel.setSensorAccuracy(SensorAccuracy.LOW)
            advanceTimeBy(SENSOR_ACCURACY_DEBOUNCE - 1.milliseconds)
            viewModel.setSensorAccuracy(SensorAccuracy.HIGH)
            advanceTimeBy(SENSOR_ACCURACY_DEBOUNCE + 1.milliseconds)
            assertFalse(viewModel.getShouldAutoShowSensorStatusDialogFlow().value)

            viewModel.setSensorAccuracy(SensorAccuracy.MEDIUM)
            advanceTimeBy(SENSOR_ACCURACY_DEBOUNCE + 1.milliseconds)
            assertTrue(viewModel.getShouldAutoShowSensorStatusDialogFlow().value)
            viewModel.onSensorStatusDialogAutoShown()
            assertFalse(viewModel.getShouldAutoShowSensorStatusDialogFlow().value)
        }

    @Test
    fun sightingModeSettingControlsUprightRegime() =
        runTest(testDispatcher) {
            viewModel.setDeviceRotation(rotationMatrix(pitchDegrees = 90f))
            advanceUntilIdle()
            assertEquals(CompassRegime.SIGHTING, viewModel.getCompassReadingFlow().value.regime)

            viewModel.setSightingMode(false)
            advanceUntilIdle()
            assertEquals(CompassRegime.ROSE, viewModel.getCompassReadingFlow().value.regime)
        }

    @Test
    fun settingsPersistAfterDebounce() =
        runTest(testDispatcher) {
            viewModel.setTrueNorth(false)
            viewModel.setHapticFeedback(false)
            advanceTimeBy(DEBOUNCE + 1.milliseconds)
            assertFalse(fakeSettings.trueNorthValue)
            assertFalse(fakeSettings.hapticFeedbackValue)
        }

    @Test
    fun magneticFieldStrengthIsSmoothed() =
        runTest(testDispatcher) {
            viewModel.setMagneticField(floatArrayOf(30f, 40f, 0f))
            advanceUntilIdle()
            assertEquals(50f, viewModel.getMagneticFieldStrengthFlow().value!!, 0.001f)

            viewModel.setMagneticField(floatArrayOf(0f, 0f, 90f))
            advanceUntilIdle()
            val v = viewModel.getMagneticFieldStrengthFlow().value!!
            assertTrue(v > 50f && v < 90f)
        }
}

private class FakeLocationRepository(initial: SavedLocation? = null) : LocationRepository {
    private val flow = MutableStateFlow(initial)
    val current: SavedLocation?
        get() = flow.value

    override fun getSavedLocation(): Flow<SavedLocation?> = flow

    override suspend fun setSavedLocation(location: SavedLocation) {
        flow.value = location
    }

    override suspend fun clearSavedLocation() {
        flow.value = null
    }
}

private class FakeGeoRepository : GeoRepository {
    var nextReverse = ReverseGeocodeResult("TestCity", "FR", null)
    var searchCacheClearedCount = 0

    override suspend fun searchCities(query: String, limit: Int): List<CitySearchResult> = emptyList()

    override suspend fun reverseGeocode(latitude: Double, longitude: Double): ReverseGeocodeResult = nextReverse

    override suspend fun getWorldMap(): WorldMapDatabase = error("unused in unit test")

    override suspend fun getCitiesInBounds(
        minLon: Double,
        minLat: Double,
        maxLon: Double,
        maxLat: Double,
        maxCount: Int,
    ): List<MapCityMarker> = emptyList()

    override fun clearSearchCache() {
        searchCacheClearedCount++
    }
}

private class FakeSettingsRepository : SettingsRepository {
    private val trueNorthFlow = MutableStateFlow(true)
    private val hapticFeedbackFlow = MutableStateFlow(true)
    private val screenOrientationLockedFlow = MutableStateFlow(false)
    private val sightingModeFlow = MutableStateFlow(true)
    private val autoShowSensorStatusDialogEnabledFlow = MutableStateFlow(true)
    private val showMagneticFieldStrengthFlow = MutableStateFlow(false)
    private val accessLocationPermissionRequestedFlow = MutableStateFlow(false)

    val trueNorthValue
        get() = trueNorthFlow.value

    val hapticFeedbackValue
        get() = hapticFeedbackFlow.value

    override fun getTrueNorth(): Flow<Boolean> = trueNorthFlow

    override suspend fun setTrueNorth(trueNorth: Boolean) {
        trueNorthFlow.value = trueNorth
    }

    override fun getHapticFeedback(): Flow<Boolean> = hapticFeedbackFlow

    override suspend fun setHapticFeedback(hapticFeedback: Boolean) {
        hapticFeedbackFlow.value = hapticFeedback
    }

    override fun getScreenOrientationLocked(): Flow<Boolean> = screenOrientationLockedFlow

    override suspend fun setScreenOrientationLocked(screenOrientationLocked: Boolean) {
        screenOrientationLockedFlow.value = screenOrientationLocked
    }

    override fun getSightingMode(): Flow<Boolean> = sightingModeFlow

    override suspend fun setSightingMode(sightingMode: Boolean) {
        sightingModeFlow.value = sightingMode
    }

    override fun getAutoShowSensorStatusDialogEnabled(): Flow<Boolean> = autoShowSensorStatusDialogEnabledFlow

    override suspend fun setAutoShowSensorStatusDialogEnabled(autoShowSensorStatusDialogEnabled: Boolean) {
        autoShowSensorStatusDialogEnabledFlow.value = autoShowSensorStatusDialogEnabled
    }

    override fun getShowMagneticFieldStrength(): Flow<Boolean> = showMagneticFieldStrengthFlow

    override suspend fun setShowMagneticFieldStrength(showMagneticFieldStrength: Boolean) {
        showMagneticFieldStrengthFlow.value = showMagneticFieldStrength
    }

    override fun getNightMode(): Flow<AppNightMode> = MutableStateFlow(AppNightMode.FOLLOW_SYSTEM)

    override suspend fun setNightMode(nightMode: AppNightMode) = Unit

    override fun getAccessLocationPermissionRequested(): Flow<Boolean> = accessLocationPermissionRequestedFlow

    override suspend fun setAccessLocationPermissionRequested(accessLocationPermissionRequested: Boolean) {
        accessLocationPermissionRequestedFlow.value = accessLocationPermissionRequested
    }
}
