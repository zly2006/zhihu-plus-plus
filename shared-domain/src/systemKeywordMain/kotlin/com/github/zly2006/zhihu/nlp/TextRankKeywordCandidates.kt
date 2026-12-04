/*
 * Adapted from HanLP v1.8.6 TextRankKeyword by hankcs (Apache License 2.0).
 * Source: https://github.com/hankcs/HanLP/blob/v1.8.6/src/main/java/com/hankcs/hanlp/summary/TextRankKeyword.java
 * Changes: Kotlin port, platform-token input, shared stop words instead of HanLP POS,
 * deterministic ties, bounded input at the caller, and cooperative cancellation.
 * The upstream license and attribution are distributed in licenses/hanlp-textrank.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.zly2006.zhihu.nlp

import kotlinx.coroutines.yield
import kotlin.math.abs
import kotlin.math.exp

/** 系统分词没有 HanLP 词性，不冒充完全一致的候选；保留原窗口、阻尼与收敛预算。 */
internal suspend fun textRankKeywordCandidates(tokens: List<String>, limit: Int): List<String> {
    if (limit <= 0) return emptyList()
    val graph = linkedMapOf<String, MutableSet<String>>()
    val window = ArrayDeque<String>()
    for ((index, token) in tokens.withIndex()) {
        if (index % 256 == 0) yield()
        val word = token.trim()
        if (!containsKeywordLetter(word) || KeywordAnalyzerCore.isStopWord(word) || KeywordAnalyzerCore.isNumberOnly(word)) continue
        val neighbors = graph.getOrPut(word) { linkedSetOf() }
        if (window.size >= 5) window.removeFirst()
        for (previous in window) {
            if (word == previous) continue
            neighbors.add(previous)
            graph.getValue(previous).add(word)
        }
        window.addLast(word)
    }
    // 排序保证不同 Map 平台与相同分数的候选有稳定次序。
    val words = graph.keys.sorted()
    val edges = words.associateWith { graph.getValue(it).sorted() }
    var scores = words.associateWith { (1.0 / (1.0 + exp(-graph.getValue(it).size.toDouble()))).toFloat() }
    for (iteration in 0 until 200) {
        var maxDifference = 0f
        val next = mutableMapOf<String, Float>()
        for ((index, word) in words.withIndex()) {
            if (index % 256 == 0) yield()
            var score = 1f - 0.85f
            for (neighbor in edges.getValue(word)) {
                score += 0.85f / edges.getValue(neighbor).size * scores.getValue(neighbor)
            }
            next[word] = score
            maxDifference = maxOf(maxDifference, abs(score - scores.getValue(word)))
        }
        scores = next
        if (maxDifference <= 0.001f) break
    }
    // 单字参与图，但输出仍遵循首页和 Android Full 的至少两个 UTF-16 字符契约。
    return words
        .filter { it.length >= 2 }
        .sortedWith(compareByDescending<String> { scores.getValue(it) }.thenBy { it })
        .take(limit)
}

private fun containsKeywordLetter(word: String): Boolean {
    if (word.any(Char::isLetter)) return true
    // Kotlin Char 不能分类补充平面汉字；不能把它们误当纯符号，也不接纳 emoji。
    for (index in 0 until word.lastIndex) {
        val high = word[index]
        val low = word[index + 1]
        if (high.isHighSurrogate() && low.isLowSurrogate()) {
            val codePoint = 0x10000 + ((high.code - 0xd800) shl 10) + low.code - 0xdc00
            if (codePoint in 0x20000..0x2ee5f || codePoint in 0x2f800..0x2fa1f || codePoint in 0x30000..0x323af) return true
        }
    }
    return false
}
