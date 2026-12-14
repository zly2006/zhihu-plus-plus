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

package com.github.zly2006.zhihu.util

import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.DomainStrings
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

fun buildArticleExportFileName(
    content: DataHolder.Content,
    extension: String,
): String {
    val timestamp = formatArticleExportFileTimestamp()
    val (title, authorName, typeLabel, typeKey, articleId) = when (content) {
        is DataHolder.Answer -> {
            ExportFileMeta(
                title = content.question.title,
                authorName = content.author.name,
                typeLabel = DomainStrings.exportAnswer,
                typeKey = "answer",
                articleId = content.id,
            )
        }

        is DataHolder.Article -> {
            ExportFileMeta(
                title = content.title,
                authorName = content.author.name,
                typeLabel = DomainStrings.exportArticle,
                typeKey = "article",
                articleId = content.id,
            )
        }

        else -> {
            throw IllegalArgumentException("Unsupported export content type: ${content::class.simpleName}")
        }
    }
    val safeTitle = sanitizeArticleExportFileNamePart(title).ifBlank { DomainStrings.untitled }
    val safeAuthorName = sanitizeArticleExportFileNamePart(authorName)
        .ifBlank { DomainStrings.anonymousAuthor }
    val normalizedExtension = extension.trimStart('.')

    val authorAndType = DomainStrings.exportAuthorType(safeAuthorName, typeLabel)
    return "zhihu++_${safeTitle}_${authorAndType}_${typeKey}_${articleId}_$timestamp.$normalizedExtension"
}

fun buildCollectionExportZipFileName(
    collectionTitle: String,
    timestampMillis: Long = Clock.System.now().toEpochMilliseconds(),
): String {
    val safeTitle = sanitizeArticleExportFileNamePart(collectionTitle).ifBlank { DomainStrings.collectionTitle }
    return "zhihu++_${safeTitle}_${formatArticleExportFileTimestamp(timestampMillis)}.zip"
}

fun sanitizeArticleExportFileNamePart(text: String): String = text
    .trim()
    .replace(Regex("\\s+"), "_")
    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
    .replace(Regex("_+"), "_")
    .trim('_')

private fun formatArticleExportFileTimestamp(timestampMillis: Long = Clock.System.now().toEpochMilliseconds()): String {
    val dateTime = Instant
        .fromEpochMilliseconds(timestampMillis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    return buildString {
        append(dateTime.year.toString().padStart(4, '0'))
        append((dateTime.month.ordinal + 1).twoDigitString())
        append(dateTime.day.twoDigitString())
        append('_')
        append(dateTime.hour.twoDigitString())
        append(dateTime.minute.twoDigitString())
        append(dateTime.second.twoDigitString())
    }
}

private data class ExportFileMeta(
    val title: String,
    val authorName: String,
    val typeLabel: String,
    val typeKey: String,
    val articleId: Long,
)
