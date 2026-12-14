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

package com.github.zly2006.zhihu.reading

import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.i18n.AppLanguage
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.ReadingStrings
import com.github.zly2006.zhihu.util.twoDigitString
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

@Serializable
data class ReadingComment(
    val author: String,
    val body: String,
)

data class ResolvedReadingContent(
    val contentType: ReadingContentType,
    val title: String,
    val author: String,
    val body: String,
    val publishedAt: Long,
    val voteUpCount: Int,
    val comments: List<ReadingComment>,
    val updatedAt: Long = 0L,
)

fun buildReadingSpeechText(
    content: ResolvedReadingContent,
    preferences: ReadingPreferences,
    nowEpochSeconds: Long = Clock.System.now().epochSeconds,
): String {
    val normalized = preferences.normalized()
    return normalized.fieldOrder
        .asSequence()
        .filter { it in normalized.enabledFields }
        .mapNotNull { field ->
            when (field) {
                ReadingTemplateField.ContentType -> {
                    when (content.contentType) {
                        ReadingContentType.Answer -> ReadingStrings.introduceAnswer
                        ReadingContentType.Article -> ReadingStrings.introduceArticle
                        ReadingContentType.Pin -> ReadingStrings.introducePin
                        ReadingContentType.Question -> ReadingStrings.introduceQuestion
                    }
                }

                ReadingTemplateField.Title -> {
                    content.title
                        .cleanReadingMetadata()
                        .takeIf(String::isNotBlank)
                        ?.let { ReadingStrings.speakTitle(it) }
                }

                ReadingTemplateField.Author -> {
                    content.author
                        .cleanReadingMetadata()
                        .takeIf(String::isNotBlank)
                        ?.let { ReadingStrings.speakAuthor(it) }
                }

                ReadingTemplateField.Body -> {
                    content.body.takeIf(String::isNotBlank)
                }

                ReadingTemplateField.PublishedAt -> {
                    when (normalized.publishedTimeMode) {
                        ReadingPublishedTimeMode.Absolute -> {
                            content.publishedAt
                                .takeIf { it > 0 }
                                ?.let { ReadingStrings.speakPublished(formatReadingDateTime(it)) }
                        }

                        ReadingPublishedTimeMode.Relative -> {
                            content.updatedAt
                                .takeIf { it > 0 }
                                ?.let {
                                    ReadingStrings.speakLastEdited(formatReadingRelativeTime(it, nowEpochSeconds, normalized.relativeTimePrecision))
                                }
                        }
                    }
                }

                ReadingTemplateField.VoteUpCount -> {
                    content.voteUpCount
                        .takeIf { it >= 0 }
                        ?.let { ReadingStrings.speakVotes(it) }
                }

                ReadingTemplateField.Comments -> {
                    content.comments
                        .takeIf(List<ReadingComment>::isNotEmpty)
                        ?.mapIndexed { index, comment ->
                            val body = if (normalized.readCommentAuthor && comment.author.isNotBlank()) {
                                ReadingStrings.speakCommentBody(ReadingStrings.speakCommentAuthor(comment.author), comment.body)
                            } else {
                                comment.body
                            }
                            ReadingStrings.speakCommentBody(ReadingStrings.speakComment(index + 1), body)
                        }?.joinToString("\n")
                }
            }
        }.joinToString("\n")
        .trim()
}

fun htmlToReadingText(html: String): String = Ksoup
    .parse(html)
    .also { document -> document.select("a.video-box").remove() }
    .text()

