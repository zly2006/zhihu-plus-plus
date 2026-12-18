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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CardColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.ReadingStrings
import com.github.zly2006.zhihu.reading.ReadingPlaybackStatus
import com.github.zly2006.zhihu.reading.ReadingPlayerState
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.platform.exportTestTagsForUiAutomation
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_FAB_OPACITY
import com.github.zly2006.zhihu.ui.subscreens.PREF_FAB_OPACITY
import kotlin.math.abs
import kotlin.math.roundToInt

const val READING_PLAYER_BAR_TAG = "reading_player_bar"
const val READING_PLAYER_COMPACT_TAG = "reading_player_compact"
const val READING_PLAYER_PREVIOUS_TAG = "reading_player_previous"
const val READING_PLAYER_TOGGLE_TAG = "reading_player_toggle"
const val READING_PLAYER_NEXT_TAG = "reading_player_next"
const val READING_PLAYER_STOP_TAG = "reading_player_stop"
const val READING_PLAYER_QUEUE_TAG = "reading_player_queue"
const val READING_PLAYER_SPEED_TAG = "reading_player_speed"
const val READING_PLAYER_SPEED_MENU_TAG = "reading_player_speed_menu"
const val READING_QUEUE_SHEET_TAG = "reading_queue_sheet"
const val READING_QUEUE_SETTINGS_TAG = "reading_queue_settings"

fun readingQueueItemTag(index: Int): String = "reading_queue_item_$index"

fun readingPlayerSpeedOptionTag(speed: Float): String = "reading_player_speed_${(speed * 100).roundToInt()}"

private val readingPlaybackSpeedOptions = listOf(
    0.75f to "0.75×",
    1f to "1.0×",
    1.25f to "1.25×",
    1.5f to "1.5×",
    2f to "2.0×",
)

