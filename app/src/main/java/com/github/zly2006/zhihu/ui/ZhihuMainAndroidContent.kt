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

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.MainActivity
import com.github.zly2006.zhihu.navigation.ZhihuNavController
import com.github.zly2006.zhihu.platform.androidUserMessageSink
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel

/**
 * Android 平台的 Zhihu++ 主界面入口。
 *
 * 这里把 [MainActivity] 持有的统一导航控制器、偏好设置、文章页 ViewModel 和 NLP 页面适配到共享 [ZhihuMain]。
 */
@Composable
fun AndroidZhihuMain(navController: ZhihuNavController) {
    val activity = LocalActivity.current as MainActivity
    val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    ZhihuMain(
        navController = navController,
        enableLandscapeListDetail = true,
        isListDetailCapable = isTablet,
        preferenceState = rememberZhihuMainPreferenceState(),
        isDarkTheme = com.github.zly2006.zhihu.theme.ThemeManager.isDarkTheme,
        articleContent = { article, navEntry ->
            val viewModel: ArticleViewModel = viewModel(navEntry) {
                ArticleViewModel(
                    article = article,
                    httpClient = activity.httpClient,
                    userMessages = androidUserMessageSink(activity),
                    openFrom = navEntry.openFrom,
                )
            }
            DisposableEffect(navEntry, viewModel) {
                val observer = object : DefaultLifecycleObserver {
                    override fun onPause(owner: LifecycleOwner) {
                        viewModel.rememberedScrollYSync = false
                    }
                }
                navEntry.lifecycle.addObserver(observer)
                onDispose { navEntry.lifecycle.removeObserver(observer) }
            }
            ArticleScreen(article, viewModel)
        },
        sentenceSimilarityContent = {
            SentenceSimilarityTestScreen()
        },
        blocklistSettingsNlpContent = { onNavigateBack ->
            NLPKeywordManagementScreen(
                innerPadding = PaddingValues(),
                onNavigateBack = onNavigateBack,
            )
        },
    )
}
