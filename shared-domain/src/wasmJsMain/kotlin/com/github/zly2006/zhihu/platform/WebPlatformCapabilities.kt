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

import com.github.zly2006.zhihu.nlp.OfflineNlpController
import com.github.zly2006.zhihu.nlp.OfflineNlpModelState
import com.github.zly2006.zhihu.viewmodel.filter.KeywordSemanticMatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.io.files.Path

actual val platformBottomBarItemLimit: Int? = null
actual val platformName = "Web"
actual val isJvm = false
actual val isNative = false
actual val isAigcVoteSupported = true
actual val isLiteVariant = false
actual val isBlocklistNlpSupported = true
actual val isArticleHtmlExportSupported = true
actual val isArticleImageExportSupported = true
actual val isArticlePdfExportSupported = true
actual val isPageTurnSupported = true
actual val isAnswerSwipeSupported = true
actual val defaultAnswerSwitchMode: String = "vertical"
actual val platformKeywordSemanticMatcher: KeywordSemanticMatcher?
    get() = OfflineNlpController.takeIf { it.state.value == OfflineNlpModelState.Ready }

actual val platformSemanticRuntimeGeneration: StateFlow<Long>
    get() = OfflineNlpController.policyGeneration

actual fun appPrivateDirectory(): Path = throw UnsupportedOperationException("浏览器不提供本机私有目录，请使用应用数据存储")
