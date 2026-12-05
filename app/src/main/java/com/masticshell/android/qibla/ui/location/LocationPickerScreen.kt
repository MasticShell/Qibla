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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.CitySearchResult
import com.masticshell.android.qibla.data.LocationSource
import com.masticshell.android.qibla.data.MapCityMarker
import com.masticshell.android.qibla.data.SavedLocation
import com.masticshell.android.qibla.geo.WorldMapDatabase
import com.masticshell.android.qibla.ui.NavigateBackButton
import com.masticshell.android.qibla.ui.compass.KAABA_EMOJI
import com.masticshell.android.qibla.ui.compass.formatCoordinates
import com.masticshell.android.qibla.ui.compass.formatQiblaDistance
import com.masticshell.android.qibla.ui.compass.localizedCountryName
import com.masticshell.android.qibla.ui.theme.AppTheme

@Composable
fun LocationPickerScreen(
    viewModel: LocationPickerViewModel,
    savedLocation: SavedLocation?,
    gpsLoading: Boolean,
    onRequestGps: () -> Unit,
    onCitySelected: (CitySearchResult) -> Unit,
    onMapPointConfirmed: (Double, Double) -> Unit,
    onManualCoordinatesConfirmed: (Double, Double) -> Unit,
    onClearLocation: () -> Unit,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val query by viewModel.query.collectAsState()
    val results by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val worldMap by viewModel.worldMap.collectAsState()
    val visibleCities by viewModel.visibleMapCities.collectAsState()
    val mapSelection by viewModel.mapSelection.collectAsState()
    val manualLat by viewModel.manualLat.collectAsState()
    val manualLon by viewModel.manualLon.collectAsState()
    val manualError by viewModel.manualError.collectAsState()

    LocationPickerContent(
        savedLocation = savedLocation,
        gpsLoading = gpsLoading,
        query = query,
        results = results,
        isSearching = isSearching,
        worldMap = worldMap,
        visibleCities = visibleCities,
        mapSelection = mapSelection,
        manualLat = manualLat,
        manualLon = manualLon,
        manualError = manualError,
        onQueryChange = viewModel::onQueryChange,
        onMapTabOpened = viewModel::ensureWorldMapLoaded,
        onMapViewportChanged = viewModel::onMapViewportChanged,
        onMapPointTapped = viewModel::onMapPointTapped,
        onManualLatChange = viewModel::onManualLatChange,
        onManualLonChange = viewModel::onManualLonChange,
        onManualApply = {
            viewModel.parseAndValidateManual()?.let { (lat, lon) ->
                onManualCoordinatesConfirmed(lat, lon)
            }
        },
        onRequestGps = onRequestGps,
        onCitySelected = onCitySelected,
        onMapPointConfirmed = onMapPointConfirmed,
        onClearLocation = onClearLocation,
        onBackClick = onBackClick,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun LocationPickerContent(
    savedLocation: SavedLocation?,
    gpsLoading: Boolean,
    query: String,
    results: List<CitySearchResult>,
    isSearching: Boolean,
    worldMap: WorldMapDatabase?,
    visibleCities: List<MapCityMarker>,
    mapSelection: MapSelectionPreview?,
    manualLat: String,
    manualLon: String,
    manualError: Boolean,
    initialTab: Int = 0,
    initialManualExpanded: Boolean = false,
    onQueryChange: (String) -> Unit = {},
    onMapTabOpened: () -> Unit = {},
    onMapViewportChanged: (Double, Double, Double, Double) -> Unit = { _, _, _, _ -> },
    onMapPointTapped: (Double, Double) -> Unit = { _, _ -> },
    onManualLatChange: (String) -> Unit = {},
    onManualLonChange: (String) -> Unit = {},
    onManualApply: () -> Unit = {},
    onRequestGps: () -> Unit = {},
    onCitySelected: (CitySearchResult) -> Unit = {},
    onMapPointConfirmed: (Double, Double) -> Unit = { _, _ -> },
    onClearLocation: () -> Unit = {},
    onBackClick: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    var manualExpanded by rememberSaveable { mutableStateOf(initialManualExpanded) }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1) onMapTabOpened()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.choose_location)) },
                navigationIcon = { NavigateBackButton(onClick = onBackClick) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            // 1. Primary quick GPS action
            FilledTonalButton(
                onClick = onRequestGps,
                enabled = !gpsLoading,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                if (gpsLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_my_location),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                }
                Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.use_my_gps))
            }

            // 2. Two main offline choices: Search | Map
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.location_tab_search)) },
                    icon = { Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.location_tab_map)) },
                    icon = { Icon(painter = painterResource(R.drawable.ic_map), contentDescription = null) },
                )
            }

            // 3. Active tab body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (selectedTab == 0) {
                    CitySearchTab(
                        query = query,
                        results = results,
                        isSearching = isSearching,
                        onQueryChange = onQueryChange,
                        onCitySelected = onCitySelected,
                    )
                } else {
                    MapPickerTab(
                        worldMap = worldMap,
                        visibleCities = visibleCities,
                        savedLocation = savedLocation,
                        selection = mapSelection,
                        onViewportChanged = onMapViewportChanged,
                        onPointTapped = onMapPointTapped,
                        onConfirm = onMapPointConfirmed,
                    )
                }
            }

            HorizontalDivider()

            // 4. Collapsed-by-default manual lat/lon dropdown (hidden from everyday users)
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clickable { manualExpanded = !manualExpanded }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter =
                        painterResource(if (manualExpanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.manual_coordinates),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (savedLocation != null) {
                    TextButton(
                        onClick = onClearLocation,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.clear_location),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = manualExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = manualLat,
                            onValueChange = onManualLatChange,
                            label = {
                                Text(
                                    stringResource(R.string.latitude_label),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            isError = manualError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = manualLon,
                            onValueChange = onManualLonChange,
                            label = {
                                Text(
                                    stringResource(R.string.longitude_label),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            isError = manualError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (manualError) {
                        Text(
                            text = stringResource(R.string.manual_coordinates_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Button(
                        onClick = onManualApply,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(stringResource(R.string.manual_coordinates_apply))
                    }
                }
            }
        }
    }
}

@Composable
private fun CitySearchTab(
    query: String,
    results: List<CitySearchResult>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onCitySelected: (CitySearchResult) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.search_city_hint)) },
            leadingIcon = { Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.clear_search),
                        )
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )

        when {
            query.isBlank() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.search_type_to_start),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            isSearching && results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.search_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(
                        items = results,
                        key = { index, it -> "${index}_${it.name}_${it.countryCode}_${it.latitude}_${it.longitude}" },
                    ) { _, city ->
                        val country = localizedCountryName(city.countryCode)
                        val subtitle = listOfNotNull(city.admin1, country).joinToString(", ")
                        ListItem(
                            onClick = { onCitySelected(city) },
                            supportingContent = subtitle.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_location_on),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                        ) {
                            Text(city.name)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapPickerTab(
    worldMap: WorldMapDatabase?,
    visibleCities: List<MapCityMarker>,
    savedLocation: SavedLocation?,
    selection: MapSelectionPreview?,
    onViewportChanged: (Double, Double, Double, Double) -> Unit,
    onPointTapped: (Double, Double) -> Unit,
    onConfirm: (Double, Double) -> Unit,
) {
    val pinLat = selection?.latitude ?: savedLocation?.latitude
    val pinLon = selection?.longitude ?: savedLocation?.longitude

    Column(modifier = Modifier.fillMaxSize()) {
        WorldMapCanvas(
            worldMap = worldMap,
            visibleCities = visibleCities,
            selectedLat = pinLat,
            selectedLon = pinLon,
            onViewportChanged = onViewportChanged,
            onPointTapped = onPointTapped,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (selection == null) {
                Text(
                    text = stringResource(R.string.map_tap_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            } else {
                val geo = selection.geocode
                val label =
                    if (geo.cityName != null) {
                        val base =
                            if (!geo.countryCode.isNullOrBlank()) "${geo.cityName}, ${geo.countryCode}"
                            else geo.cityName
                        val km = geo.offsetKm
                        if (km != null && km > 0) stringResource(R.string.location_nearby_city, km, base) else base
                    } else {
                        formatCoordinates(selection.latitude, selection.longitude)
                    }
                val qiblaLine =
                    if (selection.qiblaInfo.isAtKaaba) {
                        "$KAABA_EMOJI ${stringResource(R.string.qibla_at_kaaba)}"
                    } else {
                        val deg = stringResource(R.string.degrees, selection.qiblaInfo.trueAzimuth.roundedDegrees)
                        val dist = formatQiblaDistance(selection.qiblaInfo.distanceMeters)
                        "$KAABA_EMOJI $deg · $dist"
                    }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = qiblaLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = { onConfirm(selection.latitude, selection.longitude) },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.map_confirm_location))
                    }
                }
            }
        }
    }
}

