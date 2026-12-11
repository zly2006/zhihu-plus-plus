/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, version 3 only.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.platform

import android.content.pm.ResolveInfo
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.ui.Modifier

private val blockedProcessTextPackages = listOf(
    "com.baidu.BaiduMap",
    "com.hihonor.",
    "com.madness.collision",
)

internal fun isBlockedProcessTextPackage(packageName: String): Boolean = blockedProcessTextPackages.any { it in packageName }

/** Compose 的菜单项不公开外部文本处理应用；无法识别时保留原项目。 */
fun Modifier.filterUnsupportedProcessTextActions(): Modifier = filterTextContextMenuComponents {
    if (it !is TextContextMenuItem) return@filterTextContextMenuComponents true
    try {
        val fields = it.onClick.javaClass.declaredFields
        val resolveInfo = fields.firstOrNull { field -> field.type === ResolveInfo::class.java }
            ?: return@filterTextContextMenuComponents true
        resolveInfo.isAccessible = true
        val info = resolveInfo.get(it.onClick) as ResolveInfo
        return@filterTextContextMenuComponents !isBlockedProcessTextPackage(info.activityInfo.packageName)
    } catch (_: Exception) {
        return@filterTextContextMenuComponents true
    }
}
