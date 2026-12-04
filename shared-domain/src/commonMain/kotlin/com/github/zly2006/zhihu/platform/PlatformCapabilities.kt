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

package com.github.zly2006.zhihu.platform

import com.github.zly2006.zhihu.viewmodel.filter.KeywordSemanticMatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.io.files.Path

expect val platformBottomBarItemLimit: Int?

expect val platformName: String

expect val isJvm: Boolean

expect val isNative: Boolean

expect val isAigcVoteSupported: Boolean

expect val isLiteVariant: Boolean

expect val isBlocklistNlpSupported: Boolean

expect val isArticleHtmlExportSupported: Boolean

expect val isArticlePdfExportSupported: Boolean

expect val isArticleImageExportSupported: Boolean

expect val isPageTurnSupported: Boolean

expect val isAnswerSwipeSupported: Boolean

/** 开放桌面手势能力不改变此前默认关闭的阅读行为。 */
expect val defaultAnswerSwitchMode: String

expect fun platformSettingsStore(): SettingsStore

expect fun appPrivateDirectory(): Path

expect val platformKeywordSemanticMatcher: KeywordSemanticMatcher?

/** 语义模型进入或离开可推理状态时变化；不随下载进度变化，Android 保持原模型生命周期。 */
expect val platformSemanticRuntimeGeneration: StateFlow<Long>
