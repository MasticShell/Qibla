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

enum class LocationSource {
    GPS,
    CITY,
    MAP,
    MANUAL;

    companion object {
        fun fromStored(value: String?): LocationSource = entries.firstOrNull { it.name == value } ?: MANUAL
    }
}

data class SavedLocation(
    val latitude: Double,
    val longitude: Double,
    val cityName: String?,
    val countryCode: String?,
    val offsetKm: Int?,
    val source: LocationSource,
    val accuracyMeters: Float?,
    val isPreciseGps: Boolean,
) {
    companion object {
        const val PRECISE_GPS_MAX_ACCURACY_METERS = 200f

        fun computeIsPreciseGps(
            source: LocationSource,
            fineGranted: Boolean,
            accuracyMeters: Float?,
        ): Boolean =
            source == LocationSource.GPS &&
                fineGranted &&
                accuracyMeters != null &&
                accuracyMeters.isFinite() &&
                accuracyMeters <= PRECISE_GPS_MAX_ACCURACY_METERS
    }
}
