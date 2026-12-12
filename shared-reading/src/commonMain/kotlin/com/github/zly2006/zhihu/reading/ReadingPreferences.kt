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

import com.github.zly2006.zhihu.i18n.ReadingStrings
import com.github.zly2006.zhihu.platform.SettingsReader
import com.github.zly2006.zhihu.platform.SettingsStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val READING_PREFERENCES_KEY = "continuousReadingPreferences"
const val READING_PLAYBACK_SPEED_KEY = "continuousReadingPlaybackSpeed"
const val DEFAULT_READING_PLAYBACK_SPEED = 1f
const val MIN_READING_PLAYBACK_SPEED = 0.5f
const val MAX_READING_PLAYBACK_SPEED = 2f

internal const val MAX_READING_QUEUE_SIZE = 100
private const val MAX_READING_COMMENT_COUNT = 50

@Serializable
enum class ReadingTemplateField(
    private val label: () -> String,
    private val hint: () -> String,
) {
    ContentType(ReadingStrings::fieldContentType, ReadingStrings::hintContentType),
    Title(ReadingStrings::fieldTitle, ReadingStrings::hintTitle),
    Author(ReadingStrings::fieldAuthor, ReadingStrings::hintAuthor),
    Body(ReadingStrings::fieldBody, ReadingStrings::hintBody),
    PublishedAt(ReadingStrings::fieldPublished, ReadingStrings::hintPublished),
    VoteUpCount(ReadingStrings::fieldVotes, ReadingStrings::hintVotes),
    Comments(ReadingStrings::fieldComments, ReadingStrings::hintComments),
    ;

    val displayName: String get() = label()
    val description: String get() = hint()
}

@Serializable
enum class ReadingCommentOrder(
    private val label: () -> String,
    val apiValue: String,
) {
    Score(ReadingStrings::orderPopularity, "score"),
    Time(ReadingStrings::orderTime, "ts"),
    ;

    val displayName: String get() = label()
}

@Serializable
enum class ReadingPublishedTimeMode(
    private val label: () -> String,
) {
    Absolute(ReadingStrings::timeAbsolute),
    Relative(ReadingStrings::timeRelative),
    ;

    val displayName: String get() = label()
}

@Serializable
enum class ReadingRelativeTimePrecision(
    private val label: () -> String,
) {
    Second(ReadingStrings::precisionSecond),
    Hour(ReadingStrings::precisionHour),
    Day(ReadingStrings::precisionDay),
    ;

    val displayName: String get() = label()
}

@Serializable
data class ReadingPreferences(
    val fieldOrder: List<ReadingTemplateField> = ReadingTemplateField.entries,
    val enabledFields: Set<ReadingTemplateField> = setOf(
        ReadingTemplateField.ContentType,
        ReadingTemplateField.Title,
        ReadingTemplateField.Author,
        ReadingTemplateField.Body,
    ),
    val publishedTimeMode: ReadingPublishedTimeMode = ReadingPublishedTimeMode.Absolute,
    val relativeTimePrecision: ReadingRelativeTimePrecision = ReadingRelativeTimePrecision.Second,
    val commentCount: Int = 3,
    val commentOrder: ReadingCommentOrder = ReadingCommentOrder.Score,
    val readCommentAuthor: Boolean = true,
    val queueLimit: Int = 5,
    val transitionText: String? = null,
) {
    val effectiveTransitionText: String get() = transitionText ?: ReadingStrings.defaultTransition

    fun normalized(): ReadingPreferences {
        val normalizedCommentCount = commentCount.coerceIn(0, MAX_READING_COMMENT_COUNT)
        val normalizedOrder = buildList {
            addAll(fieldOrder.distinct())
            addAll(ReadingTemplateField.entries.filterNot(::contains))
        }
        val normalizedEnabledFields = enabledFields
            .intersect(ReadingTemplateField.entries.toSet())
            .ifEmpty { setOf(ReadingTemplateField.Body) }
            .let { fields ->
                if (fields == setOf(ReadingTemplateField.Comments) && normalizedCommentCount == 0) {
                    setOf(ReadingTemplateField.Body)
                } else {
                    fields
                }
            }
        return copy(
            fieldOrder = normalizedOrder,
            enabledFields = normalizedEnabledFields,
            commentCount = normalizedCommentCount,
            queueLimit = queueLimit.coerceIn(1, MAX_READING_QUEUE_SIZE),
        )
    }

    val shouldLoadComments: Boolean
        get() = ReadingTemplateField.Comments in enabledFields && commentCount > 0
}

private val readingPreferencesJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun loadReadingPreferences(settings: SettingsReader): ReadingPreferences = settings
    .getStringOrNull(READING_PREFERENCES_KEY)
    ?.let { encoded ->
        runCatching {
            readingPreferencesJson.decodeFromString<ReadingPreferences>(encoded)
        }.getOrNull()
    }?.normalized()
    ?: ReadingPreferences()

fun saveReadingPreferences(
    settings: SettingsStore,
    preferences: ReadingPreferences,
) {
    settings.putString(
        READING_PREFERENCES_KEY,
        readingPreferencesJson.encodeToString(preferences.normalized()),
    )
}

fun normalizeReadingPlaybackSpeed(speed: Float): Float = if (speed.isFinite()) {
    speed.coerceIn(MIN_READING_PLAYBACK_SPEED, MAX_READING_PLAYBACK_SPEED)
} else {
    DEFAULT_READING_PLAYBACK_SPEED
}

fun loadReadingPlaybackSpeed(settings: SettingsReader): Float = normalizeReadingPlaybackSpeed(
    settings.getFloat(READING_PLAYBACK_SPEED_KEY, DEFAULT_READING_PLAYBACK_SPEED),
)

fun saveReadingPlaybackSpeed(
    settings: SettingsStore,
    speed: Float,
) {
    settings.putFloat(READING_PLAYBACK_SPEED_KEY, normalizeReadingPlaybackSpeed(speed))
}
