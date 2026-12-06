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
package com.masticshell.android.qibla

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.RequiresPermission
import androidx.compose.material3.SnackbarHostState
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.masticshell.android.qibla.data.AppError
import com.masticshell.android.qibla.data.DisplayRotation
import com.masticshell.android.qibla.data.LocationSource
import com.masticshell.android.qibla.data.RotationVector
import com.masticshell.android.qibla.data.SavedLocation
import com.masticshell.android.qibla.data.SensorAccuracy
import com.masticshell.android.qibla.settings.SettingsRepository
import com.masticshell.android.qibla.ui.AppViewModel
import com.masticshell.android.qibla.ui.MainContent
import com.masticshell.android.qibla.ui.compass.CompassViewModel
import com.masticshell.android.qibla.ui.location.LocationPickerViewModel
import com.masticshell.android.qibla.util.LocationProviderSelector
import com.masticshell.android.qibla.util.MathUtils
import com.masticshell.android.qibla.util.QiblaCalculator
import dagger.hilt.android.AndroidEntryPoint
import jakarta.inject.Inject
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "MainActivity"
private const val STATE_PENDING_PERMISSION_MODE = "pending_permission_mode"
const val OPTION_INSTRUMENTED_TEST = "OPTION_INSTRUMENTED_TEST"

private val GPS_TIMEOUT = 15.seconds
private val LAST_KNOWN_MAX_AGE_MILLIS = 24.hours.inWholeMilliseconds

private enum class GpsRequestMode {
    INITIAL_AUTO,
    SILENT_COMPARE,
    EXPLICIT_APPLY,
    EXPLICIT_PRECISE_APPLY,
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()
    internal val compassViewModel: CompassViewModel by viewModels()
    private val locationPickerViewModel: LocationPickerViewModel by viewModels()
    private val snackbarHostState = SnackbarHostState()
    private val accessLocationPermissionRequest = registerAccessLocationPermissionRequest()

    @Inject lateinit var settingsRepository: SettingsRepository

    private var sensorManager: SensorManager? = null
    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null
    private var locationTimeoutJob: Job? = null
    private var pendingPermissionMode: GpsRequestMode? = null
    private var activeRequestMode: GpsRequestMode? = null
    private var onExplicitGpsAppliedCallback: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingPermissionMode =
            savedInstanceState?.getString(STATE_PENDING_PERMISSION_MODE)?.let { name ->
                runCatching { GpsRequestMode.valueOf(name) }.getOrNull()
            }
        enableEdgeToEdge()
        setContent {
            MainContent(
                appViewModel = appViewModel,
                compassViewModel = compassViewModel,
                locationPickerViewModel = locationPickerViewModel,
                snackbarHostState = snackbarHostState,
                onCancelGpsRequest = ::cancelPendingGpsRequest,
                onRefreshGps = ::handleRefreshPillClick,
                onRequestGpsFromPicker = { onSuccess ->
                    onExplicitGpsAppliedCallback = onSuccess
                    startExplicitGpsRequest(requirePrecise = false)
                },
                onRequestPreciseGps = {
                    onExplicitGpsAppliedCallback = null
                    handlePreciseGpsUpgradeClick()
                },
            )
        }

        sensorManager = getSystemService(SensorManager::class.java)
        locationManager = getSystemService(LocationManager::class.java)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (intent.getBooleanExtra(OPTION_INSTRUMENTED_TEST, false)) return@repeatOnLifecycle
                // Wait for persisted DataStore location before deciding initial auto-GPS vs silent comparison.
                compassViewModel.getLocationLoadedFlow().first { it }
                val saved = compassViewModel.getSavedLocationFlow().value
                if (saved == null) {
                    if (compassViewModel.consumeInitialGpsRequest()) {
                        handleInitialAutoGps()
                    }
                } else {
                    startSilentDriftCheck()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingPermissionMode?.let { outState.putString(STATE_PENDING_PERMISSION_MODE, it.name) }
    }

    override fun onResume() {
        super.onResume()
        if (!intent.getBooleanExtra(OPTION_INSTRUMENTED_TEST, false)) {
            registerSensorListener()
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(compassSensorEventListener)
        stopLocationUpdates()
    }

    @Deprecated("Deprecated in Java")
    override fun onTrimMemory(level: Int) {
        @Suppress("DEPRECATION") super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            compassViewModel.clearGeoSearchCache()
        }
    }

    private fun registerSensorListener() {
        val sensorManager =
            sensorManager
                ?: run {
                    Log.w(TAG, "SensorManager not present")
                    showErrorDialog(AppError.SENSOR_MANAGER_NOT_PRESENT)
                    return
                }

        val rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotationVectorSensor != null) {
            val success =
                sensorManager.registerListener(
                    compassSensorEventListener,
                    rotationVectorSensor,
                    SensorManager.SENSOR_DELAY_FASTEST,
                )
            if (!success) {
                Log.w(TAG, "Could not enable rotation vector sensor")
                showErrorDialog(AppError.ROTATION_VECTOR_SENSOR_FAILED)
            }
        } else {
            Log.w(TAG, "Rotation vector sensor not available")
            showErrorDialog(AppError.ROTATION_VECTOR_SENSOR_NOT_AVAILABLE)
        }