fun buildReadingTemplatePreview(preferences: ReadingPreferences): String {
    val normalized = preferences.normalized()
    return normalized.fieldOrder
        .asSequence()
        .filter { it in normalized.enabledFields }
        .mapNotNull { field ->
            when (field) {
                ReadingTemplateField.ContentType -> {
                    ReadingStrings.previewContentType
                }

                ReadingTemplateField.Title -> {
                    ReadingStrings.previewTitle
                }

                ReadingTemplateField.Author -> {
                    ReadingStrings.previewAuthor
                }

                ReadingTemplateField.Body -> {
                    ReadingStrings.previewBody
                }

                ReadingTemplateField.PublishedAt -> {
                    when (normalized.publishedTimeMode) {
                        ReadingPublishedTimeMode.Absolute -> {
                            ReadingStrings.previewPublished
                        }

                        ReadingPublishedTimeMode.Relative -> {
                            ReadingStrings.previewEdited(normalized.relativeTimePrecision.displayName)
                        }
                    }
                }

                ReadingTemplateField.VoteUpCount -> {
                    ReadingStrings.previewVotes
                }

                ReadingTemplateField.Comments -> {
                    normalized.commentCount
                        .takeIf { it > 0 }
                        ?.let { count ->
                            val body = if (normalized.readCommentAuthor) {
                                ReadingStrings.speakCommentBody(ReadingStrings.previewCommentAuthor, ReadingStrings.previewCommentBody)
                            } else {
                                ReadingStrings.previewCommentBody
                            }
                            ReadingStrings.speakCommentBody(ReadingStrings.previewComment(count), body)
                        }
                }
            }
        }.joinToString("\n")
        .trim()
}

fun renderReadingTransition(
    template: String,
    nextItem: ReadingQueueItem,
    nextIndex: Int,
    total: Int,
): String {
    val author = nextItem.author.cleanReadingMetadata()
    val normalizedTemplate = if (author.isBlank()) {
        template.replace(
            Regex("(?:[，,]\\s*)?(?:作者|author)\\s*[：:]?\\s*\\{author\\}", RegexOption.IGNORE_CASE),
            "",
        )
    } else {
        template
    }
    return normalizedTemplate
        .replace("{index}", (nextIndex + 1).toString())
        .replace("{total}", total.toString())
        .replace("{contentType}", nextItem.contentType.displayName)
        .replace("{title}", nextItem.displayTitle)
        .replace("{author}", author)
        .replace("，。", "。")
        .replace(",。", "。")
        .trim()
}

fun ReadingQueueItem.hasReadableFields(preferences: ReadingPreferences): Boolean {
    val normalized = preferences.normalized()
    return normalized.enabledFields.any { field ->
        when (field) {
            ReadingTemplateField.ContentType -> {
                true
            }

            ReadingTemplateField.Title -> {
                title.cleanReadingMetadata().isNotBlank()
            }

            ReadingTemplateField.Author -> {
                author.cleanReadingMetadata().isNotBlank()
            }

            ReadingTemplateField.Body -> {
                !bodyHtml.isNullOrBlank()
            }

            ReadingTemplateField.PublishedAt -> {
                when (normalized.publishedTimeMode) {
                    ReadingPublishedTimeMode.Absolute -> publishedAt > 0
                    ReadingPublishedTimeMode.Relative -> updatedAt > 0
                }
            }

            ReadingTemplateField.VoteUpCount -> {
                voteUpCount >= 0
            }

            ReadingTemplateField.Comments -> {
                normalized.shouldLoadComments
            }
        }
    }
}

/**
 * Android TextToSpeech.stop() 无法从语句中途恢复，因此分块也是暂停与恢复的检查点。
 * 按句边界分块可减少重复朗读，[maxLength] 则限制无标点文本的块长。
 *
 * https://developer.android.com/reference/android/speech/tts/TextToSpeech#stop()
 */
