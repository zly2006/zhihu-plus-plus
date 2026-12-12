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

package com.github.zly2006.zhihu.viewmodel.filter

import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** 只维护推荐曝光，打开记录和远端历史由各自的存储管理。 */
class ContentFilterManager(
    private val dao: ContentFilterDao,
) {
    /** 记录某个内容身份在 feed 中曝光了一次。 */
    suspend fun recordContentView(targetType: String, targetId: String) {
        dao.recordView(
            ContentViewRecord(
                id = ContentViewRecord.generateId(targetType, targetId),
                targetType = targetType,
                targetId = targetId,
                viewCount = 1,
            ),
        )
    }

    /** 为旧版 SQLite 的绑定参数上限留出阈值参数。 */
    suspend fun overexposedIds(keys: List<String>): Set<String> = buildSet {
        for (batch in keys.chunked(500)) addAll(dao.getFilteredContentIds(batch))
    }

    /** 按首次展示时间清理；再次展示不会延长这轮计数的寿命。 */
    suspend fun clearExpiredViews() {
        dao.deleteViewsBefore((Clock.System.now() - 7.days).toEpochMilliseconds())
    }
}
