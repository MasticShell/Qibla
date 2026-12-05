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

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.SavedLocation
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

const val KAABA_EMOJI = "\uD83D\uDD4B"

@Composable
fun formatSavedLocationLabel(location: SavedLocation): String {
    val city = location.cityName
    if (city == null) {
        return formatCoordinates(location.latitude, location.longitude)
    }
    val cityWithCountry =
        if (!location.countryCode.isNullOrBlank()) {
            "$city, ${location.countryCode}"
        } else {
            city
        }
    val offsetKm = location.offsetKm
    return if (offsetKm != null && offsetKm > 0) {
        stringResource(R.string.location_nearby_city, offsetKm, cityWithCountry)
    } else {
        cityWithCountry
    }
}

fun formatCoordinates(latitude: Double, longitude: Double): String =
    String.format(Locale.US, "%.2f°, %.2f°", latitude, longitude)

@Composable
fun formatQiblaDistance(distanceMeters: Double): String {
    val locale = LocalLocale.current.platformLocale
    return when {
        distanceMeters < 1_000.0 -> {
            val formatted = NumberFormat.getIntegerInstance(locale).format(distanceMeters.roundToInt())
            stringResource(R.string.qibla_distance_m, formatted)
        }
        distanceMeters < 10_000.0 -> {
            val nf =
                NumberFormat.getNumberInstance(locale).apply {
                    minimumFractionDigits = 1
                    maximumFractionDigits = 1
                }
            stringResource(R.string.qibla_distance_km, nf.format(distanceMeters / 1_000.0))
        }
        else -> {
            val formatted = NumberFormat.getIntegerInstance(locale).format((distanceMeters / 1_000.0).roundToInt())
            stringResource(R.string.qibla_distance_km, formatted)
        }
    }
}

@Composable
fun localizedCountryName(countryCode: String?): String? {
    if (countryCode.isNullOrBlank()) return null
    val locale = LocalLocale.current.platformLocale
    val display = Locale.Builder().setRegion(countryCode).build().getDisplayCountry(locale)
    return display.takeIf { it.isNotBlank() } ?: countryCode
}
