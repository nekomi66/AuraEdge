package com.auraedge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.auraedge.app.R
import com.auraedge.app.model.WhiteBarConfig
import com.auraedge.app.ui.components.AuraCard
import com.auraedge.app.ui.components.AuraSliderRow
import com.auraedge.app.ui.components.AuraSwitchRow
import com.auraedge.app.ui.components.CardDivider
import com.auraedge.app.ui.components.SectionHeader
import java.util.Locale
import kotlin.math.roundToInt

private val HOME_BAR_TINTS = listOf(
    0xFFFFFFFF.toInt(),
    0xFFD9E6FF.toInt(),
    0xFF141824.toInt(),
    0xFFFF7EB6.toInt(),
    0xFF5EE2FF.toInt(),
    0xFFB58CFF.toInt()
)

@Composable
fun HomeBarScreen(
    config: WhiteBarConfig,
    onUpdate: ((WhiteBarConfig) -> WhiteBarConfig) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live miniature bottom-dock preview
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF161D36),
                                    Color(0xFF1F2442),
                                    Color(0xFF0E111E)
                                )
                            )
                        )
                ) {
                    // Decorative frosted dock icons
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val iconColors = listOf(
                            Color(0xFF52A8FF),
                            Color(0xFF4CD964),
                            Color(0xFFFF6B9D),
                            Color(0xFFB58CFF)
                        )
                        iconColors.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(c.copy(alpha = 0.30f))
                                    .border(
                                        0.75.dp,
                                        Color.White.copy(alpha = 0.20f),
                                        RoundedCornerShape(13.dp)
                                    )
                            )
                        }
                    }

                    // Live Home Bar pill preview
                    val barColor = Color(config.color).copy(alpha = config.opacity)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = config.bottomMarginDp.dp)
                            .fillMaxWidth(config.widthPct.coerceIn(0.18f, 0.65f))
                            .height(config.heightDp.dp)
                            .shadow(
                                elevation = config.shadowDp.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black,
                                spotColor = Color.Black
                            )
                            .clip(CircleShape)
                            .background(barColor)
                            .then(
                                if (config.strokeDp > 0.05f) {
                                    Modifier.border(
                                        width = config.strokeDp.dp,
                                        color = Color.Black.copy(alpha = 0.32f * config.opacity),
                                        shape = CircleShape
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
            }
        }

        // Master Switches
        item {
            SectionHeader(
                title = stringResource(R.string.section_homebar_main),
                icon = Icons.Rounded.DragHandle
            )
            AuraCard {
                AuraSwitchRow(
                    title = stringResource(R.string.label_homebar_enable),
                    subtitle = stringResource(R.string.label_homebar_enable_desc),
                    checked = config.enabled,
                    onCheckedChange = { checked -> onUpdate { it.copy(enabled = checked) } },
                    leadingIcon = Icons.Rounded.DragHandle
                )
                CardDivider()
                AuraSwitchRow(
                    title = stringResource(R.string.label_homebar_hide_land),
                    subtitle = stringResource(R.string.label_homebar_hide_land_desc),
                    checked = config.hideLandscape,
                    onCheckedChange = { checked -> onUpdate { it.copy(hideLandscape = checked) } },
                    leadingIcon = Icons.Rounded.ScreenRotation
                )
            }
        }

        // Visual & Gesture Tuning
        item {
            SectionHeader(
                title = stringResource(R.string.section_homebar_style),
                icon = Icons.Rounded.Tune
            )
            AuraCard {
                Text(
                    text = stringResource(R.string.label_wb_color),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HOME_BAR_TINTS.forEach { argb ->
                        val selected = config.color == argb
                        val isLight = argb == 0xFFFFFFFF.toInt() || argb == 0xFFD9E6FF.toInt()
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable { onUpdate { it.copy(color = argb) } },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = if (isLight) Color(0xFF141824) else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                CardDivider()
                AuraSliderRow(
                    label = stringResource(R.string.label_wb_width),
                    valueText = "${(config.widthPct * 100f).roundToInt()}%",
                    value = config.widthPct,
                    valueRange = 0.20f..0.60f,
                    onValueChange = { v -> onUpdate { it.copy(widthPct = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_wb_height),
                    valueText = String.format(Locale.US, "%.1f dp", config.heightDp),
                    value = config.heightDp,
                    valueRange = 2.5f..9.5f,
                    onValueChange = { v -> onUpdate { it.copy(heightDp = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_wb_bottom),
                    valueText = "${config.bottomMarginDp.roundToInt()} dp",
                    value = config.bottomMarginDp,
                    valueRange = 2f..30f,
                    onValueChange = { v -> onUpdate { it.copy(bottomMarginDp = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_wb_opacity),
                    valueText = "${(config.opacity * 100f).roundToInt()}%",
                    value = config.opacity,
                    valueRange = 0.25f..1.0f,
                    onValueChange = { v -> onUpdate { it.copy(opacity = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_wb_stroke),
                    valueText = String.format(Locale.US, "%.1f dp", config.strokeDp),
                    value = config.strokeDp,
                    valueRange = 0f..2.2f,
                    onValueChange = { v -> onUpdate { it.copy(strokeDp = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_wb_shadow),
                    valueText = String.format(Locale.US, "%.1f dp", config.shadowDp),
                    value = config.shadowDp,
                    valueRange = 0f..8f,
                    onValueChange = { v -> onUpdate { it.copy(shadowDp = v) } }
                )
                AuraSliderRow(
                    label = stringResource(R.string.label_wb_longpress),
                    valueText = "${config.longPressMs} ms",
                    value = config.longPressMs.toFloat(),
                    valueRange = 240f..900f,
                    onValueChange = { v -> onUpdate { it.copy(longPressMs = (v / 20f).roundToInt() * 20) } }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
