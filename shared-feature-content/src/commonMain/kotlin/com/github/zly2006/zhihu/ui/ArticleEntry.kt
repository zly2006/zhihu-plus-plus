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

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.platform.RetainedUserMessageSink
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberRetainedUserMessageSinkFactory
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.LocalNavHostLifecycleOwner
import com.github.zly2006.zhihu.ui.components.ReadingPageTurnKeyboardScope
import com.github.zly2006.zhihu.ui.state.rememberVisitViewModelStoreOwner
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import com.github.zly2006.zhihu.viewmodel.ArticleVisitState

private const val ARTICLE_MESSAGE_SINK_KEY = "article_message_sink"

/** 所有平台共享同一阅读入口：访问状态与评论草稿留在导航 entry，业务模型归当前账号。 */
@Composable
internal fun ArticleEntry(article: Article) {
    val visit = viewModel(viewModelStoreOwner = rememberVisitViewModelStoreOwner()) { ArticleVisitState() }
    val scrollState = rememberScrollState(visit.scrollY)
    val client = rememberZhihuAccountStore().client
    val messages = rememberUserMessageSink()
    val createMessages = rememberRetainedUserMessageSinkFactory()
    val entryLifecycle = LocalLifecycleOwner.current
    val hostLifecycle = LocalNavHostLifecycleOwner.current ?: entryLifecycle
    // 页面被覆盖或窗口暂停时保留恢复位置；WebView 必须等正文就绪后再恢复同步。
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE, lifecycleOwner = entryLifecycle) {
        visit.scrollSynchronized = false
    }
    val model = viewModel {
        visit.scrollY = maxOf(visit.scrollY, scrollState.value)
        visit.scrollSynchronized = false
        val retainedMessages = createMessages()
        ArticleViewModel(article, client.httpClient(), visit, retainedMessages).apply {
            addCloseable(ARTICLE_MESSAGE_SINK_KEY, retainedMessages)
        }
    }
    LifecycleStartEffect(model, messages, lifecycleOwner = hostLifecycle) {
        val sink = checkNotNull(model.getCloseable<RetainedUserMessageSink>(ARTICLE_MESSAGE_SINK_KEY))
        val binding = sink.bind(messages)
        onStopOrDispose { binding.close() }
    }
    ReadingPageTurnKeyboardScope(model.content.isNotBlank() || model.attachment != null) {
        ArticleScreen(article, model, scrollState)
    }
}