@Composable
fun ReadingPlayerBar(
    state: ReadingPlayerState,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    onOpenQueue: () -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onBackgroundInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = state.currentItem ?: return
    val skin = LocalAppSkinTokens.current
    val isMiuix = settingSkinIsMiuix()
    val barContainer = if (isMiuix) skin.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        // 按实际像素预留触控区，避免内外边距分别取整后把最后一个按钮挤到下一行。
        val density = LocalDensity.current
        val touchWidthPx = with(density) { AppDimens.TouchTarget.roundToPx() }
        val singleRow = constraints.maxWidth >= touchWidthPx * 5
        val buttonsPerRow = if (singleRow) 5 else 3
        val sideSpacePx = ((constraints.maxWidth - touchWidthPx * buttonsPerRow) / 2).coerceAtLeast(0)
        val innerPaddingPx = with(density) { minOf(AppDimens.Space12.roundToPx(), sideSpacePx / 2) }
        val outerPadding = with(density) { minOf(AppDimens.Space16, (sideSpacePx - innerPaddingPx).toDp()) }
        val barShape = RoundedCornerShape(28.dp)
        Surface(
            modifier = Modifier
                .padding(horizontal = outerPadding)
                .appGlassBlur(
                    shape = barShape,
                    tint = barContainer.copy(alpha = AppDimens.GlassContainerAlpha),
                ).fillMaxWidth()
                .testTag(READING_PLAYER_BAR_TAG),
            shape = barShape,
            color = appGlassContainerColor(barContainer),
            contentColor = skin.onSurface,
            tonalElevation = if (isMiuix) 0.dp else 3.dp,
            shadowElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = with(density) { innerPaddingPx.toDp() }, vertical = 6.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    maxItemsInEachRow = if (singleRow) 2 else 1,
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 4.dp, end = 8.dp),
                    ) {
                        Text(
                            text = item.displayTitle,
                            style = if (isMiuix) skin.headline2 else MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = state.errorMessage?.let { ReadingStrings.playbackFailed(it) } ?: buildString {
                                append(state.currentIndex + 1)
                                append(" / ")
                                append(state.queue.size)
                                append(" · ")
                                append(item.contentType.displayName)
                            },
                            style = if (isMiuix) skin.footnote1 else MaterialTheme.typography.labelMedium,
                            color = skin.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ReadingPlaybackSpeedMenu(
                        speed = state.playbackSpeed,
                        onSpeedChange = onPlaybackSpeedChange,
                        onDismissRequest = onBackgroundInteraction,
                    )
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    maxItemsInEachRow = buttonsPerRow,
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    AppIconButton(
                        onClick = onPrevious,
                        enabled = state.canPlayPrevious,
                        modifier = Modifier.testTag(READING_PLAYER_PREVIOUS_TAG),
                    ) {
                        AppIcon(Icons.Default.SkipPrevious, contentDescription = ReadingStrings.previous)
                    }
                    AppFilledTonalIconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .testTag(READING_PLAYER_TOGGLE_TAG)
                            .semantics {
                                contentDescription = if (state.isActivelyPlaying) ReadingStrings.pauseReading else ReadingStrings.resumeReading
                            },
                    ) {
                        when (state.status) {
                            ReadingPlaybackStatus.Initializing,
                            ReadingPlaybackStatus.Loading,
                            -> AppSpinner(size = 22.dp)

                            ReadingPlaybackStatus.Playing -> AppIcon(Icons.Default.Pause, contentDescription = null)

                            else -> AppIcon(Icons.Default.PlayArrow, contentDescription = null)
                        }
                    }
                    AppIconButton(
                        onClick = onNext,
                        enabled = state.canPlayNext,
                        modifier = Modifier.testTag(READING_PLAYER_NEXT_TAG),
                    ) {
                        AppIcon(Icons.Default.SkipNext, contentDescription = ReadingStrings.next)
                    }
                    AppIconButton(
                        onClick = onStop,
                        modifier = Modifier.testTag(READING_PLAYER_STOP_TAG),
                    ) {
                        AppIcon(Icons.Default.Stop, contentDescription = ReadingStrings.stopReading)
                    }
                    AppIconButton(
                        onClick = onOpenQueue,
                        modifier = Modifier.testTag(READING_PLAYER_QUEUE_TAG),
                    ) {
                        AppIcon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = ReadingStrings.queue)
                    }
                }
            }
        }
    }
}

