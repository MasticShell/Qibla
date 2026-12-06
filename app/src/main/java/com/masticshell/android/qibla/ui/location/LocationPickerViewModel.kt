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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masticshell.android.qibla.data.CitySearchResult
import com.masticshell.android.qibla.data.MapCityMarker
import com.masticshell.android.qibla.data.QiblaInfo
import com.masticshell.android.qibla.data.ReverseGeocodeResult
import com.masticshell.android.qibla.geo.GeoRepository
import com.masticshell.android.qibla.geo.WorldMapDatabase
import com.masticshell.android.qibla.util.ManualCoordinateParser
import com.masticshell.android.qibla.util.QiblaCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

private val SEARCH_DEBOUNCE = 150.milliseconds
private const val SEARCH_LIMIT = 50
private const val MAP_VIEWPORT_CITY_LIMIT = 140

data class MapSelectionPreview(
    val latitude: Double,
    val longitude: Double,
    val geocode: ReverseGeocodeResult,
    val qiblaInfo: QiblaInfo,
)

@HiltViewModel
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LocationPickerViewModel
@Inject
constructor(
    private val geoRepository: GeoRepository,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    val query: StateFlow<String> = queryFlow.asStateFlow()

    private val searchResultsFlow = MutableStateFlow<List<CitySearchResult>>(emptyList())
    val searchResults: StateFlow<List<CitySearchResult>> = searchResultsFlow.asStateFlow()

    private val searchingFlow = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = searchingFlow.asStateFlow()

    private val worldMapFlow = MutableStateFlow<WorldMapDatabase?>(null)
    val worldMap: StateFlow<WorldMapDatabase?> = worldMapFlow.asStateFlow()

    private val visibleMapCitiesFlow = MutableStateFlow<List<MapCityMarker>>(emptyList())
    val visibleMapCities: StateFlow<List<MapCityMarker>> = visibleMapCitiesFlow.asStateFlow()

    private val mapSelectionFlow = MutableStateFlow<MapSelectionPreview?>(null)
    val mapSelection: StateFlow<MapSelectionPreview?> = mapSelectionFlow.asStateFlow()

    private val manualLatFlow = MutableStateFlow("")
    val manualLat: StateFlow<String> = manualLatFlow.asStateFlow()

    private val manualLonFlow = MutableStateFlow("")
    val manualLon: StateFlow<String> = manualLonFlow.asStateFlow()

    private val manualErrorFlow = MutableStateFlow(false)
    val manualError: StateFlow<Boolean> = manualErrorFlow.asStateFlow()

    private var viewportJob: Job? = null
    private var geocodeJob: Job? = null
    private var mapLoadedRequested = false

    init {
        viewModelScope.launch {
            queryFlow
                .debounce(SEARCH_DEBOUNCE)
                .flatMapLatest { q ->
                    flow {
                        if (q.isBlank()) {
                            searchingFlow.value = false
                            emit(emptyList())
                        } else {
                            searchingFlow.value = true
                            val hits = geoRepository.searchCities(q, SEARCH_LIMIT)
                            searchingFlow.value = false
                            emit(hits)
                        }
                    }
                }
                .collect { searchResultsFlow.value = it }
        }
    }

    fun onQueryChange(value: String) {
        queryFlow.value = value
        if (value.isBlank()) {
            searchResultsFlow.value = emptyList()
            searchingFlow.value = false
        }
    }

    fun ensureWorldMapLoaded() {
        if (mapLoadedRequested) return
        mapLoadedRequested = true
        viewModelScope.launch {
            worldMapFlow.value = geoRepository.getWorldMap()
        }
    }

    fun onMapViewportChanged(minLon: Double, minLat: Double, maxLon: Double, maxLat: Double) {
        viewportJob?.cancel()
        viewportJob = viewModelScope.launch {
            delay(80)
            visibleMapCitiesFlow.value =
                geoRepository.getCitiesInBounds(minLon, minLat, maxLon, maxLat, MAP_VIEWPORT_CITY_LIMIT)
        }
    }

    fun onMapPointTapped(latitude: Double, longitude: Double) {
        val clampedLat = latitude.coerceIn(-85.0, 85.0)
        val wrappedLon = ((longitude + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        val qibla = QiblaCalculator.calculate(clampedLat, wrappedLon)
        mapSelectionFlow.value =
            MapSelectionPreview(
                latitude = clampedLat,
                longitude = wrappedLon,
                geocode = ReverseGeocodeResult(null, null, null),
                qiblaInfo = qibla,
            )
        geocodeJob?.cancel()
        geocodeJob = viewModelScope.launch {
            val geo = geoRepository.reverseGeocode(clampedLat, wrappedLon)
            mapSelectionFlow.value =
                MapSelectionPreview(
                    latitude = clampedLat,
                    longitude = wrappedLon,
                    geocode = geo,
                    qiblaInfo = qibla,
                )
        }
    }

    fun onManualLatChange(value: String) {
        val split = ManualCoordinateParser.splitCombined(value)
        if (split != null) {
            manualLatFlow.value = split.first
            manualLonFlow.value = split.second
        } else {
            manualLatFlow.value = value
        }
        manualErrorFlow.value = false
    }

    fun onManualLonChange(value: String) {
        manualLonFlow.value = value
        manualErrorFlow.value = false
    }

    fun parseAndValidateManual(): Pair<Double, Double>? {
        val parsed = ManualCoordinateParser.parse(manualLatFlow.value, manualLonFlow.value)
        manualErrorFlow.value = parsed == null
        return parsed
    }

    fun resetSession() {
        viewportJob?.cancel()
        geocodeJob?.cancel()
        queryFlow.value = ""
        searchResultsFlow.value = emptyList()
        searchingFlow.value = false
        mapSelectionFlow.value = null
        manualLatFlow.value = ""
        manualLonFlow.value = ""
        manualErrorFlow.value = false
        geoRepository.clearSearchCache()
    }

    override fun onCleared() {
        geoRepository.clearSearchCache()
    }
}