fun splitReadingSpeechIntoChunks(
    text: String,
    maxLength: Int = 120,
): List<String> {
    if (text.isBlank()) return emptyList()
    require(maxLength > 0)

    val sentenceEnds = setOf('。', '！', '？', '!', '?', '…', '\n')
    val clauseEnds = setOf('，', ',', '；', ';', '：', ':')
    val sentenceClosings = setOf('”', '’', '"', '\'', '）', ')', '】', ']', '》', '〉', '」', '』')
    val chunks = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
        while (start < text.length && text[start].isWhitespace()) start++
        if (start >= text.length) break

        var hardEnd = start
        var length = 0
        while (hardEnd < text.length && length < maxLength) {
            val current = text[hardEnd++]
            if (
                current in '\uD800'..'\uDBFF' &&
                hardEnd < text.length &&
                text[hardEnd] in '\uDC00'..'\uDFFF'
            ) {
                hardEnd++
            }
            length++
        }

        var sentenceEnd: Int? = null
        var cursor = start
        while (cursor < hardEnd) {
            val current = text[cursor]
            val isAsciiPeriod = current == '.' &&
                (
                    cursor + 1 >= text.length ||
                        text[cursor + 1].isWhitespace() ||
                        text[cursor + 1] in sentenceClosings
                )
            if (current in sentenceEnds || isAsciiPeriod) {
                sentenceEnd = cursor + 1
                while (
                    sentenceEnd < hardEnd &&
                    (
                        text[sentenceEnd] in sentenceEnds ||
                            text[sentenceEnd] == '.' ||
                            text[sentenceEnd] in sentenceClosings
                    )
                ) {
                    sentenceEnd++
                }
                break
            }
            cursor++
        }

        val end = sentenceEnd ?: if (hardEnd < text.length) {
            (hardEnd - 1 downTo start)
                .firstOrNull { text[it] in clauseEnds }
                ?.plus(1)
                ?: hardEnd
        } else {
            hardEnd
        }
        text
            .substring(start, end)
            .trim()
            .takeIf(String::isNotEmpty)
            ?.let(chunks::add)
        start = end
    }
    return chunks
}

private fun formatReadingDateTime(seconds: Long): String {
    val dateTime = Instant.fromEpochSeconds(seconds).toLocalDateTime(TimeZone.currentSystemDefault())
    val english = AppLocale.current == AppLanguage.English
    val month = if (english) {
        dateTime.month.name
            .lowercase()
            .replaceFirstChar(Char::uppercaseChar)
    } else {
        dateTime.month.number.toString()
    }
    val minute = if (english) dateTime.minute.twoDigitString() else dateTime.minute.toString()
    return ReadingStrings.dateTime(dateTime.year, month, dateTime.day, dateTime.hour, minute)
}

private fun formatReadingRelativeTime(
    updatedAt: Long,
    nowEpochSeconds: Long,
    precision: ReadingRelativeTimePrecision,
): String {
    val difference = (nowEpochSeconds - updatedAt).coerceAtLeast(0L)
    if (difference == 0L) return ReadingStrings.justNow

    var remaining = difference
    val days = remaining / 86_400
    remaining %= 86_400
    val hours = remaining / 3_600
    remaining %= 3_600
    val minutes = remaining / 60
    val seconds = remaining % 60
    val parts = buildList {
        if (days > 0) add(ReadingStrings.days(days))
        if (precision != ReadingRelativeTimePrecision.Day && hours > 0) add(ReadingStrings.hours(hours))
        if (precision == ReadingRelativeTimePrecision.Second) {
            if (minutes > 0) add(ReadingStrings.minutes(minutes))
            if (seconds > 0) add(ReadingStrings.seconds(seconds))
        }
    }
    if (parts.isEmpty()) {
        return when (precision) {
            ReadingRelativeTimePrecision.Second -> ReadingStrings.justNow
            ReadingRelativeTimePrecision.Hour -> ReadingStrings.underOneHour
            ReadingRelativeTimePrecision.Day -> ReadingStrings.underOneDay
        }
    }
    return ReadingStrings.elapsed(parts.reduce(ReadingStrings::durationPartJoin))
}

internal fun String?.cleanReadingMetadata(): String {
    val value = orEmpty()
        .takeUnless { it.equals("loading...", ignoreCase = true) }
        .orEmpty()
        .trim()
    return if ('<' in value || '&' in value) Ksoup.parse(value).text().trim() else value
}
