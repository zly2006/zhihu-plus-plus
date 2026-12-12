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

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.data.AIGC_MARKING_ENABLED_PREFERENCE_KEY
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.defaultAnswerSwitchMode
import com.github.zly2006.zhihu.platform.isAnswerSwipeSupported
import com.github.zly2006.zhihu.ui.components.ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.components.DEFAULT_ANSWER_SWITCH_SENSITIVITY
import com.github.zly2006.zhihu.ui.components.normalizedAnswerSwitchSensitivity
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_PAGE_TURN_SWITCH_ANSWER
import com.github.zly2006.zhihu.ui.subscreens.PREF_PAGE_TURN_SWITCH_ANSWER

internal data class ArticlePreferences(
    val titleAutoHide: Boolean,
    val autoHideArticleBottomBar: Boolean,
    val answerSwitchMode: String,
    val answerSwitchSensitivity: Float,
    val pinAnswerDate: Boolean,
    val buttonSkipAnswer: Boolean,
    val autoHideSkipAnswerButton: Boolean,
    val doubleTapAction: AnswerDoubleTapAction,
    val useWebView: Boolean,
    val pageTurnSwitchAnswer: Boolean,
    val aigcMarkingEnabled: Boolean,
)

private val articleKeys = setOf(
    "titleAutoHide",
    "autoHideArticleBottomBar",
    "answerSwitchMode",
    ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY,
    "pinAnswerDate",
    "buttonSkipAnswer",
    "autoHideSkipAnswerButton",
    ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY,
    ARTICLE_USE_WEBVIEW_PREFERENCE_KEY,
    PREF_PAGE_TURN_SWITCH_ANSWER,
    AIGC_MARKING_ENABLED_PREFERENCE_KEY,
)

@Composable
internal fun rememberArticlePreferences(settings: SettingsStore) = rememberObservedSettings(settings, articleKeys) {
    ArticlePreferences(
        titleAutoHide = getBoolean("titleAutoHide", false),
        autoHideArticleBottomBar = getBoolean("autoHideArticleBottomBar", true),
        answerSwitchMode = if (isAnswerSwipeSupported) getString("answerSwitchMode", defaultAnswerSwitchMode) else "off",
        answerSwitchSensitivity = normalizedAnswerSwitchSensitivity(getFloat(ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY, DEFAULT_ANSWER_SWITCH_SENSITIVITY)),
        pinAnswerDate = getBoolean("pinAnswerDate", false),
        buttonSkipAnswer = getBoolean("buttonSkipAnswer", true),
        autoHideSkipAnswerButton = getBoolean("autoHideSkipAnswerButton", true),
        doubleTapAction = AnswerDoubleTapAction.fromPreference(
            getString(ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY, AnswerDoubleTapAction.None.preferenceValue),
        ),
        useWebView = getBoolean(ARTICLE_USE_WEBVIEW_PREFERENCE_KEY, false),
        pageTurnSwitchAnswer = getBoolean(PREF_PAGE_TURN_SWITCH_ANSWER, DEFAULT_PAGE_TURN_SWITCH_ANSWER),
        aigcMarkingEnabled = getBoolean(AIGC_MARKING_ENABLED_PREFERENCE_KEY, false),
    )
}
