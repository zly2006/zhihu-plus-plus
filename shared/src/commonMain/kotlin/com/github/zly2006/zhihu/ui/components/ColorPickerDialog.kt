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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.UiStyle
import kotlin.math.roundToInt

@Composable
fun ColorPickerDialog(
    title: String = "选择颜色",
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
    var red by remember { mutableFloatStateOf(initialColor.red) }
    var green by remember { mutableFloatStateOf(initialColor.green) }
    var blue by remember { mutableFloatStateOf(initialColor.blue) }

    val currentColor = Color(red, green, blue)

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
            val previewShape = RoundedCornerShape(if (isLiquidGlass) 18.dp else 8.dp)
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .clip(previewShape)
                        .background(currentColor)
                        .border(
                            width = if (isLiquidGlass) 0.5.dp else 1.dp,
                            color = if (isLiquidGlass) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.outline,
                            shape = previewShape,
                        ),
                )

                Spacer(modifier = Modifier.height(16.dp))

                ColorSlider(
                    label = "红色",
                    value = red,
                    color = Color.Red,
                    onValueChange = { red = it },
                )

                ColorSlider(
                    label = "绿色",
                    value = green,
                    color = Color.Green,
                    onValueChange = { green = it },
                )

                ColorSlider(
                    label = "蓝色",
                    value = blue,
                    color = Color.Blue,
                    onValueChange = { blue = it },
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    "RGB: (${(red * 255).roundToInt()}, ${(green * 255).roundToInt()}, ${(blue * 255).roundToInt()}) #${currentColor.toArgb().toUInt().toString(16).padStart(3, '0').takeLast(6).uppercase()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text("预设颜色", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    presetColors.forEach { presetColor ->
                        PresetColor(presetColor) {
                            red = it.red
                            green = it.green
                            blue = it.blue
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppTextButton(onClick = { onColorSelected(currentColor) }) {
                Text("确定")
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun ColorSlider(
    label: String,
    value: Float,
    color: Color,
    onValueChange: (Float) -> Unit,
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
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${(value * 255).roundToInt()}",
            modifier = Modifier.width(40.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun PresetColor(
    color: Color,
    onSelect: (Color) -> Unit,
) {
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (isLiquidGlass) 0.5.dp else 1.dp,
                color = if (isLiquidGlass) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            ).clickable { onSelect(color) },
    )
}
