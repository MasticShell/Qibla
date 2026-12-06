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

import android.content.res.Configuration
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.Azimuth
import com.masticshell.android.qibla.data.CompassReading
import com.masticshell.android.qibla.data.CompassRegime
import com.masticshell.android.qibla.data.GpsCandidateFix
import com.masticshell.android.qibla.data.GpsCheckState
import com.masticshell.android.qibla.data.LocationSource
import com.masticshell.android.qibla.data.QiblaReading
import com.masticshell.android.qibla.data.SavedLocation
import com.masticshell.android.qibla.ui.TestConstants
import com.masticshell.android.qibla.ui.theme.AppTheme
import com.masticshell.android.qibla.ui.theme.LocalQiblaSemanticColors
import kotlin.math.roundToInt

private val COMPACT_HEIGHT_BREAKPOINT = 480.dp

@Composable
fun CompassScreen(
    viewModel: ICompassViewModel,
    onSettingsClick: () -> Unit = {},
    onOpenLocationPicker: () -> Unit = {},
    onRefreshGps: () -> Unit = {},
    onRequestPreciseGps: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val shouldAutoShowSensorStatusDialog by viewModel.getShouldAutoShowSensorStatusDialogFlow().collectAsState()
    var showSensorStatusDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(shouldAutoShowSensorStatusDialog) {
        if (shouldAutoShowSensorStatusDialog) {
            showSensorStatusDialog = true
            viewModel.onSensorStatusDialogAutoShown()
        }
    }

    KeepScreenOnEffect()

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    ScreenOrientationLockedButton(viewModel = viewModel)
                    SensorStatusButton(viewModel = viewModel, onClick = { showSensorStatusDialog = true })
                    SettingsButton(onClick = onSettingsClick)
                },
            )
        },
    ) { padding ->
        CompassContent(
            viewModel = viewModel,
            padding = padding,
            onOpenLocationPicker = onOpenLocationPicker,
            onRefreshGps = onRefreshGps,
            onRequestPreciseGps = onRequestPreciseGps,
        )
    }

    if (showSensorStatusDialog) {
        SensorStatusDialog(
            viewModel = viewModel,
            onDismiss = { showSensorStatusDialog = false },
        )
    }
}

/**
 * Adaptive layout:
 * - Portrait / tall screens (`maxHeight >= 480.dp`): vertical [Column] with the unified top location pill, optional `<
 *   50 km` warning chip, full-weight [CompassDisplay], and centered `🕋 azimuth · distance` readout below.
 * - Compact-height landscape phones (`maxHeight < 480.dp`): two-column [Row] so the compass rose keeps a large,
 *   comfortable diameter beside the controls.
 */
