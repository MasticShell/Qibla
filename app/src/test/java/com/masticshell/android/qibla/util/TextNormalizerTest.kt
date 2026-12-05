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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun stripsLatinDiacriticsAndPunctuation() {
        assertEquals("saint etienne", TextNormalizer.normalize("Saint-Étienne"))
        assertEquals("munchen", TextNormalizer.normalize("München"))
        assertEquals("strasse", TextNormalizer.normalize("Straße"))
        assertEquals("l aquila", TextNormalizer.normalize("L'Aquila"))
        assertEquals("istanbul", TextNormalizer.normalize("İstanbul"))
        assertEquals("diyarbakir", TextNormalizer.normalize("Diyarbakır"))
        assertEquals("lodz", TextNormalizer.normalize("Łódź"))
        assertEquals("orleans", TextNormalizer.normalize("  Orléans  "))
        assertEquals("coeur", TextNormalizer.normalize("Cœur"))
    }

    @Test
    fun stripsArabicHarakatAndUnifiesPersoArabicLetters() {
        assertEquals("مكه", TextNormalizer.normalize("مَكَّةَ"))
        assertEquals("مكه", TextNormalizer.normalize("مکة"))
        assertEquals("ابوظبي", TextNormalizer.normalize("أبوظبي"))
        assertEquals("ابوظبي", TextNormalizer.normalize("إبوظبى"))
        assertEquals("كراچي", TextNormalizer.normalize("کراچی"))
        assertEquals("كابل", TextNormalizer.normalize("کابل"))
        assertEquals("القاهره", TextNormalizer.normalize("القـاهـرة"))
    }

    @Test
    fun preservesDevanagariVowelMatras() {
        val delhi = TextNormalizer.normalize("दिल्ली")
        assertEquals("दिल्ली", delhi)
        assertNotEquals("दलल", delhi)
    }

    @Test
    fun handlesBlankAndEmptyStrings() {
        assertEquals("", TextNormalizer.normalize(""))
        assertEquals("", TextNormalizer.normalize("   ---  "))
    }
}