@Preview(name = "Picker Search Collapsed Manual", widthDp = 412, heightDp = 892)
@Composable
private fun LocationPickerSearchPreview() {
    AppTheme {
        LocationPickerContent(
            savedLocation = SavedLocation(45.764, 4.8357, "Lyon", "FR", null, LocationSource.CITY, null, false),
            gpsLoading = false,
            query = "Londres",
            results =
                listOf(
                    CitySearchResult("London", "England", "GB", 51.5074, -0.1278, 8_900_000),
                    CitySearchResult("London", "Ontario", "CA", 42.9834, -81.233, 422_000),
                ),
            isSearching = false,
            worldMap = null,
            visibleCities = emptyList(),
            mapSelection = null,
            manualLat = "",
            manualLon = "",
            manualError = false,
        )
    }
}

@Preview(name = "Picker Manual Expanded", widthDp = 412, heightDp = 892)
@Composable
private fun LocationPickerManualExpandedPreview() {
    AppTheme {
        LocationPickerContent(
            savedLocation = null,
            gpsLoading = false,
            query = "",
            results = emptyList(),
            isSearching = false,
            worldMap = null,
            visibleCities = emptyList(),
            mapSelection = null,
            manualLat = "48.8566",
            manualLon = "2.3522",
            manualError = false,
            initialManualExpanded = true,
        )
    }
}
