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
package com.masticshell.android.qibla.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.masticshell.android.qibla.BuildConfig
import com.masticshell.android.qibla.R
import com.masticshell.android.qibla.data.AppNightMode
import com.masticshell.android.qibla.ui.ComposeAppViewModel
import com.masticshell.android.qibla.ui.IAppViewModel
import com.masticshell.android.qibla.ui.NavigateBackButton
import com.masticshell.android.qibla.ui.TestConstants
import com.masticshell.android.qibla.ui.compass.ComposeCompassViewModel
import com.masticshell.android.qibla.ui.compass.ICompassViewModel
import com.masticshell.android.qibla.ui.theme.AppTheme
import com.masticshell.android.qibla.ui.theme.LocalQiblaSemanticColors

private const val TAG = "SettingsScreen"
private const val AUTHOR_URL = "https://github.com/MasticShell"
private const val UPSTREAM_URL = "https://github.com/Kr0oked/Compass"
private const val SOURCE_CODE_URL = "https://github.com/MasticShell/Qibla"

/** Indents setting items so their text aligns with the section title next to the section icon. */
private val SettingItemIndent = 40.dp

@Composable
fun SettingsScreen(
    appViewModel: IAppViewModel = ComposeAppViewModel(),
    compassViewModel: ICompassViewModel = ComposeCompassViewModel(),
    onBackClick: () -> Unit = {},
    onLicenseClick: () -> Unit = {},
    onThirdPartyLicensesClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val trueNorth by compassViewModel.getTrueNorthFlow().collectAsState()
    val savedLocation by compassViewModel.getSavedLocationFlow().collectAsState()
    val hapticFeedback by compassViewModel.getHapticFeedbackFlow().collectAsState()
    val sightingMode by compassViewModel.getSightingModeFlow().collectAsState()
    val autoShowSensorStatusDialogEnabled by
        compassViewModel.getAutoShowSensorStatusDialogEnabledFlow().collectAsState()
    val showMagneticFieldStrength by compassViewModel.getShowMagneticFieldStrengthFlow().collectAsState()
    val nightMode by appViewModel.getNightModeFlow().collectAsState()

    var showNightModeDialog by rememberSaveable { mutableStateOf(false) }
    var showTrueNorthInfoDialog by rememberSaveable { mutableStateOf(false) }

    val isTrueNorthUnavailable = trueNorth && savedLocation == null
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = { NavigateBackButton(onClick = onBackClick) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
        ) {
            SettingsSection(
                title = stringResource(R.string.compass),
                iconResourceId = R.drawable.ic_explore,
            ) {
                TrueNorthSettingItem(
                    checked = trueNorth,
                    unavailable = isTrueNorthUnavailable,
                    onCheckedChange = compassViewModel::setTrueNorth,
                    onInfoClick = { showTrueNorthInfoDialog = true },
                )
                SwitchSettingItem(
                    title = stringResource(R.string.haptic_feedback),
                    summary = stringResource(R.string.haptic_feedback_summary),
                    checked = hapticFeedback,
                    onCheckedChange = compassViewModel::setHapticFeedback,
                )
                SwitchSettingItem(
                    title = stringResource(R.string.sighting_mode),
                    summary = stringResource(R.string.sighting_mode_summary),
                    checked = sightingMode,
                    onCheckedChange = compassViewModel::setSightingMode,
                )
                SwitchSettingItem(
                    title = stringResource(R.string.sensor_status_warnings),
                    summary = stringResource(R.string.sensor_status_warnings_summary),
                    checked = autoShowSensorStatusDialogEnabled,
                    onCheckedChange = compassViewModel::setAutoShowSensorStatusDialogEnabled,
                )
                SwitchSettingItem(
                    title = stringResource(R.string.magnetic_field_strength),
                    summary = stringResource(R.string.magnetic_field_strength_summary),
                    checked = showMagneticFieldStrength,
                    onCheckedChange = compassViewModel::setShowMagneticFieldStrength,
                )
            }

            HorizontalDivider()
            SettingsSection(
                title = stringResource(R.string.display),
                iconResourceId = R.drawable.ic_display_settings,
            ) {
                ClickableSettingItem(
                    title = stringResource(R.string.night_mode),
                    summary = stringResource(nightMode.labelResourceId),
                    onClick = { showNightModeDialog = true },
                )
            }

            HorizontalDivider()
            SettingsSection(
                title = stringResource(R.string.about),
                iconResourceId = R.drawable.ic_help,
            ) {
                ClickableSettingItem(
                    title = stringResource(R.string.author),
                    summary = stringResource(R.string.author_name),
                    onClick = { context.startActivitySafely(Intent(Intent.ACTION_VIEW, AUTHOR_URL.toUri())) },
                )
                ClickableSettingItem(
                    title = stringResource(R.string.based_on),
                    summary = stringResource(R.string.based_on_name),
                    onClick = { context.startActivitySafely(Intent(Intent.ACTION_VIEW, UPSTREAM_URL.toUri())) },
                )
                ClickableSettingItem(
                    title = stringResource(R.string.license),
                    summary = stringResource(R.string.license_name),
                    onClick = onLicenseClick,
                )
                ClickableSettingItem(
                    title = stringResource(R.string.third_party_licenses),
                    summary = stringResource(R.string.third_party_licenses_summary),
                    onClick = onThirdPartyLicensesClick,
                )
                ClickableSettingItem(
                    title = stringResource(R.string.source_code),
                    summary = stringResource(R.string.source_code_name),
                    onClick = { context.startActivitySafely(Intent(Intent.ACTION_VIEW, SOURCE_CODE_URL.toUri())) },
                )
                ListItem(
                    supportingContent = { Text(BuildConfig.VERSION_NAME) },
                    contentPadding = settingItemContentPadding(),
                ) {
                    Text(stringResource(R.string.version))
                }
            }
        }
    }

    if (showNightModeDialog) {
        NightModeDialog(
            viewModel = appViewModel,
            onDismiss = { showNightModeDialog = false },
        )
    }

    if (showTrueNorthInfoDialog) {
        AlertDialog(
            onDismissRequest = { showTrueNorthInfoDialog = false },
            icon = { Icon(painter = painterResource(R.drawable.ic_info), contentDescription = null) },
            title = { Text(stringResource(R.string.true_north_info_title)) },
            text = { Text(stringResource(R.string.true_north_info_message)) },
            confirmButton = {
                TextButton(
                    onClick = { showTrueNorthInfoDialog = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }
}

@Composable
private fun TrueNorthSettingItem(
    checked: Boolean,
    unavailable: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onInfoClick: () -> Unit,
) {
    val semanticColors = LocalQiblaSemanticColors.current

    ListItem(
        onClick = { onCheckedChange(!checked) },
        supportingContent = {
            Column {
                Text(stringResource(R.string.true_north_summary))
                if (unavailable) {
                    Text(
                        text = stringResource(R.string.true_north_unavailable),
                        color = semanticColors.warning,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors =
                    if (unavailable) {
                        SwitchDefaults.colors(
                            checkedTrackColor = semanticColors.warning,
                            checkedIconColor = semanticColors.warning,
                        )
                    } else {
                        SwitchDefaults.colors()
                    },
                thumbContent =
                    if (checked) {
                        {
                            Icon(
                                painter =
                                    painterResource(if (unavailable) R.drawable.ic_warning else R.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
            )
        },
        modifier =
            Modifier.semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            },
        contentPadding = settingItemContentPadding(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.true_north),
                color = if (unavailable) semanticColors.warning else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onInfoClick,
                modifier = Modifier.size(32.dp).testTag(TestConstants.TRUE_NORTH_INFO_BUTTON),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = stringResource(R.string.true_north_info_content_description),
                    tint = if (unavailable) semanticColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    iconResourceId: Int,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painter = painterResource(iconResourceId), contentDescription = null)
        ListItem {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    content()
}

@Composable
private fun settingItemContentPadding(): PaddingValues {
    val layoutDirection = LocalLayoutDirection.current
    val default = ListItemDefaults.ContentPadding
    return PaddingValues(
        start = default.calculateStartPadding(layoutDirection) + SettingItemIndent,
        top = default.calculateTopPadding(),
        end = default.calculateEndPadding(layoutDirection),
        bottom = default.calculateBottomPadding(),
    )
}

@Composable
private fun SwitchSettingItem(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        onClick = { onCheckedChange(!checked) },
        supportingContent = { Text(summary) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent =
                    if (checked) {
                        {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
            )
        },
        modifier =
            Modifier.semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            },
        contentPadding = settingItemContentPadding(),
    ) {
        Text(title)
    }
}

@Composable
private fun ClickableSettingItem(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    ListItem(
        onClick = onClick,
        supportingContent = { Text(summary) },
        contentPadding = settingItemContentPadding(),
    ) {
        Text(title)
    }
}

@Composable
private fun NightModeDialog(
    viewModel: IAppViewModel = ComposeAppViewModel(),
    onDismiss: () -> Unit = {},
) {
    val nightMode by viewModel.getNightModeFlow().collectAsState()

    SingleChoiceDialog(
        SingleChoiceDialogState(
            title = stringResource(R.string.night_mode),
            entries = AppNightMode.entries,
            currentValue = nightMode.preferenceValue,
        ),
        onValueSelected = { newValue ->
            viewModel.setNightMode(newValue)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}

private fun Context.startActivitySafely(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Log.d(TAG, "No activity found to handle intent: $intent")
    }
}

@Preview(name = "Settings TrueNorth Unavailable", widthDp = 412, heightDp = 892)
@Composable
private fun SettingsScreenPreview() {
    AppTheme {
        SettingsScreen(
            compassViewModel = ComposeCompassViewModel(trueNorth = true, savedLocation = null),
        )
    }
}
