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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masticshell.android.qibla.data.Azimuth
import com.masticshell.android.qibla.data.CitySearchResult
import com.masticshell.android.qibla.data.CompassReading
import com.masticshell.android.qibla.data.CompassRegime
import com.masticshell.android.qibla.data.GpsCandidateFix
import com.masticshell.android.qibla.data.GpsCheckState
import com.masticshell.android.qibla.data.LocationSource
import com.masticshell.android.qibla.data.QiblaInfo
import com.masticshell.android.qibla.data.QiblaReading
import com.masticshell.android.qibla.data.SavedLocation
import com.masticshell.android.qibla.data.SensorAccuracy
import com.masticshell.android.qibla.geo.GeoRepository
import com.masticshell.android.qibla.settings.LocationRepository
import com.masticshell.android.qibla.settings.SettingsRepository
import com.masticshell.android.qibla.util.CompassReadingCalculator
import com.masticshell.android.qibla.util.DriftEvaluation
import com.masticshell.android.qibla.util.GpsDriftDetector
import com.masticshell.android.qibla.util.MagneticFieldStrengthFilter
import com.masticshell.android.qibla.util.MathUtils
import com.masticshell.android.qibla.util.QiblaCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val SETTINGS_DEBOUNCE = 1.seconds
private val SENSOR_ACCURACY_DEBOUNCE = 1.seconds
private const val CACHED_DISCORDANT_MAX_AGE_MILLIS = 60_000L

interface ICompassViewModel {
    fun getCompassReadingFlow(): StateFlow<CompassReading>

    fun setDeviceRotation(rotationMatrix: FloatArray)

    fun getSensorAccuracyFlow(): StateFlow<SensorAccuracy>

    fun setSensorAccuracy(sensorAccuracy: SensorAccuracy)

    fun getShouldAutoShowSensorStatusDialogFlow(): StateFlow<Boolean>

    fun onSensorStatusDialogAutoShown()

    fun getTrueNorthFlow(): StateFlow<Boolean>

    fun setTrueNorth(trueNorth: Boolean)

    fun getHapticFeedbackFlow(): StateFlow<Boolean>

    fun setHapticFeedback(hapticFeedback: Boolean)

    fun getScreenOrientationLocked(): StateFlow<Boolean>

    fun setScreenOrientationLocked(screenOrientationLocked: Boolean)

    fun getSightingModeFlow(): StateFlow<Boolean>

    fun setSightingMode(sightingMode: Boolean)

    fun getAutoShowSensorStatusDialogEnabledFlow(): StateFlow<Boolean>

    fun setAutoShowSensorStatusDialogEnabled(autoShowSensorStatusDialogEnabled: Boolean)

    fun getShowMagneticFieldStrengthFlow(): StateFlow<Boolean>

    fun setShowMagneticFieldStrength(showMagneticFieldStrength: Boolean)

    fun setMagneticField(magneticField: FloatArray)

    fun getMagneticFieldStrengthFlow(): StateFlow<Float?>

    fun getExpectedMagneticFieldStrengthFlow(): StateFlow<Float?>

    fun getSavedLocationFlow(): StateFlow<SavedLocation?>

    fun getLocationLoadedFlow(): StateFlow<Boolean>

    fun getQiblaReadingFlow(): StateFlow<QiblaReading?>

    fun getGpsCheckStateFlow(): StateFlow<GpsCheckState>

    fun getGpsRefreshInProgressFlow(): StateFlow<Boolean>

    fun selectCity(city: CitySearchResult)

    fun selectMapPoint(latitude: Double, longitude: Double)

    fun selectManualCoordinates(latitude: Double, longitude: Double)

    fun clearSavedLocation()
}

