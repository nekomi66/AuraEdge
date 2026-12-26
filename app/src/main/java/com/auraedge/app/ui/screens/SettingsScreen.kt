package com.auraedge.app.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.auraedge.app.BuildConfig
import com.auraedge.app.R
import com.auraedge.app.model.AppUiConfig
import com.auraedge.app.model.ChimePreset
import com.auraedge.app.model.EdgeConfig
import com.auraedge.app.model.ThemeMode
import com.auraedge.app.render.AuraGlowSurface
import com.auraedge.app.service.InstalledAssistant
import com.auraedge.app.ui.components.AuraCard
import com.auraedge.app.ui.components.AuraSliderRow
import com.auraedge.app.ui.components.AuraSwitchRow
import com.auraedge.app.ui.components.CardDivider
import com.auraedge.app.ui.components.SectionHeader
import com.auraedge.app.ui.components.SegmentedPillRow
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    edgeConfig: EdgeConfig,
    uiConfig: AppUiConfig,
    isServiceConnected: Boolean,
    isServiceEnabledInSettings: Boolean,
    isBatteryIgnored: Boolean,
    installedAssistants: List<InstalledAssistant>,
    isChinese: Boolean,
    onUpdateEdge: ((EdgeConfig) -> EdgeConfig) -> Unit,
    onUpdateUi: ((AppUiConfig) -> AppUiConfig) -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenAutoStart: () -> Unit,
    onPreviewChime: (ChimePreset) -> Unit,
    onPickCustomAudio: () -> Unit,
    onResetAll: () -> Unit
) {
    var showResetDialog by remember { mutableStateOf(false) }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.dialog_reset_title)) },
            text = { Text(stringResource(R.string.dialog_reset_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    onResetAll()
                }) {
                    Text(stringResource(R.string.action_reset), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Permissions & Touch-Through
        item {
            SectionHeader(
                title = stringResource(R.string.section_permissions),
                icon = Icons.Rounded.Security
            )
            AuraCard {
                AuraSwitchRow(
                    title = stringResource(R.string.label_service_enabled),
                    subtitle = stringResource(R.string.label_service_enabled_desc),
                    checked = edgeConfig.enabled,
                    onCheckedChange = { checked -> onUpdateEdge { it.copy(enabled = checked) } },
                    leadingIcon = Icons.Rounded.AccessibilityNew
                )
                CardDivider()
                AuraSwitchRow(
                    title = stringResource(R.string.label_touch_passthrough),
                    subtitle = stringResource(R.string.label_touch_passthrough_desc),
                    checked = edgeConfig.touchPassthroughSafe,
                    onCheckedChange = { checked -> onUpdateEdge { it.copy(touchPassthroughSafe = checked) } },
                    leadingIcon = Icons.Rounded.TouchApp
                )
                CardDivider()
                ActionSettingRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = stringResource(R.string.label_accessibility),
                    subtitle = when {
                        isServiceConnected -> stringResource(R.string.status_ready)
                        isServiceEnabledInSettings -> stringResource(R.string.status_connecting)
                        else -> stringResource(R.string.status_disabled)
                    },
                    actionLabel = stringResource(R.string.action_open),
                    onClick = onOpenAccessibility
                )
                CardDivider()
                ActionSettingRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = stringResource(R.string.label_battery),
                    subtitle = if (isBatteryIgnored) stringResource(R.string.battery_ignored)
                    else stringResource(R.string.battery_restricted),
                    actionLabel = stringResource(R.string.action_open),
                    onClick = onOpenBattery
                )
                CardDivider()
                ActionSettingRow(
                    icon = Icons.Rounded.RocketLaunch,
                    title = stringResource(R.string.label_autostart),
                    subtitle = stringResource(R.string.label_autostart_desc),
                    actionLabel = stringResource(R.string.action_open),
                    onClick = onOpenAutoStart
                )
            }
        }

        // Activation Chime
        item {
            SectionHeader(
                title = stringResource(R.string.section_sound),
                icon = Icons.AutoMirrored.Rounded.VolumeUp
            )
            AuraCard {
                AuraSwitchRow(
                    title = stringResource(R.string.label_sound_enable),
                    subtitle = stringResource(R.string.label_sound_enable_desc),
                    checked = edgeConfig.soundEnabled,
                    onCheckedChange = { checked -> onUpdateEdge { it.copy(soundEnabled = checked) } },
                    leadingIcon = Icons.Rounded.MusicNote
                )
                CardDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChimePreset.entries.forEach { preset ->
                        val selected = edgeConfig.chimePreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateEdge { it.copy(chimePreset = preset) }
                                onPreviewChime(preset)
                            },
                            label = { Text(preset.localizedLabel(isChinese)) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_sound_custom),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (edgeConfig.customSoundName.isBlank()) {
                                stringResource(R.string.sound_custom_none)
                            } else {
                                stringResource(R.string.sound_custom_using, edgeConfig.customSoundName)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onPreviewChime(edgeConfig.chimePreset) }) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.action_preview_sound)
                        )
                    }
                    FilledTonalButton(onClick = onPickCustomAudio) {
                        Text(stringResource(R.string.action_choose_file))
                    }
                }
                CardDivider()
                AuraSliderRow(
                    label = stringResource(R.string.label_sound_delay),
                    valueText = "${edgeConfig.soundDelayMs} ms",
                    value = edgeConfig.soundDelayMs.toFloat(),
                    valueRange = 0f..250f,
                    onValueChange = { v ->
                        onUpdateEdge { it.copy(soundDelayMs = (v / 10f).roundToInt() * 10) }
                    }
                )
            }
        }

        // Voice Assistant Detection
        item {
            SectionHeader(
                title = stringResource(R.string.section_assistant),
                icon = Icons.Rounded.RecordVoiceOver
            )
            AuraCard {
                Text(
                    text = stringResource(R.string.label_preferred_assistant),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = edgeConfig.preferredAssistantPackage.isBlank(),
                        onClick = { onUpdateEdge { it.copy(preferredAssistantPackage = "") } },
                        label = { Text(stringResource(R.string.assistant_auto_detect)) }
                    )
                    installedAssistants.forEach { assistant ->
                        FilterChip(
                            selected = edgeConfig.preferredAssistantPackage == assistant.packageName,
                            onClick = {
                                onUpdateEdge { it.copy(preferredAssistantPackage = assistant.packageName) }
                            },
                            label = { Text(assistant.label) }
                        )
                    }
                }
                CardDivider()
                OutlinedTextField(
                    value = edgeConfig.customAssistantPackage,
                    onValueChange = { value ->
                        onUpdateEdge { it.copy(customAssistantPackage = value.trim()) }
                    },
                    label = { Text(stringResource(R.string.label_custom_pkg)) },
                    placeholder = { Text(stringResource(R.string.label_custom_pkg_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // App Appearance
        item {
            SectionHeader(
                title = stringResource(R.string.section_appearance),
                icon = Icons.Rounded.ColorLens
            )
            AuraCard {
                SegmentedPillRow(
                    options = listOf(
                        ThemeMode.DARK to stringResource(R.string.theme_dark),
                        ThemeMode.LIGHT to stringResource(R.string.theme_light),
                        ThemeMode.SYSTEM to stringResource(R.string.theme_system)
                    ),
                    selected = uiConfig.themeMode,
                    onSelect = { mode -> onUpdateUi { it.copy(themeMode = mode) } }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    CardDivider()
                    AuraSwitchRow(
                        title = stringResource(R.string.label_dynamic_color),
                        subtitle = stringResource(R.string.label_dynamic_color_desc),
                        checked = uiConfig.dynamicColor,
                        onCheckedChange = { checked -> onUpdateUi { it.copy(dynamicColor = checked) } },
                        leadingIcon = Icons.Rounded.ColorLens
                    )
                }
            }
        }

        // Open Source & Reset
        item {
            SectionHeader(
                title = stringResource(R.string.section_about),
                icon = Icons.Rounded.Info
            )
            AuraCard {
                Text(
                    text = if (isChinese) {
                        "AuraEdge v${BuildConfig.VERSION_NAME} · GNU GPL-3.0 开源协议"
                    } else {
                        "AuraEdge v${BuildConfig.VERSION_NAME} · GNU GPL-3.0 License"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${stringResource(R.string.label_engine)}: ${AuraGlowSurface.activeEngineLabel()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CardDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showResetDialog = true }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_reset),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = stringResource(R.string.label_reset_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { showResetDialog = true }) {
                        Text(stringResource(R.string.action_reset))
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ActionSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        FilledTonalButton(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}
