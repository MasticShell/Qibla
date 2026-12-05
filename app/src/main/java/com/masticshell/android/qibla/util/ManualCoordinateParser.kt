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
package com.masticshell.android.qibla.util

/** Parses and validates manual latitude/longitude strings (dot or comma decimal separators). */
object ManualCoordinateParser {

    fun parse(latText: String, lonText: String): Pair<Double, Double>? {
        val lat = parseNumber(latText) ?: return null
        val lon = parseNumber(lonText) ?: return null
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) return null
        return lat to lon
    }

    /**
     * Splits a pasted combined string such as `"48.8566, 2.3522"` or `"48,8566; 2,3522"` into separate raw tokens.
     * Single decimal values with a comma (like `"48,8566"`) return `null`.
     */
    fun splitCombined(input: String): Pair<String, String>? {
        val trimmed = input.trim()
        val semicolonParts = trimmed.split(';').map(String::trim).filter(String::isNotEmpty)
        if (semicolonParts.size == 2) {
            return semicolonParts[0] to semicolonParts[1]
        }
        val commaSpaceParts = trimmed.split(Regex(",\\s+")).map(String::trim).filter(String::isNotEmpty)
        if (commaSpaceParts.size == 2) {
            return commaSpaceParts[0] to commaSpaceParts[1]
        }
        val whitespaceParts = trimmed.split(Regex("\\s+")).filter(String::isNotEmpty)
        if (whitespaceParts.size == 2 && parse(whitespaceParts[0], whitespaceParts[1]) != null) {
            return whitespaceParts[0] to whitespaceParts[1]
        }
        return null
    }

    private fun parseNumber(raw: String): Double? {
        val normalized = raw.trim().replace(',', '.')
        if (normalized.isEmpty()) return null
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}