@Composable
private fun CompassContent(
    viewModel: ICompassViewModel,
    padding: PaddingValues,
    onOpenLocationPicker: () -> Unit,
    onRefreshGps: () -> Unit,
    onRequestPreciseGps: () -> Unit,
) {
    val compassReading by viewModel.getCompassReadingFlow().collectAsState()
    val savedLocation by viewModel.getSavedLocationFlow().collectAsState()
    val qiblaReading by viewModel.getQiblaReadingFlow().collectAsState()
    val gpsCheckState by viewModel.getGpsCheckStateFlow().collectAsState()
    val gpsRefreshInProgress by viewModel.getGpsRefreshInProgressFlow().collectAsState()
    val showMagneticFieldStrength by viewModel.getShowMagneticFieldStrengthFlow().collectAsState()

    val isHintRegime = compassReading.regime == CompassRegime.HINT
    var frozenHeadingAzimuth by remember { mutableStateOf(compassReading.azimuth) }
    if (!isHintRegime) {
        frozenHeadingAzimuth =
            if (compassReading.regime == CompassRegime.SIGHTING) {
                compassReading.sightingBearing
            } else {
                compassReading.azimuth
            }
    }
    val displayedAzimuth = frozenHeadingAzimuth
    val headingAligned = qiblaReading?.takeUnless { it.isAtKaaba }?.isAligned == true && !isHintRegime
    val headingAlpha = if (isHintRegime) 0.28f else 1f
    val showNearMeccaBanner = qiblaReading?.isNearMeccaWithoutPreciseGps == true

    BoxWithConstraints(
        modifier =
            Modifier.fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .padding(dimensionResource(R.dimen.root_layout_padding)),
    ) {
        val isCompactHeight = maxHeight < COMPACT_HEIGHT_BREAKPOINT

        if (isCompactHeight) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    CompassDisplay(viewModel = viewModel, modifier = Modifier.fillMaxSize())
                    if (showMagneticFieldStrength) {
                        Box(modifier = Modifier.align(Alignment.TopEnd)) {
                            MagneticFieldStrengthReadout(viewModel = viewModel)
                        }
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(
                    modifier = Modifier.weight(0.85f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    QiblaLocationPill(
                        savedLocation = savedLocation,
                        gpsCheckState = gpsCheckState,
                        gpsRefreshInProgress = gpsRefreshInProgress,
                        onOpenLocationPicker = onOpenLocationPicker,
                        onRefreshGps = onRefreshGps,
                    )
                    if (showNearMeccaBanner) {
                        Spacer(modifier = Modifier.height(8.dp))
                        NearMeccaWarningBanner(onRequestPreciseGps = onRequestPreciseGps)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HeadingReadout(
                        azimuth = displayedAzimuth,
                        isAligned = headingAligned,
                        modifier = Modifier.alpha(headingAlpha),
                    )
                    qiblaReading?.let { reading ->
                        Spacer(modifier = Modifier.height(12.dp))
                        QiblaReadoutPill(qiblaReading = reading)
                    }
                }
            }
        } else {
            val reservedVertical = if (showNearMeccaBanner) 272.dp else 216.dp
            val compassDiameter = minOf(maxWidth, (maxHeight - reservedVertical).coerceAtLeast(180.dp))

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                QiblaLocationPill(
                    savedLocation = savedLocation,
                    gpsCheckState = gpsCheckState,
                    gpsRefreshInProgress = gpsRefreshInProgress,
                    onOpenLocationPicker = onOpenLocationPicker,
                    onRefreshGps = onRefreshGps,
                )

                if (showNearMeccaBanner) {
                    Spacer(modifier = Modifier.height(8.dp))
                    NearMeccaWarningBanner(
                        onRequestPreciseGps = onRequestPreciseGps,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.weight(0.55f))

                Box(modifier = Modifier.fillMaxWidth().height(compassDiameter), contentAlignment = Alignment.Center) {
                    CompassDisplay(
                        viewModel = viewModel,
                        modifier =
                            if (compassReading.regime == CompassRegime.SIGHTING) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier.size(compassDiameter)
                            },
                    )
                    if (showMagneticFieldStrength) {
                        Box(modifier = Modifier.align(Alignment.TopEnd)) {
                            MagneticFieldStrengthReadout(viewModel = viewModel)
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                HeadingReadout(
                    azimuth = displayedAzimuth,
                    isAligned = headingAligned,
                    modifier = Modifier.alpha(headingAlpha),
                )

                Spacer(modifier = Modifier.weight(1f))

                Box(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val reading = qiblaReading
                    if (reading != null) {
                        QiblaReadoutPill(qiblaReading = reading)
                    } else {
                        Spacer(modifier = Modifier.height(44.dp))
                    }
                }
            }
        }
    }
}

/**
 * Two-line heading readout (`119°` over `Sud-Est`) with optical centering on the numeric digits and tight kerning on
 * the hanging `°` symbol so the angle stays centered directly above the Qibla pill.
 */
@Composable
internal fun HeadingReadout(
    azimuth: Azimuth,
    isAligned: Boolean,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalQiblaSemanticColors.current
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val degreeColor = if (isAligned) semanticColors.aligned else onSurfaceColor
    val cardinalDirectionText = stringResource(azimuth.cardinalDirection.labelResourceId)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OpticalDegreesText(
            degrees = azimuth.roundedDegrees,
            color = degreeColor,
            style = MaterialTheme.typography.displaySmall,
        )
        Text(
            text = cardinalDirectionText,
            style = MaterialTheme.typography.titleLarge,
            color = onSurfaceColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun OpticalDegreesText(
    degrees: Int,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val accessibleText = stringResource(R.string.degrees, degrees)
    val degreeSymbolStyle = style.copy(fontSize = style.fontSize * 0.88f, lineHeight = style.lineHeight * 0.88f)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Layout(
            modifier = modifier.clearAndSetSemantics { contentDescription = accessibleText },
            content = {
                Text(
                    text = degrees.toString(),
                    style = style,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "°",
                    style = degreeSymbolStyle,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                )
            },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val digits = measurables[0].measure(loose)
            val symbol = measurables[1].measure(loose)
            // Pull ° snug against the digits to remove Roboto's visible left side-bearing at large sizes.
            val overlapPx = (symbol.width * 0.22f).roundToInt()
            val hangPx = (symbol.width - overlapPx).coerceAtLeast(0)
            // Symmetric padding keeps the digits themselves centered on the parent's vertical axis.
            val width = digits.width + hangPx * 2
            val height = maxOf(digits.height, symbol.height)
            layout(width, height) {
                digits.placeRelative(x = hangPx, y = 0)
                symbol.placeRelative(x = hangPx + digits.width - overlapPx, y = 0)
            }
        }
    }
}

@Composable
private fun QiblaReadoutPill(
    qiblaReading: QiblaReading,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalQiblaSemanticColors.current
    val highlighted = qiblaReading.isAtKaaba || qiblaReading.isAligned
    val containerColor =
        if (highlighted) semanticColors.alignedContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val textColor = if (highlighted) semanticColors.onAlignedContainer else MaterialTheme.colorScheme.onSurface
    val borderColor = if (highlighted) semanticColors.aligned else MaterialTheme.colorScheme.outlineVariant

    val text: String
    val a11y: String
    if (qiblaReading.isAtKaaba) {
        val atKaaba = stringResource(R.string.qibla_at_kaaba)
        text = "$KAABA_EMOJI  $atKaaba"
        a11y = atKaaba
    } else {
        val degText = stringResource(R.string.degrees, qiblaReading.trueAzimuth.roundedDegrees)
        val distText = formatQiblaDistance(qiblaReading.distanceMeters)
        val baseA11y = stringResource(R.string.qibla_readout_content_description, degText, distText)
        text = "$KAABA_EMOJI  $degText  ·  $distText"
        a11y =
            if (qiblaReading.isAligned) {
                "$baseA11y. ${stringResource(R.string.qibla_aligned_description)}"
            } else {
                baseA11y
            }
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = textColor,
        border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor),
        modifier = modifier.testTag(TestConstants.QIBLA_READOUT).semantics { contentDescription = a11y },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun KeepScreenOnEffect() {
    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ScreenOrientationLockedButton(viewModel: ICompassViewModel) {
    val screenOrientationLocked by viewModel.getScreenOrientationLocked().collectAsState()
    val iconResourceId = if (screenOrientationLocked) R.drawable.ic_mobile_rotate_lock else R.drawable.ic_mobile_rotate
    val label = stringResource(R.string.lock_screen_rotation)

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconToggleButton(
            checked = screenOrientationLocked,
            onCheckedChange = viewModel::setScreenOrientationLocked,
            shapes = IconButtonDefaults.toggleableShapes(),
        ) {
            Icon(painter = painterResource(iconResourceId), contentDescription = label)
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SensorStatusButton(
    viewModel: ICompassViewModel,
    onClick: () -> Unit,
) {
    val sensorAccuracy by viewModel.getSensorAccuracyFlow().collectAsState()
    val label = stringResource(R.string.sensor_status)

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.testTag(TestConstants.SENSOR_STATUS_BUTTON),
        ) {
            Icon(
                painter = painterResource(sensorAccuracy.iconResourceId),
                contentDescription = label,
                tint = sensorAccuracy.tintColor,
            )
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SettingsButton(onClick: () -> Unit) {
    val label = stringResource(R.string.settings)

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes()) {
            Icon(painter = painterResource(R.drawable.ic_settings), contentDescription = label)
        }
    }
}

private val previewLyon =
    SavedLocation(
        latitude = 45.7640,
        longitude = 4.8357,
        cityName = "Lyon",
        countryCode = "FR",
        offsetKm = null,
        source = LocationSource.CITY,
        accuracyMeters = null,
        isPreciseGps = false,
    )

@Preview(name = "Empty", widthDp = 412, heightDp = 892)
@Composable
private fun CompassScreenEmptyPreview() {
    AppTheme {
        CompassScreen(viewModel = ComposeCompassViewModel(compassReading = CompassReadingShowcase.ROSE))
    }
}

@Preview(name = "Aligned Green Light", widthDp = 412, heightDp = 892)
@Composable
private fun CompassScreenAlignedPreview() {
    AppTheme {
        CompassScreen(
            viewModel =
                ComposeCompassViewModel(
                    compassReading = CompassReading.INITIAL.copy(azimuth = Azimuth(118.4f), reliable = true),
                    savedLocation = previewLyon,
                ),
        )
    }
}

@Preview(name = "Discordant Orange Dark", widthDp = 412, heightDp = 892, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CompassScreenDiscordantDarkPreview() {
    AppTheme(darkTheme = true) {
        CompassScreen(
            viewModel =
                ComposeCompassViewModel(
                    compassReading = CompassReading.INITIAL.copy(azimuth = Azimuth(25f), reliable = true),
                    savedLocation = previewLyon,
                    gpsCheckState =
                        GpsCheckState.Discordant(
                            candidate = GpsCandidateFix(48.8566, 2.3522, 15f, true, 0L),
                            distanceKm = 392.0,
                            qiblaDeltaDegrees = 0.8f,
                        ),
                ),
        )
    }
}

@Preview(name = "Near Mecca Warning", widthDp = 412, heightDp = 892)
@Composable
private fun CompassScreenNearMeccaPreview() {
    AppTheme {
        CompassScreen(
            viewModel =
                ComposeCompassViewModel(
                    compassReading = CompassReading.INITIAL.copy(azimuth = Azimuth(10f), reliable = true),
                    savedLocation =
                        SavedLocation(
                            latitude = 21.48,
                            longitude = 39.55,
                            cityName = "Bahrah",
                            countryCode = "SA",
                            offsetKm = 4,
                            source = LocationSource.GPS,
                            accuracyMeters = 1_500f,
                            isPreciseGps = false,
                        ),
                ),
        )
    }
}

@Preview(name = "Sighting Off-Screen", widthDp = 412, heightDp = 892)
@Composable
private fun CompassScreenSightingPreview() {
    AppTheme {
        CompassScreen(
            viewModel =
                ComposeCompassViewModel(
                    compassReading =
                        CompassReading.INITIAL.copy(
                            sightingBearing = Azimuth(20f),
                            tilt = 90f,
                            regime = CompassRegime.SIGHTING,
                            reliable = true,
                        ),
                    savedLocation = previewLyon,
                ),
        )
    }
}

@Preview(name = "Compact Landscape", widthDp = 800, heightDp = 360)
@Composable
private fun CompassScreenLandscapePreview() {
    AppTheme {
        CompassScreen(
            viewModel =
                ComposeCompassViewModel(
                    compassReading = CompassReading.INITIAL.copy(azimuth = Azimuth(40f), reliable = true),
                    savedLocation = previewLyon,
                ),
        )
    }
}
