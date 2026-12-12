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

package com.github.zly2006.zhihu.viewmodel

import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.QualityFilterSettings
import com.github.zly2006.zhihu.data.findQualityFilterReason
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.platform.SettingsReader
import com.github.zly2006.zhihu.platform.isJvm
import com.github.zly2006.zhihu.platform.isNative

data class FeedDisplaySettings(
    val qualityFilterMode: QualityFilterMode = QualityFilterMode.RULES,
    val qualityFilter: QualityFilterSettings = QualityFilterSettings(),
    val reverseBlock: Boolean = false,
) {
    constructor(settings: SettingsReader) : this(
        qualityFilterMode = settings
            .getString(
                QUALITY_FILTER_MODE_PREFERENCE_KEY,
                if (isJvm || isNative) QualityFilterMode.OFF.name else QualityFilterMode.RULES.name,
            ).let { name -> QualityFilterMode.entries.firstOrNull { it.name == name } ?: QualityFilterMode.RULES },
        qualityFilter = QualityFilterSettings(
            answerVoteupCount = settings.getInt(ANSWER_VOTEUP_THRESHOLD_PREFERENCE_KEY, 10).coerceAtLeast(0),
            articleVoteupCount = settings.getInt(ARTICLE_VOTEUP_THRESHOLD_PREFERENCE_KEY, 20).coerceAtLeast(0),
            articleFollowersCount = settings.getInt(ARTICLE_FOLLOWERS_THRESHOLD_PREFERENCE_KEY, 50).coerceAtLeast(0),
            videoVoteCount = settings.getInt(VIDEO_VOTE_THRESHOLD_PREFERENCE_KEY, 20).coerceAtLeast(0),
            videoFollowersCount = settings.getInt(VIDEO_FOLLOWERS_THRESHOLD_PREFERENCE_KEY, 50).coerceAtLeast(0),
            questionAnswerCount = settings.getInt(QUESTION_ANSWER_THRESHOLD_PREFERENCE_KEY, 0).coerceAtLeast(0),
            questionFollowersCount = settings.getInt(QUESTION_FOLLOWERS_THRESHOLD_PREFERENCE_KEY, 50).coerceAtLeast(0),
        ),
        reverseBlock = settings.getBoolean("reverseBlock", false),
    )

    fun applyQualityFilter(item: FeedDisplayItem): FeedDisplayItem? {
        val reason = if (qualityFilterMode == QualityFilterMode.OFF || reverseBlock) null else item.findQualityFilterReason(qualityFilter)
        if (reason != null && qualityFilterMode == QualityFilterMode.HIDE) return null
        return item.copy(
            isFiltered = if (item.isQualityFiltered) reason != null else item.isFiltered || reason != null,
            isQualityFiltered = reason != null,
            qualityFilterReason = reason,
            /** 旧版本把规则写进 content；不能再将这段说明当作用户正文。 */
            content = item.content.takeUnless { item.isQualityFiltered && item.qualityFilterReason == null },
        )
    }
}

enum class QualityFilterMode {
    OFF,
    RULES,
    HIDE,
    ;

    val label: String
        get() = when (this) {
            OFF -> DomainStrings.qualityNoBlock
            RULES -> DomainStrings.qualityShowRules
            HIDE -> DomainStrings.qualityHide
        }
}

const val QUALITY_FILTER_MODE_PREFERENCE_KEY = "qualityFilterMode"
const val ANSWER_VOTEUP_THRESHOLD_PREFERENCE_KEY = "answerVoteupThreshold"
const val ARTICLE_VOTEUP_THRESHOLD_PREFERENCE_KEY = "articleVoteupThreshold"
const val ARTICLE_FOLLOWERS_THRESHOLD_PREFERENCE_KEY = "articleFollowersThreshold"
const val VIDEO_VOTE_THRESHOLD_PREFERENCE_KEY = "videoVoteThreshold"
const val VIDEO_FOLLOWERS_THRESHOLD_PREFERENCE_KEY = "videoFollowersThreshold"
const val QUESTION_ANSWER_THRESHOLD_PREFERENCE_KEY = "questionAnswerThreshold"
const val QUESTION_FOLLOWERS_THRESHOLD_PREFERENCE_KEY = "questionFollowersThreshold"
