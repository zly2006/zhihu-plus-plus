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

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.zly2006.zhihu.nlp

import kotlinx.cinterop.convert
import kotlinx.cinterop.pointed
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import platform.Foundation.NSMakeRange
import platform.NaturalLanguage.NLLanguageSimplifiedChinese
import platform.NaturalLanguage.NLTokenUnit.NLTokenUnitWord
import platform.NaturalLanguage.NLTokenizer

actual val offlineKeywordEngine: OfflineKeywordEngine = OfflineKeywordEngine.APPLE_NATURAL_LANGUAGE

internal actual suspend fun platformKeywordCandidates(text: String, limit: Int): List<String> =
    textRankKeywordCandidates(segmentAppleKeywordWords(text), limit)

/** 使用系统词界与词典；不加载向量模型，也不使用逐字符或空格切分替代中文分词。 */
internal suspend fun segmentAppleKeywordWords(text: String): List<String> {
    val context = currentCoroutineContext()
    context.ensureActive()
    val words = mutableListOf<String>()
    val tokenizer = NLTokenizer(unit = NLTokenUnitWord)
    tokenizer.setLanguage(NLLanguageSimplifiedChinese)
    tokenizer.string = text
    tokenizer.enumerateTokensInRange(NSMakeRange(0u, text.length.convert())) { range, _, stop ->
        if (!context.isActive) {
            stop?.pointed?.value = true
        } else {
            range.useContents {
                words.add(text.substring(location.toInt(), (location + length).toInt()))
            }
        }
    }
    context.ensureActive()
    return words
}
