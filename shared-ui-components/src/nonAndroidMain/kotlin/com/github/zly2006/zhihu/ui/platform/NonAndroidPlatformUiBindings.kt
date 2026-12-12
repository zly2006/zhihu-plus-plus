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

package com.github.zly2006.zhihu.ui.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationEventHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.github.zly2006.zhihu.platform.isJvm

@Composable
actual fun isSoftwareKeyboardVisible(): Boolean = !isJvm && WindowInsets.ime.getBottom(LocalDensity.current) > 0

/** 非 Android 端使用 Compose 语义，不映射 Android 的 resource-id。 */
actual fun Modifier.exportTestTagsForUiAutomation(): Modifier = this

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = NavigationEventHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isForwardEnabled = false,
    isBackEnabled = enabled,
    onBackCompleted = onBack,
)

@Composable
actual fun PlatformPredictiveBackHandler(
    enabled: Boolean,
    onProgress: (Float) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit,
) = PlatformBackHandler(enabled = enabled, onBack = onBack)