@HiltViewModel
@OptIn(FlowPreview::class)
class CompassViewModel
internal constructor(
    private val settingsRepository: SettingsRepository,
    private val locationRepository: LocationRepository,
    private val geoRepository: GeoRepository,
    private val declinationProvider: (Double, Double, Long) -> Float,
    private val expectedFieldProvider: (Double, Double, Long) -> Float,
    private val clockMillis: () -> Long,
) : ViewModel(), ICompassViewModel {

    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        locationRepository: LocationRepository,
        geoRepository: GeoRepository,
    ) : this(
        settingsRepository = settingsRepository,
        locationRepository = locationRepository,
        geoRepository = geoRepository,
        declinationProvider = { lat, lon, now -> MathUtils.getMagneticDeclination(lat, lon, 0.0, now) },
        expectedFieldProvider = { lat, lon, now -> MathUtils.getExpectedMagneticFieldStrength(lat, lon, 0.0, now) },
        clockMillis = System::currentTimeMillis,
    )

    private val deviceRotationFlow = MutableStateFlow<FloatArray?>(null)

    private val rawSensorAccuracyFlow = MutableStateFlow(SensorAccuracy.UNKNOWN)

    private val sensorAccuracyFlow: StateFlow<SensorAccuracy> =
        rawSensorAccuracyFlow
            .debounce(SENSOR_ACCURACY_DEBOUNCE)
            .stateIn(viewModelScope, SharingStarted.Eagerly, SensorAccuracy.UNKNOWN)

    private val shouldAutoShowSensorStatusDialogFlow = MutableStateFlow(false)
    private var sensorStatusDialogShownForCurrentAccuracyDrop = false

    private val trueNorthFlow = MutableStateFlow(true)
    private var initialGpsRequestDue = true

    private val hapticFeedbackFlow = MutableStateFlow(true)
    private val screenOrientationLockedFlow = MutableStateFlow(false)
    private val sightingModeFlow = MutableStateFlow(true)
    private val autoShowSensorStatusDialogEnabledFlow = MutableStateFlow(true)
    private val showMagneticFieldStrengthFlow = MutableStateFlow(false)

    private val savedLocationFlow = MutableStateFlow<SavedLocation?>(null)
    private val locationLoadedFlow = MutableStateFlow(false)
    private val gpsCheckStateFlow = MutableStateFlow<GpsCheckState>(GpsCheckState.Idle)
    private val gpsRefreshInProgressFlow = MutableStateFlow(false)
    private var locationWriteJob: Job? = null
    private var locationWriteSeq = 0

    // Declination/Qibla are derived once per location (or true-north) change, not per sensor event.
    private val locationDerivedFlow: StateFlow<LocationDerived?> =
        savedLocationFlow
            .map { loc ->
                loc?.let {
                    LocationDerived(
                        info = QiblaCalculator.calculate(it.latitude, it.longitude),
                        declination = declinationProvider(it.latitude, it.longitude, clockMillis()),
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val compassReadingFlow: StateFlow<CompassReading> =
        combine(deviceRotationFlow, trueNorthFlow, locationDerivedFlow, sightingModeFlow, ::RotationInput)
            .scan(CompassReading.INITIAL) { previous, input ->
                val rotationMatrix = input.rotationMatrix ?: return@scan previous
                val declination = if (input.trueNorth) input.location?.declination ?: 0f else 0f
                CompassReadingCalculator.next(previous, rotationMatrix, declination, input.sightingModeEnabled)
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, CompassReading.INITIAL)

    private val qiblaReadingFlow: StateFlow<QiblaReading?> =
        combine(compassReadingFlow, savedLocationFlow, locationDerivedFlow, trueNorthFlow) {
                reading,
                loc,
                derived,
                trueNorth ->
                if (loc == null || derived == null) return@combine null
                val info = derived.info
                val declination = derived.declination
                val dialAzimuth = QiblaCalculator.dialAzimuth(info.trueAzimuth, declination, trueNorth)
                val activeBearing =
                    if (reading.regime == CompassRegime.SIGHTING) reading.sightingBearing else reading.azimuth
                val delta =
                    if (info.isAtKaaba) {
                        0f
                    } else {
                        QiblaCalculator.signedDelta(activeBearing.degrees - dialAzimuth.degrees)
                    }
                val isAligned =
                    !info.isAtKaaba &&
                        reading.regime != CompassRegime.HINT &&
                        abs(delta) <= QiblaCalculator.ALIGNMENT_ENTER_DEGREES
                val isNearMeccaApprox =
                    !info.isAtKaaba &&
                        info.distanceMeters < QiblaCalculator.NEAR_MECCA_WARNING_METERS &&
                        !loc.isPreciseGps
                QiblaReading(
                    trueAzimuth = info.trueAzimuth,
                    dialAzimuth = dialAzimuth,
                    distanceMeters = info.distanceMeters,
                    isAtKaaba = info.isAtKaaba,
                    isNearMeccaWithoutPreciseGps = isNearMeccaApprox,
                    alignmentDeltaDegrees = delta,
                    isAligned = isAligned,
                )
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val magneticFieldFlow = MutableStateFlow<FloatArray?>(null)

    private val magneticFieldStrengthFlow: StateFlow<Float?> =
        magneticFieldFlow
            .filterNotNull()
            .scan(null as Float?) { previous, field ->
                MagneticFieldStrengthFilter.next(previous, field[0], field[1], field[2])
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val expectedMagneticFieldStrengthFlow: StateFlow<Float?> =
        savedLocationFlow
            .map { loc -> loc?.let { expectedFieldProvider(it.latitude, it.longitude, clockMillis()) } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { initFromSettings() }
        viewModelScope.launch { observeSavedLocation() }
        setupFlowsToSettings()
        observeSensorAccuracyForAutoShowDialog()
    }

    private suspend fun observeSavedLocation() {
        locationRepository.getSavedLocation().collect { persisted ->
            savedLocationFlow.value = persisted
            if (!locationLoadedFlow.value) {
                locationLoadedFlow.value = true
            }
        }
    }

    private fun observeSensorAccuracyForAutoShowDialog() {
        viewModelScope.launch {
            sensorAccuracyFlow.collect { accuracy ->
                if (accuracy == SensorAccuracy.HIGH) {
                    sensorStatusDialogShownForCurrentAccuracyDrop = false
                } else if (
                    accuracy.isWarning &&
                        !sensorStatusDialogShownForCurrentAccuracyDrop &&
                        autoShowSensorStatusDialogEnabledFlow.value
                ) {
                    sensorStatusDialogShownForCurrentAccuracyDrop = true
                    shouldAutoShowSensorStatusDialogFlow.value = true
                }
            }
        }
    }

    private suspend fun initFromSettings() {
        settingsRepository.getTrueNorth().firstOrNull()?.let { trueNorthFlow.value = it }
        settingsRepository.getHapticFeedback().firstOrNull()?.let { hapticFeedbackFlow.value = it }
        settingsRepository.getScreenOrientationLocked().firstOrNull()?.let { screenOrientationLockedFlow.value = it }
        settingsRepository.getSightingMode().firstOrNull()?.let { sightingModeFlow.value = it }
        settingsRepository.getAutoShowSensorStatusDialogEnabled().firstOrNull()?.let {
            autoShowSensorStatusDialogEnabledFlow.value = it
        }
        settingsRepository.getShowMagneticFieldStrength().firstOrNull()?.let {
            showMagneticFieldStrengthFlow.value = it
        }
    }

    private fun setupFlowsToSettings() {
        viewModelScope.launch {
            trueNorthFlow.drop(1).debounce(SETTINGS_DEBOUNCE).collect { settingsRepository.setTrueNorth(it) }
        }
        viewModelScope.launch {
            hapticFeedbackFlow.drop(1).debounce(SETTINGS_DEBOUNCE).collect { settingsRepository.setHapticFeedback(it) }
        }
        viewModelScope.launch {
            screenOrientationLockedFlow.drop(1).debounce(SETTINGS_DEBOUNCE).collect {
                settingsRepository.setScreenOrientationLocked(it)
            }
        }
        viewModelScope.launch {
            sightingModeFlow.drop(1).debounce(SETTINGS_DEBOUNCE).collect { settingsRepository.setSightingMode(it) }
        }
        viewModelScope.launch {
            autoShowSensorStatusDialogEnabledFlow.drop(1).debounce(SETTINGS_DEBOUNCE).collect {
                settingsRepository.setAutoShowSensorStatusDialogEnabled(it)
            }
        }
        viewModelScope.launch {
            showMagneticFieldStrengthFlow.drop(1).debounce(SETTINGS_DEBOUNCE).collect {
                settingsRepository.setShowMagneticFieldStrength(it)
            }
        }
    }

    /** Returns `true` once per cold start so first-launch automatic GPS never loops on denial. */
    fun consumeInitialGpsRequest(): Boolean = initialGpsRequestDue.also { initialGpsRequestDue = false }

    override fun getCompassReadingFlow() = compassReadingFlow

    override fun setDeviceRotation(rotationMatrix: FloatArray) {
        deviceRotationFlow.value = rotationMatrix
    }

    override fun getSensorAccuracyFlow() = sensorAccuracyFlow

    override fun setSensorAccuracy(sensorAccuracy: SensorAccuracy) {
        rawSensorAccuracyFlow.value = sensorAccuracy
    }

    override fun getShouldAutoShowSensorStatusDialogFlow() = shouldAutoShowSensorStatusDialogFlow

    override fun onSensorStatusDialogAutoShown() {
        shouldAutoShowSensorStatusDialogFlow.value = false
    }

    override fun getTrueNorthFlow() = trueNorthFlow

    override fun setTrueNorth(trueNorth: Boolean) {
        trueNorthFlow.value = trueNorth
    }

    override fun getHapticFeedbackFlow() = hapticFeedbackFlow

    override fun setHapticFeedback(hapticFeedback: Boolean) {
        hapticFeedbackFlow.value = hapticFeedback
    }

    override fun getScreenOrientationLocked() = screenOrientationLockedFlow

    override fun setScreenOrientationLocked(screenOrientationLocked: Boolean) {
        screenOrientationLockedFlow.value = screenOrientationLocked
    }

    override fun getSightingModeFlow() = sightingModeFlow

    override fun setSightingMode(sightingMode: Boolean) {
        sightingModeFlow.value = sightingMode
    }

    override fun getAutoShowSensorStatusDialogEnabledFlow() = autoShowSensorStatusDialogEnabledFlow

    override fun setAutoShowSensorStatusDialogEnabled(autoShowSensorStatusDialogEnabled: Boolean) {
        autoShowSensorStatusDialogEnabledFlow.value = autoShowSensorStatusDialogEnabled
    }

    override fun getShowMagneticFieldStrengthFlow() = showMagneticFieldStrengthFlow

    override fun setShowMagneticFieldStrength(showMagneticFieldStrength: Boolean) {
        showMagneticFieldStrengthFlow.value = showMagneticFieldStrength
    }

    override fun setMagneticField(magneticField: FloatArray) {
        magneticFieldFlow.value = magneticField
    }

    override fun getMagneticFieldStrengthFlow() = magneticFieldStrengthFlow

    override fun getExpectedMagneticFieldStrengthFlow() = expectedMagneticFieldStrengthFlow

    override fun getSavedLocationFlow() = savedLocationFlow

    override fun getLocationLoadedFlow() = locationLoadedFlow

    override fun getQiblaReadingFlow() = qiblaReadingFlow

    override fun getGpsCheckStateFlow() = gpsCheckStateFlow

    override fun getGpsRefreshInProgressFlow() = gpsRefreshInProgressFlow

    override fun selectCity(city: CitySearchResult) {
        val saved =
            SavedLocation(
                latitude = city.latitude,
                longitude = city.longitude,
                cityName = city.name,
                countryCode = city.countryCode,
                offsetKm = null,
                source = LocationSource.CITY,
                accuracyMeters = null,
                isPreciseGps = false,
            )
        persistLocationImmediately(saved, GpsCheckState.Idle)
    }

    override fun selectMapPoint(latitude: Double, longitude: Double) {
        saveReverseGeocoded(
            latitude = latitude,
            longitude = longitude,
            source = LocationSource.MAP,
            accuracyMeters = null,
            fineGranted = false,
            nextCheckState = GpsCheckState.Idle,
        )
    }

    override fun selectManualCoordinates(latitude: Double, longitude: Double) {
        saveReverseGeocoded(
            latitude = latitude,
            longitude = longitude,
            source = LocationSource.MANUAL,
            accuracyMeters = null,
            fineGranted = false,
            nextCheckState = GpsCheckState.Idle,
        )
    }

    fun applyGpsFix(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float?,
        fineGranted: Boolean,
        stillRefining: Boolean = false,
    ) {
        gpsRefreshInProgressFlow.value = stillRefining
        saveReverseGeocoded(
            latitude = latitude,
            longitude = longitude,
            source = LocationSource.GPS,
            accuracyMeters = accuracyMeters,
            fineGranted = fineGranted,
            nextCheckState = GpsCheckState.Matching,
        )
    }

    /**
     * Compares a silent background GPS fix against [savedLocationFlow] without overwriting it. Flags
     * [GpsCheckState.Discordant] when distance `≥ 10 km` (above accuracy guard) or `|Δqibla| ≥ 1°` (with `< 0.5°`
     * angular uncertainty).
     */
    fun onSilentGpsFix(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float?,
        fineGranted: Boolean,
    ) {
        val current = savedLocationFlow.value ?: return
        when (
            val eval =
                GpsDriftDetector.evaluate(current.latitude, current.longitude, latitude, longitude, accuracyMeters)
        ) {
            DriftEvaluation.Matching -> gpsCheckStateFlow.value = GpsCheckState.Matching
            is DriftEvaluation.Discordant ->
                gpsCheckStateFlow.value =
                    GpsCheckState.Discordant(
                        candidate =
                            GpsCandidateFix(
                                latitude = latitude,
                                longitude = longitude,
                                accuracyMeters = accuracyMeters,
                                fineGranted = fineGranted,
                                capturedAtMillis = clockMillis(),
                            ),
                        distanceKm = eval.distanceKm,
                        qiblaDeltaDegrees = eval.qiblaDeltaDegrees,
                    )
            DriftEvaluation.Inconclusive -> {
                if (gpsCheckStateFlow.value == GpsCheckState.Loading) {
                    gpsCheckStateFlow.value = GpsCheckState.Idle
                }
            }
        }
    }

    /**
     * Applies the cached discordant GPS fix immediately if it was captured less than 60 s ago. Returns `false` if a
     * fresh GPS fix should be requested instead.
     */
    fun applyCachedDiscordantFixIfFresh(): Boolean {
        val state = gpsCheckStateFlow.value as? GpsCheckState.Discordant ?: return false
        if (clockMillis() - state.candidate.capturedAtMillis > CACHED_DISCORDANT_MAX_AGE_MILLIS) {
            return false
        }
        applyGpsFix(
            latitude = state.candidate.latitude,
            longitude = state.candidate.longitude,
            accuracyMeters = state.candidate.accuracyMeters,
            fineGranted = state.candidate.fineGranted,
        )
        return true
    }

    fun setGpsLoading(explicit: Boolean) {
        if (explicit) {
            gpsRefreshInProgressFlow.value = true
        }
        if (gpsCheckStateFlow.value !is GpsCheckState.Discordant) {
            gpsCheckStateFlow.value = GpsCheckState.Loading
        }
    }

    fun onExplicitGpsFailure() {
        gpsRefreshInProgressFlow.value = false
        gpsCheckStateFlow.value = if (savedLocationFlow.value != null) GpsCheckState.Error else GpsCheckState.Idle
    }

    fun onSilentGpsFinishedWithoutFix() {
        gpsRefreshInProgressFlow.value = false
        if (gpsCheckStateFlow.value == GpsCheckState.Loading) {
            gpsCheckStateFlow.value = GpsCheckState.Idle
        }
    }

    fun stopGpsRefreshIndicator() {
        gpsRefreshInProgressFlow.value = false
        if (gpsCheckStateFlow.value == GpsCheckState.Loading) {
            gpsCheckStateFlow.value = GpsCheckState.Idle
        }
    }

    override fun clearSavedLocation() {
        locationWriteJob?.cancel()
        locationWriteSeq++
        savedLocationFlow.value = null
        gpsCheckStateFlow.value = GpsCheckState.Idle
        gpsRefreshInProgressFlow.value = false
        viewModelScope.launch {
            locationRepository.clearSavedLocation()
        }
    }

    fun clearGeoSearchCache() {
        geoRepository.clearSearchCache()
    }

    private fun saveReverseGeocoded(
        latitude: Double,
        longitude: Double,
        source: LocationSource,
        accuracyMeters: Float?,
        fineGranted: Boolean,
        nextCheckState: GpsCheckState,
    ) {
        val isPrecise = SavedLocation.computeIsPreciseGps(source, fineGranted, accuracyMeters)
        locationWriteJob?.cancel()
        val seq = ++locationWriteSeq
        locationWriteJob = viewModelScope.launch {
            val geo = geoRepository.reverseGeocode(latitude, longitude)
            if (seq != locationWriteSeq) return@launch
            val saved =
                SavedLocation(
                    latitude = latitude,
                    longitude = longitude,
                    cityName = geo.cityName,
                    countryCode = geo.countryCode,
                    offsetKm = geo.offsetKm,
                    source = source,
                    accuracyMeters = accuracyMeters,
                    isPreciseGps = isPrecise,
                )
            savedLocationFlow.value = saved
            gpsCheckStateFlow.value = nextCheckState
            locationRepository.setSavedLocation(saved)
        }
    }

    private fun persistLocationImmediately(saved: SavedLocation, nextCheckState: GpsCheckState) {
        locationWriteJob?.cancel()
        locationWriteSeq++
        savedLocationFlow.value = saved
        gpsCheckStateFlow.value = nextCheckState
        gpsRefreshInProgressFlow.value = false
        viewModelScope.launch {
            locationRepository.setSavedLocation(saved)
        }
    }
}

private class LocationDerived(val info: QiblaInfo, val declination: Float)

private class RotationInput(
    val rotationMatrix: FloatArray?,
    val trueNorth: Boolean,
    val location: LocationDerived?,
    val sightingModeEnabled: Boolean,
)

class ComposeCompassViewModel(
    val compassReading: CompassReading = CompassReading.INITIAL,
    val sensorAccuracy: SensorAccuracy = SensorAccuracy.UNKNOWN,
    val trueNorth: Boolean = true,
    val hapticFeedback: Boolean = true,
    val screenOrientationLocked: Boolean = false,
    val sightingMode: Boolean = true,
    val autoShowSensorStatusDialogEnabled: Boolean = true,
    val showMagneticFieldStrength: Boolean = false,
    val magneticFieldStrength: Float? = null,
    val expectedMagneticFieldStrength: Float? = null,
    val savedLocation: SavedLocation? = null,
    val qiblaReading: QiblaReading? = savedLocation?.let { loc ->
        val info = QiblaCalculator.calculate(loc.latitude, loc.longitude)
        val active =
            if (compassReading.regime == CompassRegime.SIGHTING) {
                compassReading.sightingBearing
            } else {
                compassReading.azimuth
            }
        val delta = QiblaCalculator.signedDelta(active.degrees - info.trueAzimuth.degrees)
        QiblaReading(
            trueAzimuth = info.trueAzimuth,
            dialAzimuth = Azimuth(info.trueAzimuth.degrees),
            distanceMeters = info.distanceMeters,
            isAtKaaba = info.isAtKaaba,
            isNearMeccaWithoutPreciseGps =
                !info.isAtKaaba && info.distanceMeters < QiblaCalculator.NEAR_MECCA_WARNING_METERS && !loc.isPreciseGps,
            alignmentDeltaDegrees = delta,
            isAligned = !info.isAtKaaba && abs(delta) <= QiblaCalculator.ALIGNMENT_ENTER_DEGREES,
        )
    },
    val gpsCheckState: GpsCheckState = GpsCheckState.Idle,
    val gpsRefreshInProgress: Boolean = false,
) : ICompassViewModel {
    override fun getCompassReadingFlow() = MutableStateFlow(compassReading)

    override fun setDeviceRotation(rotationMatrix: FloatArray) = Unit

    override fun getSensorAccuracyFlow() = MutableStateFlow(sensorAccuracy)

    override fun setSensorAccuracy(sensorAccuracy: SensorAccuracy) = Unit

    override fun getShouldAutoShowSensorStatusDialogFlow() = MutableStateFlow(false)

    override fun onSensorStatusDialogAutoShown() = Unit

    override fun getTrueNorthFlow() = MutableStateFlow(trueNorth)

    override fun setTrueNorth(trueNorth: Boolean) = Unit

    override fun getHapticFeedbackFlow() = MutableStateFlow(hapticFeedback)

    override fun setHapticFeedback(hapticFeedback: Boolean) = Unit

    override fun getScreenOrientationLocked() = MutableStateFlow(screenOrientationLocked)

    override fun setScreenOrientationLocked(screenOrientationLocked: Boolean) = Unit

    override fun getSightingModeFlow() = MutableStateFlow(sightingMode)

    override fun setSightingMode(sightingMode: Boolean) = Unit

    override fun getAutoShowSensorStatusDialogEnabledFlow() = MutableStateFlow(autoShowSensorStatusDialogEnabled)

    override fun setAutoShowSensorStatusDialogEnabled(autoShowSensorStatusDialogEnabled: Boolean) = Unit

    override fun getShowMagneticFieldStrengthFlow() = MutableStateFlow(showMagneticFieldStrength)

    override fun setShowMagneticFieldStrength(showMagneticFieldStrength: Boolean) = Unit

    override fun setMagneticField(magneticField: FloatArray) = Unit

    override fun getMagneticFieldStrengthFlow() = MutableStateFlow(magneticFieldStrength)

    override fun getExpectedMagneticFieldStrengthFlow() = MutableStateFlow(expectedMagneticFieldStrength)

    override fun getSavedLocationFlow() = MutableStateFlow(savedLocation)

    override fun getLocationLoadedFlow() = MutableStateFlow(true)

    override fun getQiblaReadingFlow() = MutableStateFlow(qiblaReading)

    override fun getGpsCheckStateFlow() = MutableStateFlow(gpsCheckState)

    override fun getGpsRefreshInProgressFlow() = MutableStateFlow(gpsRefreshInProgress)

    override fun selectCity(city: CitySearchResult) = Unit

    override fun selectMapPoint(latitude: Double, longitude: Double) = Unit

    override fun selectManualCoordinates(latitude: Double, longitude: Double) = Unit

    override fun clearSavedLocation() = Unit
}
