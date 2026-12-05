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

import java.text.Normalizer

/**
 * Case- and diacritic-insensitive multilingual normalizer.
 *
 * Selectively strips combining marks from Latin, Greek, Cyrillic, and Arabic/Persian/Urdu/Pashto scripts while
 * **preserving** abugida vowel signs (*matras*) in Devanagari/Hindi, Tamil, etc. Must stay strictly identical to
 * `tools/GeoDataGenerator.normalize`.
 */
object TextNormalizer {

    fun normalize(input: String): String {
        if (input.isEmpty()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        var lastWasSpace = true

        var i = 0
        while (i < decomposed.length) {
            val cp = decomposed.codePointAt(i)
            i += Character.charCount(cp)

            if (isStrippedMark(cp) || cp == 0x0640) {
                continue
            }

            when (cp) {
                // Arabic / Persian / Urdu / Pashto unification
                0x0622,
                0x0623,
                0x0625,
                0x0671 -> {
                    sb.append('\u0627')
                    lastWasSpace = false
                    continue
                }
                0x0649,
                0x06CC,
                0x06D0,
                0x06D2,
                0x0626 -> {
                    sb.append('\u064A')
                    lastWasSpace = false
                    continue
                }
                0x0629,
                0x06C0,
                0x06D5 -> {
                    sb.append('\u0647')
                    lastWasSpace = false
                    continue
                }
                0x06A9 -> {
                    sb.append('\u0643')
                    lastWasSpace = false
                    continue
                }
                0x0624 -> {
                    sb.append('\u0648')
                    lastWasSpace = false
                    continue
                }
                0x06BA -> {
                    sb.append('\u0646')
                    lastWasSpace = false
                    continue
                }
                // Special Latin letters & ligatures
                0x00DF,
                0x1E9E -> {
                    sb.append("ss")
                    lastWasSpace = false
                    continue
                }
                0x00D8,
                0x00F8 -> {
                    sb.append('o')
                    lastWasSpace = false
                    continue
                }
                0x0141,
                0x0142 -> {
                    sb.append('l')
                    lastWasSpace = false
                    continue
                }
                0x0110,
                0x0111,
                0x00D0,
                0x00F0 -> {
                    sb.append('d')
                    lastWasSpace = false
                    continue
                }
                0x00DE,
                0x00FE -> {
                    sb.append("th")
                    lastWasSpace = false
                    continue
                }
                0x0152,
                0x0153 -> {
                    sb.append("oe")
                    lastWasSpace = false
                    continue
                }
                0x00C6,
                0x00E6 -> {
                    sb.append("ae")
                    lastWasSpace = false
                    continue
                }
                0x0131 -> {
                    sb.append('i')
                    lastWasSpace = false
                    continue
                }
                0x02BB,
                0x02BC -> continue
            }

            if (isSeparator(cp)) {
                if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            } else {
                sb.appendCodePoint(Character.toLowerCase(cp))
                lastWasSpace = false
            }
        }

        if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') {
            sb.setLength(sb.length - 1)
        }
        return Normalizer.normalize(sb.toString(), Normalizer.Form.NFC)
    }

    private fun isStrippedMark(cp: Int): Boolean =
        cp in 0x0300..0x036F ||
            cp in 0x1AB0..0x1AFF ||
            cp in 0x1DC0..0x1DFF ||
            cp in 0xFE20..0xFE2F ||
            cp in 0x0483..0x0489 ||
            cp in 0x2DE0..0x2DFF ||
            cp in 0xA66F..0xA67D ||
            cp in 0x0610..0x061A ||
            cp in 0x064B..0x065F ||
            cp == 0x0670 ||
            cp in 0x06D6..0x06ED

    private fun isSeparator(cp: Int): Boolean =
        Character.isWhitespace(cp) ||
            cp == '-'.code ||
            cp == 0x2013 ||
            cp == 0x2014 ||
            cp == '\''.code ||
            cp == 0x2019 ||
            cp == 0x2018 ||
            cp == '`'.code ||
            cp == '.'.code ||
            cp == ','.code ||
            cp == '/'.code ||
            cp == '\\'.code ||
            cp == '('.code ||
            cp == ')'.code ||
            cp == '['.code ||
            cp == ']'.code ||
            cp == '_'.code ||
            cp == ':'.code ||
            cp == ';'.code
}
