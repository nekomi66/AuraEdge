package com.auraedge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auraedge.app.R
import com.auraedge.app.model.EdgeConfig
import com.auraedge.app.model.IntroStyle
import com.auraedge.app.model.OriginEdge
import com.auraedge.app.ui.components.AuraCard
import com.auraedge.app.ui.components.AuraSliderRow
import com.auraedge.app.ui.components.AuraSwitchRow
import com.auraedge.app.ui.components.CardDivider
import com.auraedge.app.ui.components.LivePreviewStage
import com.auraedge.app.ui.components.PaletteCarousel
import com.auraedge.app.ui.components.SectionHeader
import com.auraedge.app.ui.components.SegmentedPillRow
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GlowScreen(
    config: EdgeConfig,
    isServiceConnected: Boolean,
    isServiceEnabledInSettings: Boolean,
    isOverlayActive: Boolean,
    isChinese: Boolean,
    onUpdateConfig: ((EdgeConfig) -> EdgeConfig) -> Unit,
    onRequestMicToggle: (Boolean) -> Unit,
    onOpenAccessibility: () -> Unit,
    onTriggerDemo: () -> Unit,
    onDismissOverlay: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Service Status Pill
        item {
            val statusColor = when {
                isServiceConnected -> Color(0xFF32D74B)
                isServiceEnabledInSettings -> Color(0xFFFFD60A)
                else -> MaterialTheme.colorScheme.error
            }
            val statusText = when {
                isServiceConnected -> stringResource(R.string.status_ready)
                isServiceEnabledInSettings -> stringResource(R.string.status_connecting)
                else -> stringResource(R.string.status_disabled)
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = !isServiceConnected, onClick = onOpenAccessibility)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isServiceConnected) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.touch_test_badge),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Live Interactive GPU Preview Stage + Action Buttons
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LivePreviewStage(config = config)
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(0.86f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onTriggerDemo,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_demo),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    if (isOverlayActive) {
                        FilledTonalButton(
                            onClick = onDismissOverlay,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_stop),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Color Palette Section
        item {
            SectionHeader(
                title = stringResource(R.string.section_palette),
                icon = Icons.Rounded.Palette
            )
            PaletteCarousel(
                selectedKey = config.paletteKey,
                isChinese = isChinese,
                onSelect = { pal -> onUpdateConfig { it.copy(paletteKey = pal.key) } }
            )
        }

        // Entrance Animation Section
        item {
            SectionHeader(
                title = stringResource(R.string.section_intro),
                icon = Icons.Rounded.AutoAwesome
            )
            AuraCard {
                SegmentedPillRow(
                    options = listOf(
                        IntroStyle.EXTEND to stringResource(R.string.intro_extend),
                        IntroStyle.FADE to stringResource(R.string.intro_fade),
                        IntroStyle.ORBIT to stringResource(R.string.intro_orbit)
                    ),
                    selected = config.introStyle,
                    onSelect = { style -> onUpdateConfig { it.copy(introStyle = style) } }
                )
                Spacer(modifier = Modifier.height(10.dp))
                val desc = when (config.introStyle) {
                    IntroStyle.EXTEND -> stringResource(R.string.intro_extend_desc)
                    IntroStyle.FADE -> stringResource(R.string.intro_fade_desc)
                    IntroStyle.ORBIT -> stringResource(R.string.intro_orbit_desc)
                }
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CardDivider()
                AuraSliderRow(
                    label = stringResource(R.string.label_wave_strength),
                    valueText = "${(config.waveStrength * 100f).roundToInt()}%",
                    value = config.waveStrength,
                    valueRange = 0f..1.6f,
                    onValueChange = { v -> onUpdateConfig { it.copy(waveStrength = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_film_vivid),
                    valueText = "${(config.filmVivid * 100f).roundToInt()}%",
                    value = config.filmVivid,
                    valueRange = 0.5f..1.7f,
                    onValueChange = { v -> onUpdateConfig { it.copy(filmVivid = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_wave_duration),
                    valueText = String.format(Locale.US, "%.2fs", config.waveDurationSec),
                    value = config.waveDurationSec,
                    valueRange = 0.45f..2.6f,
                    onValueChange = { v -> onUpdateConfig { it.copy(waveDurationSec = v) } }
                )
            }
        }

        // Origin & Geometry Section
        item {
            SectionHeader(
                title = stringResource(R.string.section_origin),
                icon = Icons.Rounded.RadioButtonChecked
            )
            AuraCard {
                SegmentedPillRow(
                    options = listOf(
                        OriginEdge.AUTO to stringResource(R.string.origin_auto),
                        OriginEdge.RIGHT to stringResource(R.string.origin_right),
                        OriginEdge.LEFT to stringResource(R.string.origin_left),
                        OriginEdge.BOTTOM to stringResource(R.string.origin_bottom),
                        OriginEdge.TOP to stringResource(R.string.origin_top)
                    ),
                    selected = config.originEdge,
                    onSelect = { edge -> onUpdateConfig { it.copy(originEdge = edge) } }
                )
                if (config.originEdge == OriginEdge.AUTO) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.origin_auto_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                    AuraSliderRow(
                        label = stringResource(R.string.label_origin_pos),
                        valueText = "${(config.originPosition * 100f).roundToInt()}%",
                        value = config.originPosition,
                        valueRange = 0.05f..0.95f,
                        onValueChange = { v -> onUpdateConfig { it.copy(originPosition = v) } }
                    )
                }
                CardDivider()
                AuraSliderRow(
                    label = stringResource(R.string.label_origin_line),
                    valueText = String.format(Locale.US, "%.1f cm", config.originLineCm),
                    value = config.originLineCm,
                    valueRange = 0.2f..2.8f,
                    onValueChange = { v -> onUpdateConfig { it.copy(originLineCm = v) } }
                )
                CardDivider()
                AuraSwitchRow(
                    title = stringResource(R.string.label_corner_auto),
                    subtitle = stringResource(R.string.label_corner_auto_desc),
                    checked = config.cornerAuto,
                    onCheckedChange = { checked -> onUpdateConfig { it.copy(cornerAuto = checked) } },
                    leadingIcon = Icons.Rounded.RoundedCorner
                )
                if (!config.cornerAuto) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AuraSliderRow(
                        label = stringResource(R.string.label_corner_radius),
                        valueText = "${config.cornerRadiusDp.roundToInt()} dp",
                        value = config.cornerRadiusDp,
                        valueRange = 0f..68f,
                        onValueChange = { v -> onUpdateConfig { it.copy(cornerRadiusDp = v) } }
                    )
                }
            }
        }

        // Light & Motion Tuning Section
        item {
            SectionHeader(
                title = stringResource(R.string.section_light),
                icon = Icons.Rounded.Tune
            )
            AuraCard {
                AuraSliderRow(
                    label = stringResource(R.string.label_thickness),
                    valueText = "${(config.widthScale * 100f).roundToInt()}%",
                    value = config.widthScale,
                    valueRange = 0.45f..2.0f,
                    onValueChange = { v -> onUpdateConfig { it.copy(widthScale = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_rim_vivid),
                    valueText = "${(config.rimVivid * 100f).roundToInt()}%",
                    value = config.rimVivid,
                    valueRange = 0.55f..1.75f,
                    onValueChange = { v -> onUpdateConfig { it.copy(rimVivid = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_prism_dispersion),
                    valueText = "${(config.prismDispersion * 100f).roundToInt()}%",
                    value = config.prismDispersion,
                    valueRange = 0f..1.4f,
                    onValueChange = { v -> onUpdateConfig { it.copy(prismDispersion = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_flow_speed),
                    valueText = String.format(Locale.US, "%.2fx", config.flowSpeed),
                    value = config.flowSpeed,
                    valueRange = 0.25f..2.4f,
                    onValueChange = { v -> onUpdateConfig { it.copy(flowSpeed = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_demo_duration),
                    valueText = "${config.durationSec}s",
                    value = config.durationSec.toFloat(),
                    valueRange = 2f..25f,
                    onValueChange = { v -> onUpdateConfig { it.copy(durationSec = v.roundToInt()) } }
                )
            }
        }

        // Voice Reactivity Section
        item {
            SectionHeader(
                title = stringResource(R.string.section_audio_react),
                icon = Icons.Rounded.GraphicEq
            )
            AuraCard {
                AuraSliderRow(
                    label = stringResource(R.string.label_voice_gain),
                    valueText = "${(config.voiceGain * 100f).roundToInt()}%",
                    value = config.voiceGain,
                    valueRange = 0f..2.8f,
                    onValueChange = { v -> onUpdateConfig { it.copy(voiceGain = v) } }
                )
                CardDivider()
                AuraSwitchRow(
                    title = stringResource(R.string.label_use_mic),
                    subtitle = stringResource(R.string.label_use_mic_desc),
                    checked = config.useMicrophone,
                    onCheckedChange = onRequestMicToggle,
                    leadingIcon = Icons.Rounded.Mic
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
