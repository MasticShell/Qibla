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
package com.masticshell.android.qibla.geo

import android.content.Context
import com.masticshell.android.qibla.data.CitySearchResult
import com.masticshell.android.qibla.data.MapCityMarker
import com.masticshell.android.qibla.data.ReverseGeocodeResult
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val ASSET_CITIES_CORE = "cities_core.bin.gz"
private const val ASSET_CITIES_ALIASES = "cities_aliases.bin.gz"
private const val ASSET_WORLD_MAP = "world_map_50m.bin.gz"

private const val EXACT_CITY_RADIUS_METERS = 3_000.0
private const val MAX_NEARBY_CITY_RADIUS_METERS = 100_000.0

interface GeoRepository {
    suspend fun searchCities(query: String, limit: Int = 50): List<CitySearchResult>

    suspend fun reverseGeocode(latitude: Double, longitude: Double): ReverseGeocodeResult

    suspend fun getWorldMap(): WorldMapDatabase

    suspend fun getCitiesInBounds(
        minLon: Double,
        minLat: Double,
        maxLon: Double,
        maxLat: Double,
        maxCount: Int,
    ): List<MapCityMarker>

    fun clearSearchCache()
}

@Singleton
class AssetGeoRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
) : GeoRepository {

    private val coreMutex = Mutex()
    private val aliasMutex = Mutex()
    private val mapMutex = Mutex()

    @Volatile private var coreDb: CityDatabase? = null
    @Volatile private var aliasIndex: CityAliasIndex? = null
    @Volatile private var worldMap: WorldMapDatabase? = null
    private val searchCacheGeneration = AtomicInteger(0)

    private suspend fun ensureCore(): CityDatabase {
        coreDb?.let {
            return it
        }
        return coreMutex.withLock {
            coreDb?.let {
                return it
            }
            withContext(Dispatchers.IO) {
                context.assets.open(ASSET_CITIES_CORE).use(CityDatabase::loadCore).also { coreDb = it }
            }
        }
    }

    private suspend fun ensureAliases(): CityAliasIndex {
        aliasIndex?.let {
            return it
        }
        val generation = searchCacheGeneration.get()
        return aliasMutex.withLock {
            aliasIndex?.let {
                return it
            }
            val loaded =
                withContext(Dispatchers.IO) {
                    context.assets.open(ASSET_CITIES_ALIASES).use(CityDatabase::loadAliases)
                }
            if (searchCacheGeneration.get() == generation) aliasIndex = loaded
            loaded
        }
    }

    override suspend fun searchCities(query: String, limit: Int): List<CitySearchResult> {
        if (query.isBlank()) return emptyList()
        val core = ensureCore()
        val aliases = ensureAliases()
        return withContext(Dispatchers.Default) {
            core.search(query, aliases, limit)
        }
    }

    override suspend fun reverseGeocode(latitude: Double, longitude: Double): ReverseGeocodeResult {
        val core = ensureCore()
        return withContext(Dispatchers.Default) {
            val match = core.nearestCity(latitude, longitude)
            when {
                match == null || match.distanceMeters > MAX_NEARBY_CITY_RADIUS_METERS ->
                    ReverseGeocodeResult(cityName = null, countryCode = null, offsetKm = null)

                match.distanceMeters <= EXACT_CITY_RADIUS_METERS ->
                    ReverseGeocodeResult(cityName = match.cityName, countryCode = match.countryCode, offsetKm = null)

                else ->
                    ReverseGeocodeResult(
                        cityName = match.cityName,
                        countryCode = match.countryCode,
                        offsetKm = (match.distanceMeters / 1_000.0).roundToInt().coerceAtLeast(1),
                    )
            }
        }
    }

    override suspend fun getWorldMap(): WorldMapDatabase {
        worldMap?.let {
            return it
        }
        return mapMutex.withLock {
            worldMap?.let {
                return it
            }
            withContext(Dispatchers.IO) {
                context.assets.open(ASSET_WORLD_MAP).use(WorldMapDatabase::load).also { worldMap = it }
            }
        }
    }

    override suspend fun getCitiesInBounds(
        minLon: Double,
        minLat: Double,
        maxLon: Double,
        maxLat: Double,
        maxCount: Int,
    ): List<MapCityMarker> {
        val core = ensureCore()
        return withContext(Dispatchers.Default) {
            core.citiesInBounds(minLon, minLat, maxLon, maxLat, maxCount)
        }
    }

    override fun clearSearchCache() {
        searchCacheGeneration.incrementAndGet()
        aliasIndex = null
        coreDb?.clearNormalizedNameCache()
    }
}
