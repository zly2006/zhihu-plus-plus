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

package com.github.zly2006.zhihu.data

import com.github.zly2006.zhihu.i18n.CoreStrings

enum class RecommendationMode(
    val key: String,
) {
    WEB("server"),
    ANDROID("android"),
    LOCAL("local"),
    MIXED("mixed"),
    ;

    companion object {
        /** 访客只使用网页推荐，保留原选择供恢复登录推荐时使用。 */
        fun resolve(key: String, useAccount: Boolean): RecommendationMode =
            if (useAccount) entries.firstOrNull { it.key == key } ?: MIXED else WEB
    }

    val displayName: String
        get() = when (this) {
            WEB -> CoreStrings.recommendWeb
            ANDROID -> CoreStrings.recommendAndroid
            LOCAL -> CoreStrings.recommendLocal
            MIXED -> CoreStrings.recommendMixed
        }

    val description: String
        get() = when (this) {
            WEB -> CoreStrings.recommendWebHint
            ANDROID -> CoreStrings.recommendAndroidHint
            LOCAL -> CoreStrings.recommendLocalHint
            MIXED -> CoreStrings.recommendMixedHint
        }
}
