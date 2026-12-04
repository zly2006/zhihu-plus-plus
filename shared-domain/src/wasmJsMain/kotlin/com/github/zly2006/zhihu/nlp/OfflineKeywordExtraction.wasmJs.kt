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

@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.github.zly2006.zhihu.nlp

import kotlinx.coroutines.yield
import kotlin.js.JsAny

actual val offlineKeywordEngine: OfflineKeywordEngine
    get() = if (supportsChineseWordSegmentation()) OfflineKeywordEngine.WEB_INTL_SEGMENTER else OfflineKeywordEngine.UNAVAILABLE

internal actual suspend fun platformKeywordCandidates(text: String, limit: Int): List<String> =
    textRankKeywordCandidates(segmentWebKeywordWords(text), limit)

/** 用浏览器内建词典，不拉取 polyfill、词典或模型；每批把执行权归还协程调度器。 */
internal suspend fun segmentWebKeywordWords(text: String): List<String> {
    check(supportsChineseWordSegmentation()) { "KEYWORD_EXTRACTION_UNAVAILABLE" }
    val iterator = createChineseWordIterator(text)
    val words = mutableListOf<String>()
    do {
        val done = appendChineseWordBatch(iterator) { words.add(it) }
        yield()
    } while (!done)
    return words
}

private fun supportsChineseWordSegmentation(): Boolean = js(
    """{
        return typeof Intl !== 'undefined' && typeof Intl.Segmenter === 'function' &&
            Intl.Segmenter.supportedLocalesOf(['zh']).length === 1;
    }""",
)

private fun createChineseWordIterator(text: String): JsAny = js(
    """{
        return new Intl.Segmenter('zh', {granularity: 'word'}).segment(text)[Symbol.iterator]();
    }""",
)

private fun appendChineseWordBatch(iterator: JsAny, accept: (String) -> Unit): Boolean = js(
    """{
        for (let count = 0; count < 256; count++) {
            const next = iterator.next();
            if (next.done) return true;
            if (next.value.isWordLike) accept(next.value.segment);
        }
        return false;
    }""",
)
