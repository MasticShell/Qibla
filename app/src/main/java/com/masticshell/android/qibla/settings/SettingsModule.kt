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

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import jakarta.inject.Singleton

private const val SETTINGS_PREFERENCES_NAME = "settings"
private const val LOCATION_PREFERENCES_NAME = "location"

val Context.preferencesDataStore: DataStore<Preferences> by
    preferencesDataStore(
        name = SETTINGS_PREFERENCES_NAME,
        corruptionHandler = ReplaceFileCorruptionHandler(produceNewData = { emptyPreferences() }),
    )

/** Dedicated DataStore excluded from cloud backup & device transfer so coordinates stay strictly on-device. */
val Context.locationDataStore: DataStore<Preferences> by
    preferencesDataStore(
        name = LOCATION_PREFERENCES_NAME,
        corruptionHandler = ReplaceFileCorruptionHandler(produceNewData = { emptyPreferences() }),
    )

@Module
@InstallIn(SingletonComponent::class)
@Suppress("unused")
abstract class SettingsModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        dataStoreSettingsRepository: DataStoreSettingsRepository,
    ): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindLocationRepository(
        dataStoreLocationRepository: DataStoreLocationRepository,
    ): LocationRepository

    companion object {

        @Provides
        @Singleton
        @SettingsDataStore
        fun providePreferencesDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = context.preferencesDataStore

        @Provides
        @Singleton
        @LocationDataStore
        fun provideLocationDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = context.locationDataStore
    }
}
