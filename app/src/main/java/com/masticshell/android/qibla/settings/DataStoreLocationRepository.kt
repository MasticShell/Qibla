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

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.masticshell.android.qibla.data.LocationSource
import com.masticshell.android.qibla.data.SavedLocation
import jakarta.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Persists the user's [SavedLocation] inside a dedicated `location.preferences_pb` DataStore that is excluded from
 * Android cloud backup and device transfer (`backup_rules.xml` / `data_extraction_rules.xml`).
 */
class DataStoreLocationRepository
@Inject
constructor(
    @LocationDataStore private val locationDataStore: DataStore<Preferences>,
) : LocationRepository {

    companion object {
        private val LATITUDE_KEY = doublePreferencesKey("latitude")
        private val LONGITUDE_KEY = doublePreferencesKey("longitude")
        private val CITY_NAME_KEY = stringPreferencesKey("city_name")
        private val COUNTRY_CODE_KEY = stringPreferencesKey("country_code")
        private val OFFSET_KM_KEY = intPreferencesKey("offset_km")
        private val SOURCE_KEY = stringPreferencesKey("source")
        private val ACCURACY_METERS_KEY = floatPreferencesKey("accuracy_meters")
        private val IS_PRECISE_GPS_KEY = booleanPreferencesKey("is_precise_gps")
    }

    override fun getSavedLocation(): Flow<SavedLocation?> =
        locationDataStore.data.map { prefs ->
            val lat = prefs[LATITUDE_KEY] ?: return@map null
            val lon = prefs[LONGITUDE_KEY] ?: return@map null
            SavedLocation(
                latitude = lat,
                longitude = lon,
                cityName = prefs[CITY_NAME_KEY],
                countryCode = prefs[COUNTRY_CODE_KEY],
                offsetKm = prefs[OFFSET_KM_KEY],
                source = LocationSource.fromStored(prefs[SOURCE_KEY]),
                accuracyMeters = prefs[ACCURACY_METERS_KEY],
                isPreciseGps = prefs[IS_PRECISE_GPS_KEY] ?: false,
            )
        }

    override suspend fun setSavedLocation(location: SavedLocation) {
        locationDataStore.edit { prefs ->
            prefs[LATITUDE_KEY] = location.latitude
            prefs[LONGITUDE_KEY] = location.longitude
            if (location.cityName != null) prefs[CITY_NAME_KEY] = location.cityName else prefs.remove(CITY_NAME_KEY)
            if (location.countryCode != null) {
                prefs[COUNTRY_CODE_KEY] = location.countryCode
            } else {
                prefs.remove(COUNTRY_CODE_KEY)
            }
            if (location.offsetKm != null) prefs[OFFSET_KM_KEY] = location.offsetKm else prefs.remove(OFFSET_KM_KEY)
            prefs[SOURCE_KEY] = location.source.name
            if (location.accuracyMeters != null) {
                prefs[ACCURACY_METERS_KEY] = location.accuracyMeters
            } else {
                prefs.remove(ACCURACY_METERS_KEY)
            }
            prefs[IS_PRECISE_GPS_KEY] = location.isPreciseGps
        }
    }

    override suspend fun clearSavedLocation() {
        locationDataStore.edit { it.clear() }
    }
}
