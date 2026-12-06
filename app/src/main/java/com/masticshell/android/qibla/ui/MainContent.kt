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
package com.masticshell.android.qibla.ui

import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.AppNightMode
import com.masticshell.android.qibla.licenses.LicenseRepository
import com.masticshell.android.qibla.ui.compass.CompassScreen
import com.masticshell.android.qibla.ui.compass.ComposeCompassViewModel
import com.masticshell.android.qibla.ui.compass.ICompassViewModel
import com.masticshell.android.qibla.ui.licenses.LicenseScreen
import com.masticshell.android.qibla.ui.licenses.LicenseScreenState
import com.masticshell.android.qibla.ui.licenses.ThirdPartyLicensesScreen
import com.masticshell.android.qibla.ui.location.LocationPickerScreen
import com.masticshell.android.qibla.ui.location.LocationPickerViewModel
import com.masticshell.android.qibla.ui.settings.SettingsScreen
import com.masticshell.android.qibla.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
@PreviewScreenSizes
fun MainContent(
    appViewModel: IAppViewModel = ComposeAppViewModel(),
    compassViewModel: ICompassViewModel = ComposeCompassViewModel(),
    locationPickerViewModel: LocationPickerViewModel? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onCancelGpsRequest: () -> Unit = {},
    onRefreshGps: () -> Unit = {},
    onRequestGpsFromPicker: (onApplied: () -> Unit) -> Unit = {},
    onRequestPreciseGps: () -> Unit = {},
) {
    val navController = rememberNavController()
    val nightMode by appViewModel.getNightModeFlow().collectAsState()
    val screenOrientationLocked by compassViewModel.getScreenOrientationLocked().collectAsState()

    val isDarkTheme =
        when (nightMode) {
            AppNightMode.NO -> false
            AppNightMode.YES -> true
            AppNightMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
        }

    LocalActivity.current?.requestedOrientation =
        if (screenOrientationLocked) {
            ActivityInfo.SCREEN_ORIENTATION_LOCKED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

    AppTheme(darkTheme = isDarkTheme) {
        val motionScheme = MaterialTheme.motionScheme
        val slideSpec = motionScheme.defaultSpatialSpec<IntOffset>()
        val fadeSpec = motionScheme.defaultEffectsSpec<Float>()
        val slideOffset = { fullOffset: Int -> fullOffset / 4 }

        NavHost(
            navController = navController,
            startDestination = "compass",
            enterTransition = { slideIntoContainer(SlideDirection.Start, slideSpec, slideOffset) + fadeIn(fadeSpec) },
            exitTransition = { slideOutOfContainer(SlideDirection.Start, slideSpec, slideOffset) + fadeOut(fadeSpec) },
            popEnterTransition = { slideIntoContainer(SlideDirection.End, slideSpec, slideOffset) + fadeIn(fadeSpec) },
            popExitTransition = { slideOutOfContainer(SlideDirection.End, slideSpec, slideOffset) + fadeOut(fadeSpec) },
        ) {
            composable("compass") {
                CompassScreen(
                    viewModel = compassViewModel,
                    onSettingsClick = { navController.navigate("settings") },
                    onOpenLocationPicker = { navController.navigate("location") },
                    onRefreshGps = onRefreshGps,
                    onRequestPreciseGps = onRequestPreciseGps,
                    snackbarHostState = snackbarHostState,
                )
            }
            composable("location") {
                val pickerViewModel = locationPickerViewModel ?: return@composable
                val activity = LocalActivity.current
                DisposableEffect(pickerViewModel) {
                    onDispose {
                        if (activity?.isChangingConfigurations != true) {
                            onCancelGpsRequest()
                            pickerViewModel.resetSession()
                        }
                    }
                }
                val savedLocation by compassViewModel.getSavedLocationFlow().collectAsState()
                val gpsLoading by compassViewModel.getGpsRefreshInProgressFlow().collectAsState()
                LocationPickerScreen(
                    viewModel = pickerViewModel,
                    savedLocation = savedLocation,
                    gpsLoading = gpsLoading,
                    onRequestGps = {
                        onRequestGpsFromPicker {
                            if (navController.currentDestination?.route == "location") navController.popBackStack()
                        }
                    },
                    onCitySelected = { city ->
                        onCancelGpsRequest()
                        compassViewModel.selectCity(city)
                        navController.popBackStack()
                    },
                    onMapPointConfirmed = { lat, lon ->
                        onCancelGpsRequest()
                        compassViewModel.selectMapPoint(lat, lon)
                        navController.popBackStack()
                    },
                    onManualCoordinatesConfirmed = { lat, lon ->
                        onCancelGpsRequest()
                        compassViewModel.selectManualCoordinates(lat, lon)
                        navController.popBackStack()
                    },
                    onClearLocation = {
                        onCancelGpsRequest()
                        compassViewModel.clearSavedLocation()
                        navController.popBackStack()
                    },
                    snackbarHostState = snackbarHostState,
                    onBackClick = { navController.popBackStack() },
                )
            }
            composable("settings") {
                SettingsScreen(
                    appViewModel = appViewModel,
                    compassViewModel = compassViewModel,
                    onBackClick = { navController.popBackStack() },
                    onLicenseClick = { navController.navigate("license") },
                    onThirdPartyLicensesClick = { navController.navigate("licenses") },
                )
            }
            composable("license") {
                val resources = LocalResources.current
                val licenseContent by
                    produceState(initialValue = "") {
                        value = withContext(Dispatchers.IO) { LicenseRepository.getAppLicenseContent(resources) }
                    }

                LicenseScreen(
                    state =
                        LicenseScreenState(
                            title = stringResource(R.string.license_name),
                            licenseContent = licenseContent,
                        ),
                    onBackClick = { navController.popBackStack() },
                )
            }
            composable("licenses") {
                val resources = LocalResources.current
                val libraryNames by
                    produceState(initialValue = emptyList()) {
                        value = withContext(Dispatchers.IO) { LicenseRepository.getThirdPartyLibraryNames(resources) }
                    }

                ThirdPartyLicensesScreen(
                    libraryNames = libraryNames,
                    onBackClick = { navController.popBackStack() },
                    onLibraryClick = { libraryName ->
                        navController.navigate("license/${Uri.encode(libraryName)}")
                    },
                )
            }
            composable("license/{libraryName}") { backStackEntry ->
                val libraryName = Uri.decode(backStackEntry.arguments?.getString("libraryName") ?: "")
                val resources = LocalResources.current
                val licenseContent by
                    produceState(initialValue = "", key1 = libraryName) {
                        value =
                            withContext(Dispatchers.IO) {
                                LicenseRepository.getThirdPartyLicenseContent(resources, libraryName)
                            }
                    }

                LicenseScreen(
                    state =
                        LicenseScreenState(
                            title = libraryName,
                            licenseContent = licenseContent,
                        ),
                    onBackClick = { navController.popBackStack() },
                )
            }
        }
    }
}