@Composable
fun CompactReadingPlayerButton(
    state: ReadingPlayerState,
    onExpand: () -> Unit,
    onStop: () -> Unit,
    bottomBarHeight: Dp,
    modifier: Modifier = Modifier,
) {
    if (!state.hasSession) return
    val progress = "${state.currentIndex + 1}/${state.queue.size}"
    val safeBottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    val settings = rememberSettingsStore()
    val opacityFraction by rememberObservedSetting(settings, PREF_FAB_OPACITY) {
        getInt(PREF_FAB_OPACITY, DEFAULT_FAB_OPACITY).coerceIn(10, 100) / 100f
    }
    DraggableFloatingPlacement(
        modifier = modifier,
        preferenceName = "readingPlayerCompact",
        initiallyOnLeft = true,
        bottomAvoidance = safeBottom,
        // 底栏只影响未拖动过的默认位置；安全区已计入拖动边界。
        defaultBottomGap = (bottomBarHeight - safeBottom).coerceAtLeast(0.dp),
        edgeMargin = AppDimens.Space16,
    ) { draggableModifier ->
        AppFloatingToolbar(modifier = draggableModifier.alpha(opacityFraction)) {
            CompositionLocalProvider(LocalAppGlassEnabled provides false) {
                ScaledFloatingControl {
                    AppTextButton(
                        onClick = onExpand,
                        modifier = Modifier
                            .widthIn(min = AppDimens.TouchTarget)
                            .heightIn(min = AppDimens.TouchTarget)
                            .testTag(READING_PLAYER_COMPACT_TAG)
                            .semantics {
                                contentDescription = ReadingStrings.expandPlayer(state.currentIndex + 1, state.queue.size)
                            },
                        contentColor = LocalContentColor.current,
                        contentPadding = PaddingValues(horizontal = AppDimens.Space8),
                    ) {
                        AppIcon(
                            Icons.Default.Headphones,
                            contentDescription = null,
                            modifier = Modifier.size(AppDimens.IconSizeMedium),
                        )
                        Spacer(Modifier.width(AppDimens.Space4))
                        Text(
                            text = progress,
                            style = LocalAppSkinTokens.current.footnote1,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                ScaledFloatingControl {
                    AppIconButton(
                        onClick = onStop,
                        modifier = Modifier.size(AppDimens.TouchTarget).testTag(READING_PLAYER_STOP_TAG),
                    ) {
                        AppIcon(Icons.Default.Close, contentDescription = ReadingStrings.stopReading)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingPlaybackSpeedMenu(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val skin = LocalAppSkinTokens.current
    val currentLabel = readingPlaybackSpeedOptions
        .firstOrNull { (option, _) -> abs(option - speed) < 0.001f }
        ?.second
        ?: "$speed×"
    Box {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier
                .testTag(READING_PLAYER_SPEED_TAG)
                .semantics {
                    contentDescription = ReadingStrings.playbackSpeed
                    stateDescription = ReadingStrings.speedDescription(currentLabel.removeSuffix("×"))
                },
            shape = CircleShape,
            color = skin.secondaryVariant,
            contentColor = skin.onSecondaryVariant,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(
                    Icons.Default.Speed,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = currentLabel,
                    style = skin.footnote1,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        AppSelectionDropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                onDismissRequest()
            },
            options = readingPlaybackSpeedOptions.map { (value, label) ->
                AppSelectionOption(label, readingPlayerSpeedOptionTag(value))
            },
            selectedIndex = readingPlaybackSpeedOptions.indexOfFirst { abs(it.first - speed) < 0.001f },
            onSelect = { index ->
                expanded = false
                onSpeedChange(readingPlaybackSpeedOptions[index].first)
            },
            offset = DpOffset(x = (-16).dp, y = 0.dp),
            modifier = Modifier
                .testTag(READING_PLAYER_SPEED_MENU_TAG)
                .exportTestTagsForUiAutomation(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingQueueSheet(
    state: ReadingPlayerState,
    onDismissRequest: () -> Unit,
    onItemClick: (index: Int, item: ReadingQueueItem) -> Unit,
    onOpenSettings: () -> Unit,
) {
    if (!state.hasSession) return
    AppBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag(READING_QUEUE_SHEET_TAG),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = ReadingStrings.queue,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${state.currentIndex + 1} / ${state.queue.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag(READING_QUEUE_SETTINGS_TAG),
            ) {
                AppIcon(Icons.Default.Settings, contentDescription = null)
                Text(ReadingStrings.readingSettings)
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
        ) {
            itemsIndexed(
                items = state.queue,
                key = { _, item -> item.key },
            ) { index, item ->
                val isCurrent = index == state.currentIndex
                SettingItem(
                    title = {
                        Text(
                            text = item.displayTitle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    description = {
                        Text(
                            text = listOf(item.author, item.contentType.displayName)
                                .filter(String::isNotBlank)
                                .joinToString(" · "),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    icon = {
                        if (isCurrent) {
                            if (state.status == ReadingPlaybackStatus.Paused) {
                                AppIcon(Icons.Default.PauseCircle, contentDescription = ReadingStrings.paused)
                            } else {
                                AppIcon(
                                    Icons.Default.GraphicEq,
                                    contentDescription = if (state.isActivelyPlaying) ReadingStrings.readingNow else ReadingStrings.currentItem,
                                )
                            }
                        } else {
                            Text("${index + 1}")
                        }
                    },
                    colors = CardColors(
                        containerColor = if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = if (isCurrent) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    endAction = {},
                    onClick = { onItemClick(index, item) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(readingQueueItemTag(index))
                        .background(
                            if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            MaterialTheme.shapes.medium,
                        ).semantics { selected = isCurrent },
                )
            }
        }
    }
}
