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
package com.masticshell.android.qibla.data

data class CitySearchResult(
    val name: String,
    val admin1: String?,
    val countryCode: String?,
    val latitude: Double,
    val longitude: Double,
    val population: Int,
)

data class NearestCityMatch(
    val cityName: String,
    val countryCode: String?,
    val distanceMeters: Double,
)

data class ReverseGeocodeResult(
    val cityName: String?,
    val countryCode: String?,
    val offsetKm: Int?,
)

data class MapCityMarker(
    val name: String,
    val countryCode: String?,
    val latitude: Double,
    val longitude: Double,
    val population: Int,
)

class WorldMapRing(
    val minLon: Float,
    val minLat: Float,
    val maxLon: Float,
    val maxLat: Float,
    /** Interleaved [lon0, lat0, lon1, lat1, ...] in degrees. */
    val lonLatPairs: FloatArray,
)
