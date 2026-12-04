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

package com.github.zly2006.zhihu.nlp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** 分词来自平台词典，不把 BERT 的 subword 当作词；不同引擎不承诺候选完全相同。 */
enum class OfflineKeywordEngine {
    HANLP,
    APPLE_NATURAL_LANGUAGE,
    WEB_INTL_SEGMENTER,
    UNAVAILABLE,
}

expect val offlineKeywordEngine: OfflineKeywordEngine

internal expect suspend fun platformKeywordCandidates(text: String, limit: Int): List<String>

/** 限制手工粘贴文本的计算量；切口不拆开 UTF-16 代理对。 */
const val MAX_KEYWORD_INPUT_LENGTH = 16_384

val offlineKeywordWeightExtractor = KeywordWeightExtractor { text, topN ->
    withContext(Dispatchers.Default) {
        if (text.isBlank() || topN <= 0) return@withContext emptyList()
        check(offlineKeywordEngine != OfflineKeywordEngine.UNAVAILABLE) { "KEYWORD_EXTRACTION_UNAVAILABLE" }
        currentCoroutineContext().ensureActive()
        val end = if (text.length > MAX_KEYWORD_INPUT_LENGTH && text[MAX_KEYWORD_INPUT_LENGTH - 1].isHighSurrogate()) {
            MAX_KEYWORD_INPUT_LENGTH - 1
        } else {
            minOf(text.length, MAX_KEYWORD_INPUT_LENGTH)
        }
        val input = text.substring(0, end)
        val count = topN.coerceAtMost(120)
        val candidates = platformKeywordCandidates(input, maxOf(count * 5, count + 3).coerceAtMost(120))
            .map(String::trim)
            .filter { it.length >= 2 }
            .distinct()
        currentCoroutineContext().ensureActive()
        if (candidates.isEmpty()) return@withContext emptyList()
        // 只借用已就绪模型；加载、下载或卸载中的会话不阻塞分词，也不触发下载。
        val ranked = OfflineNlpController.rankKeywordCandidates(input, candidates, count)
        if (ranked.isNotEmpty()) {
            ranked
        } else {
            val fallback = candidates.take(count)
            val denominator = maxOf(1, fallback.size - 1)
            fallback.mapIndexed { index, keyword ->
                KeywordWithWeight(keyword, 1.0 - index.toDouble() / denominator)
            }
        }
    }
}