        val magneticFieldSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (magneticFieldSensor != null) {
            val success =
                sensorManager.registerListener(
                    compassSensorEventListener,
                    magneticFieldSensor,
                    SensorManager.SENSOR_DELAY_NORMAL,
                )
            if (!success) {
                Log.w(TAG, "Could not enable magnetic field sensor")
                showErrorDialog(AppError.MAGNETIC_FIELD_SENSOR_FAILED)
            }
        } else {
            Log.w(TAG, "Magnetic field sensor not available")
            showErrorDialog(AppError.MAGNETIC_FIELD_SENSOR_NOT_AVAILABLE)
        }
    }

    private fun setSensorAccuracy(accuracy: Int) {
        val sensorAccuracy =
            when (accuracy) {
                SensorManager.SENSOR_STATUS_NO_CONTACT -> SensorAccuracy.NO_CONTACT
                SensorManager.SENSOR_STATUS_UNRELIABLE -> SensorAccuracy.UNRELIABLE
                SensorManager.SENSOR_STATUS_ACCURACY_LOW -> SensorAccuracy.LOW
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> SensorAccuracy.MEDIUM
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> SensorAccuracy.HIGH
                else -> SensorAccuracy.NO_CONTACT
            }
        compassViewModel.setSensorAccuracy(sensorAccuracy)
    }

    private fun updateDeviceRotation(event: SensorEvent) {
        val rotationVector = RotationVector(event.values[0], event.values[1], event.values[2])
        val rotationMatrix = MathUtils.remappedRotationMatrix(rotationVector, getDisplayRotation())
        compassViewModel.setDeviceRotation(rotationMatrix)
    }

    private fun updateMagneticField(event: SensorEvent) {
        compassViewModel.setMagneticField(event.values.copyOf(3))
    }

    @Suppress("DEPRECATION")
    private fun getDisplayRotation(): DisplayRotation {
        val rotation =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.rotation ?: Surface.ROTATION_0
            } else {
                windowManager.defaultDisplay.rotation
            }
        return when (rotation) {
            Surface.ROTATION_90 -> DisplayRotation.ROTATION_90
            Surface.ROTATION_180 -> DisplayRotation.ROTATION_180
            Surface.ROTATION_270 -> DisplayRotation.ROTATION_270
            else -> DisplayRotation.ROTATION_0
        }
    }

    private suspend fun handleInitialAutoGps() {
        if (hasAnyLocationPermission()) {
            requestOneShotLocation(GpsRequestMode.INITIAL_AUTO)
        } else {
            requestPermissionFlow(GpsRequestMode.INITIAL_AUTO)
        }
    }

    private fun startSilentDriftCheck() {
        if (activeRequestMode != null) return
        if (!hasAnyLocationPermission()) return
        val lm = locationManager ?: return
        if (!LocationManagerCompat.isLocationEnabled(lm)) return
        requestOneShotLocation(GpsRequestMode.SILENT_COMPARE)
    }

    private fun handleRefreshPillClick() {
        onExplicitGpsAppliedCallback = null
        if (compassViewModel.applyCachedDiscordantFixIfFresh()) return
        startExplicitGpsRequest(requirePrecise = false)
    }

    private fun handlePreciseGpsUpgradeClick() {
        if (isGranted(ACCESS_FINE_LOCATION)) {
            startExplicitGpsRequest(requirePrecise = true)
            return
        }
        lifecycleScope.launch {
            val neverRequested = !settingsRepository.getAccessLocationPermissionRequested().first()
            val canAskAgain =
                ActivityCompat.shouldShowRequestPermissionRationale(this@MainActivity, ACCESS_FINE_LOCATION) ||
                    neverRequested
            if (canAskAgain) {
                pendingPermissionMode = GpsRequestMode.EXPLICIT_PRECISE_APPLY
                accessLocationPermissionRequest.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
            } else {
                // Permanently downgraded to approximate or denied: open system app settings
                val intent =
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                runCatching { startActivity(intent) }
            }
        }
    }

    private fun startExplicitGpsRequest(requirePrecise: Boolean) {
        val mode = if (requirePrecise) GpsRequestMode.EXPLICIT_PRECISE_APPLY else GpsRequestMode.EXPLICIT_APPLY
        if (hasAnyLocationPermission() && (!requirePrecise || isGranted(ACCESS_FINE_LOCATION))) {
            requestOneShotLocation(mode)
        } else {
            lifecycleScope.launch { requestPermissionFlow(mode) }
        }
    }

    private suspend fun requestPermissionFlow(mode: GpsRequestMode) {
        pendingPermissionMode = mode
        val neverRequested = !settingsRepository.getAccessLocationPermissionRequested().first()
        val shouldShowRationale =
            neverRequested &&
                (ActivityCompat.shouldShowRequestPermissionRationale(this, ACCESS_COARSE_LOCATION) ||
                    ActivityCompat.shouldShowRequestPermissionRationale(this, ACCESS_FINE_LOCATION))
        if (shouldShowRationale) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.access_location_permission_rationale_title)
                .setMessage(R.string.access_location_permission_rationale_message)
                .setCancelable(false)
                .setPositiveButton(R.string.ok) { dialog, _ ->
                    accessLocationPermissionRequest.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
                    dialog.dismiss()
                }
                .setNegativeButton(R.string.no_thanks) { dialog, _ ->
                    onPermissionDenied(mode)
                    dialog.dismiss()
                }
                .show()
        } else {
            accessLocationPermissionRequest.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
        }
    }

    private fun registerAccessLocationPermissionRequest() =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val mode = pendingPermissionMode ?: GpsRequestMode.EXPLICIT_APPLY
            pendingPermissionMode = null
            lifecycleScope.launch { settingsRepository.setAccessLocationPermissionRequested(true) }
            val granted =
                if (mode == GpsRequestMode.EXPLICIT_PRECISE_APPLY) {
                    permissions[ACCESS_FINE_LOCATION] == true
                } else {
                    permissions.values.any { it }
                }
            if (granted) {
                requestOneShotLocation(mode)
            } else {
                onPermissionDenied(mode)
            }
        }

    private fun onPermissionDenied(mode: GpsRequestMode) {
        lifecycleScope.launch { settingsRepository.setAccessLocationPermissionRequested(true) }
        onExplicitGpsAppliedCallback = null
        if (mode == GpsRequestMode.EXPLICIT_APPLY || mode == GpsRequestMode.EXPLICIT_PRECISE_APPLY) {
            compassViewModel.onExplicitGpsFailure()
            showGpsErrorSnackbar()
        } else {
            compassViewModel.onSilentGpsFinishedWithoutFix()
        }
    }

    private fun hasAnyLocationPermission(): Boolean =
        isGranted(ACCESS_COARSE_LOCATION) || isGranted(ACCESS_FINE_LOCATION)

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PERMISSION_GRANTED

    private fun requestOneShotLocation(mode: GpsRequestMode) {
        if (intent.getBooleanExtra(OPTION_INSTRUMENTED_TEST, false)) return
        val lm =
            locationManager
                ?: run {
                    handleGpsFailure(mode)
                    return
                }

        stopLocationUpdates()

        if (
            ContextCompat.checkSelfPermission(this, ACCESS_COARSE_LOCATION) != PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, ACCESS_FINE_LOCATION) != PERMISSION_GRANTED
        ) {
            handleGpsFailure(mode)
            return
        }
        val fineGranted = isGranted(ACCESS_FINE_LOCATION)
        val coarseGranted = isGranted(ACCESS_COARSE_LOCATION)

        if (!LocationManagerCompat.isLocationEnabled(lm)) {
            handleGpsFailure(mode)
            return
        }

        val providers =
            LocationProviderSelector.select(
                sdkInt = Build.VERSION.SDK_INT,
                fineGranted = fineGranted,
                coarseGranted = coarseGranted,
                enabledProviders = lm.getProviders(true),
            )
        if (providers.isEmpty()) {
            handleGpsFailure(mode)
            return
        }

        val isExplicit = mode == GpsRequestMode.EXPLICIT_APPLY || mode == GpsRequestMode.EXPLICIT_PRECISE_APPLY
        activeRequestMode = mode
        compassViewModel.setGpsLoading(explicit = isExplicit || mode == GpsRequestMode.INITIAL_AUTO)

        var appliedAnyFix = false
        if (mode == GpsRequestMode.INITIAL_AUTO) {
            val cached = findFreshLastKnownLocation(lm, providers)
            if (cached != null) {
                appliedAnyFix = true
                compassViewModel.applyGpsFix(
                    latitude = cached.latitude,
                    longitude = cached.longitude,
                    accuracyMeters = cached.accuracyOrNull(),
                    fineGranted = fineGranted,
                    stillRefining = true,
                )
            }
        }

        val listener =
            object : LocationListenerCompat {
                private val activeProviders = providers.toMutableSet()

                override fun onLocationChanged(location: Location) {
                    val acc = location.accuracyOrNull()
                    val isPrecise = fineGranted && acc != null && acc <= SavedLocation.PRECISE_GPS_MAX_ACCURACY_METERS
                    val nearMecca =
                        QiblaCalculator.calculate(location.latitude, location.longitude).distanceMeters <
                            QiblaCalculator.NEAR_MECCA_WARNING_METERS

                    when (mode) {
                        GpsRequestMode.SILENT_COMPARE -> {
                            compassViewModel.onSilentGpsFix(location.latitude, location.longitude, acc, fineGranted)
                            if (isPrecise || !fineGranted || !nearMecca) {
                                stopLocationUpdates()
                            }
                        }

                        GpsRequestMode.INITIAL_AUTO,
                        GpsRequestMode.EXPLICIT_APPLY,
                        GpsRequestMode.EXPLICIT_PRECISE_APPLY -> {
                            // Never let a late initial auto-GPS fix overwrite a manual city/map/coordinate pick.
                            val existingSource = compassViewModel.getSavedLocationFlow().value?.source
                            if (
                                mode == GpsRequestMode.INITIAL_AUTO &&
                                    existingSource != null &&
                                    existingSource != LocationSource.GPS
                            ) {
                                stopLocationUpdates()
                                return
                            }
                            val keepWaitingForPrecise =
                                fineGranted &&
                                    !isPrecise &&
                                    (nearMecca || mode == GpsRequestMode.EXPLICIT_PRECISE_APPLY)
                            appliedAnyFix = true
                            compassViewModel.applyGpsFix(
                                latitude = location.latitude,
                                longitude = location.longitude,
                                accuracyMeters = acc,
                                fineGranted = fineGranted,
                                stillRefining = keepWaitingForPrecise,
                            )
                            onExplicitGpsAppliedCallback?.invoke()
                            onExplicitGpsAppliedCallback = null
                            if (!keepWaitingForPrecise) {
                                stopLocationUpdates()
                            }
                        }
                    }
                }

                override fun onProviderDisabled(provider: String) {
                    activeProviders.remove(provider)
                    if (activeProviders.isEmpty()) {
                        stopLocationUpdates()
                        if (!appliedAnyFix) handleGpsFailure(mode)
                    }
                }
            }

        locationListener = listener
        try {
            providers.forEach { lm.requestLocationUpdates(it, 0L, 0f, listener, Looper.getMainLooper()) }
        } catch (se: SecurityException) {
            Log.w(TAG, "Location permission revoked during request", se)
            stopLocationUpdates()
            handleGpsFailure(mode)
            return
        }

        locationTimeoutJob = lifecycleScope.launch {
            delay(GPS_TIMEOUT)
            stopLocationUpdates()
            if (!appliedAnyFix) {
                handleGpsFailure(mode)
            } else {
                compassViewModel.stopGpsRefreshIndicator()
            }
        }
    }

    @RequiresPermission(anyOf = [ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION])
    private fun findFreshLastKnownLocation(lm: LocationManager, providers: List<String>): Location? {
        val now = System.currentTimeMillis()
        return providers
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { it.time > 0L && (now - it.time) in 0L..LAST_KNOWN_MAX_AGE_MILLIS }
            .maxByOrNull { it.time }
    }

    private fun handleGpsFailure(mode: GpsRequestMode) {
        onExplicitGpsAppliedCallback = null
        when (mode) {
            GpsRequestMode.EXPLICIT_APPLY,
            GpsRequestMode.EXPLICIT_PRECISE_APPLY -> {
                compassViewModel.onExplicitGpsFailure()
                showGpsErrorSnackbar()
            }
            GpsRequestMode.INITIAL_AUTO,
            GpsRequestMode.SILENT_COMPARE -> {
                compassViewModel.onSilentGpsFinishedWithoutFix()
            }
        }
    }

    private fun cancelPendingGpsRequest() {
        onExplicitGpsAppliedCallback = null
        stopLocationUpdates()
    }

    private fun showGpsErrorSnackbar() {
        val message = getString(R.string.location_gps_failed)
        lifecycleScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    private fun stopLocationUpdates() {
        activeRequestMode = null
        locationTimeoutJob?.cancel()
        locationTimeoutJob = null
        locationListener?.let { locationManager?.removeUpdates(it) }
        locationListener = null
        compassViewModel.stopGpsRefreshIndicator()
    }

    private fun showErrorDialog(appError: AppError) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.error)
            .setIcon(R.drawable.ic_error)
            .setMessage(getString(R.string.error_message, getString(appError.messageId), appError.name))
            .setPositiveButton(R.string.ok) { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private val compassSensorEventListener =
        object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                    setSensorAccuracy(accuracy)
                }
            }

            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> updateDeviceRotation(event)
                    Sensor.TYPE_MAGNETIC_FIELD -> updateMagneticField(event)
                }
            }
        }
}

private fun Location.accuracyOrNull(): Float? =
    if (hasAccuracy() && accuracy.isFinite() && accuracy >= 0f) accuracy else null
