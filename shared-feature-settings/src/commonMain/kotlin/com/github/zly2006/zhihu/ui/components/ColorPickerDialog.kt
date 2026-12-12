/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.AccountStrings
import com.github.zly2006.zhihu.theme.readableContainerContentColor
import kotlin.math.roundToInt

@Composable
fun ColorPickerDialog(
    title: String = AccountStrings.pickColor,
    initialColor: Color,
    presetColors: List<Color> = listOf(
        Color(0xFF2196F3),
        Color(0xFF4CAF50),
        Color(0xFFF44336),
        Color(0xFFFF9800),
        Color(0xFF9C27B0),
        Color(0xFF607D8B),
    ),
    onDismiss: () -> Unit,
    onColorSelected: (Color) -> Unit,
) {
    val red = rememberSliderState(value = initialColor.red * 255f, trackRange = 0f..255f)
    val green = rememberSliderState(value = initialColor.green * 255f, trackRange = 0f..255f)
    val blue = rememberSliderState(value = initialColor.blue * 255f, trackRange = 0f..255f)

    fun selectedColor() = Color(red.value / 255f, green.value / 255f, blue.value / 255f)

    val currentColor = selectedColor()
    val density = LocalDensity.current
    val windowHeightPx = LocalWindowInfo.current.containerSize.height
    val contentMaxHeight = with(density) { (windowHeightPx * 0.45f).toDp() }.coerceIn(200.dp, 420.dp)

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = contentMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(currentColor)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                )

                Spacer(modifier = Modifier.height(16.dp))

                ColorSlider(AccountStrings.colorRed, red)

                Spacer(modifier = Modifier.height(8.dp))

                ColorSlider(AccountStrings.colorGreen, green)

                Spacer(modifier = Modifier.height(8.dp))

                ColorSlider(AccountStrings.colorBlue, blue)

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    "RGB: (${red.value.roundToInt()}, ${green.value.roundToInt()}, ${blue.value.roundToInt()}) #${currentColor.toArgb().toUInt().toString(16).padStart(3, '0').takeLast(6).uppercase()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(AccountStrings.presetColors, style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(8.dp))

                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // 六色放不下时按两排三列展示，不压缩末项或留下单独一格。
                    val columns = if (maxWidth < AppDimens.TouchTarget * 6) 3 else 6
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().selectableGroup(),
                        maxItemsInEachRow = columns,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                    ) {
                        presetColors.forEach { presetColor ->
                            PresetColor(presetColor, selected = currentColor.toArgb() == presetColor.toArgb()) {
                                red.value = it.red * 255f
                                green.value = it.green * 255f
                                blue.value = it.blue * 255f
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppTextButton(
                text = AccountStrings.confirm,
                onClick = { onColorSelected(selectedColor()) },
            )
        },
        dismissButton = {
            AppTextButton(
                text = AccountStrings.cancel,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun ColorSlider(
    label: String,
    state: SliderState,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            label,
            modifier = Modifier.width(50.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        AppSlider(
            state = state,
            onValueChange = { state.value = it },
            modifier = Modifier.weight(1f).semantics {
                contentDescription = label
                stateDescription = state.value.roundToInt().toString()
            },
        )
        Text(
            state.value.roundToInt().toString(),
            modifier = Modifier.width(40.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun PresetColor(
    color: Color,
    selected: Boolean,
    onSelect: (Color) -> Unit,
) {
    val hex = color
        .toArgb()
        .toUInt()
        .toString(16)
        .padStart(6, '0')
        .takeLast(6)
        .uppercase()
    Box(
        modifier = Modifier
            .size(AppDimens.TouchTarget)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(color) })
            .semantics { contentDescription = AccountStrings.presetColorDescription(hex) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(AppDimens.Space40)
                .background(color, CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                AppIcon(Icons.Default.Check, contentDescription = null, tint = readableContainerContentColor(color, Color.White))
            }
        }
    }
}
