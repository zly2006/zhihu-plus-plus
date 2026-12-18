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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.pageDown
import androidx.compose.ui.semantics.pageUp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_SHOW_CONTENT_END_MARKER
import com.github.zly2006.zhihu.ui.subscreens.PREF_SHOW_CONTENT_END_MARKER
import kotlinx.coroutines.launch

val ProgressIndicatorFooter: @Composable (LazyListState) -> Unit = {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (LocalPullToRefreshViewModel.current?.isPullToRefresh != true && !LocalPullToRefreshIndicatorVisible.current) {
            AppSpinner(size = null)
        }
    }
}

private const val DUPLICATE_KEY_PREFIX = "PaginatedListDuplicateKey"

internal fun <T> uniquePaginatedListKeys(
    items: List<T>,
    key: (T) -> Any,
): List<Any> {
    val originalKeys = items.map(key)
    if (originalKeys.size < 2) return originalKeys
    val reservedKeys = originalKeys.toHashSet()
    if (reservedKeys.size == originalKeys.size) return originalKeys

    val usedKeys = mutableSetOf<Any>()
    val duplicateOccurrences = mutableMapOf<Any, Int>()

    return originalKeys.map { original ->
        if (usedKeys.add(original)) {
            original
        } else {
            val occurrence = duplicateOccurrences.getOrElse(original) { 1 }
            duplicateOccurrences[original] = occurrence + 1
            uniqueDuplicatePaginatedListKey(original, occurrence, reservedKeys, usedKeys)
        }
    }
}

private fun uniqueDuplicatePaginatedListKey(
    original: Any,
    occurrence: Int,
    reservedKeys: Set<Any>,
    usedKeys: MutableSet<Any>,
): Any {
    var collision = 0
    while (true) {
        val candidate = "$DUPLICATE_KEY_PREFIX:$occurrence:$collision:$original"
        if (candidate !in reservedKeys && usedKeys.add(candidate)) {
            return candidate
        }
        collision++
    }
}

@Composable
private fun <T> LazyItemScope.PaginatedListItem(
    item: T,
    animateItemPlacement: Boolean,
    itemContent: @Composable LazyItemScope.(T) -> Unit,
) {
    Box(
        modifier = Modifier.animateItem(
            fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
            fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
            placementSpec = if (animateItemPlacement) spring(stiffness = Spring.StiffnessMediumLow) else null,
        ),
    ) {
        itemContent(item)
    }
}

@Composable
fun <T> PaginatedList(
    items: List<T>,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    listState: LazyListState = rememberLazyListState(),
    reverseLayout: Boolean = false,
    animateItemPlacement: Boolean = true,
    isEnd: () -> Boolean,
    footer: @Composable ((LazyListState) -> Unit)? = null,
    key: ((T) -> Any)? = null,
    topContent: LazyListScope.() -> Unit = {},
    bottomContent: LazyListScope.() -> Unit = {},
    isLoading: () -> Boolean,
    loadError: () -> String?,
    onRetry: () -> Unit,
    isRefreshFailure: () -> Boolean = { false },
    initialLoadingContent: (@Composable () -> Unit)? = null,
    canAutoLoadMore: Boolean = items.isNotEmpty(),
    emptyTitle: String = WidgetsStrings.emptyContent,
    showEndOfList: Boolean = true,
    itemContent: @Composable LazyItemScope.(T) -> Unit,
) {
    val displayedItems = items.toList()
    val settings = rememberSettingsStore()
    val showContentEndMarker by rememberObservedSetting(settings, PREF_SHOW_CONTENT_END_MARKER) {
        getBoolean(PREF_SHOW_CONTENT_END_MARKER, DEFAULT_SHOW_CONTENT_END_MARKER)
    }
    val shouldLoadMore by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItemsInfo = layoutInfo.visibleItemsInfo
            if (visibleItemsInfo.isEmpty()) {
                false
            } else {
                val lastVisibleItem = visibleItemsInfo.last()
                lastVisibleItem.index >= layoutInfo.totalItemsCount - 3
            }
        }
    }

    val loadMore by rememberUpdatedState(onLoadMore)
    val ended = isEnd()
    val loading = isLoading()
    val error = loadError()
    val refreshError = error?.takeIf { displayedItems.isNotEmpty() && isRefreshFailure() }
    LaunchedEffect(shouldLoadMore, displayedItems.size, canAutoLoadMore, ended, loading, error) {
        if (shouldLoadMore && canAutoLoadMore && !ended && !loading && error == null) {
            loadMore()
        }
    }

    val refreshViewports = LocalListRefreshViewports.current
    if (refreshViewports != null) {
        DisposableEffect(refreshViewports, listState, reverseLayout) {
            val viewport = ListRefreshViewport(listState, reverseLayout)
            refreshViewports.add(viewport)
            onDispose { refreshViewports.remove(viewport) }
        }
    }
    val a11yScrollScope = rememberCoroutineScope()

    fun scrollPage(forward: Boolean): Boolean {
        val canScroll = if (forward) listState.canScrollForward else listState.canScrollBackward
        if (!canScroll) return false
        val step = (listState.layoutInfo.viewportSize.height * 0.85f).coerceAtLeast(1f)
        a11yScrollScope.launch { listState.animateScrollBy(if (forward) step else -step) }
        return true
    }

    LazyColumn(
        state = listState,
        modifier = modifier.semantics {
            collectionInfo = CollectionInfo(rowCount = displayedItems.size, columnCount = 1)
            pageDown { scrollPage(forward = !reverseLayout) }
            pageUp { scrollPage(forward = reverseLayout) }
        },
        contentPadding = contentPadding,
        reverseLayout = reverseLayout,
    ) {
        topContent(this)

        val itemKeys = key?.let { uniquePaginatedListKeys(displayedItems, it) }
        itemsIndexed(displayedItems, key = itemKeys?.let { keys -> { index, _ -> keys[index] } }) { index, item ->
            // 提示随首条内容排版，避免插入独立列表项改变滚动锚点和曝光索引。
            if (index == 0 && refreshError != null) {
                AppMetadataLoadState(
                    isLoading = false,
                    errorMessage = refreshError,
                    hasContent = true,
                    onRetry = onRetry,
                    loadingTag = "paginated_list_refresh_loading",
                    errorTag = "paginated_list_refresh_failure",
                    retryTag = "paginated_list_refresh_retry",
                )
            }
            PaginatedListItem(item, animateItemPlacement, itemContent)
        }

        bottomContent(this)

        item {
            if (refreshError != null) return@item
            when {
                error != null -> {
                    AppEmptyState(
                        title = WidgetsStrings.loadFailed,
                        description = error,
                        action = { AppTextButton(WidgetsStrings.retry, onRetry) },
                    )
                }

                loading && displayedItems.isEmpty() && initialLoadingContent != null -> {
                    if (LocalPullToRefreshViewModel.current?.isPullToRefresh != true && !LocalPullToRefreshIndicatorVisible.current) {
                        initialLoadingContent()
                    }
                }

                loading -> {
                    (footer ?: ProgressIndicatorFooter).invoke(listState)
                }

                ended && displayedItems.isEmpty() -> {
                    AppEmptyState(
                        title = emptyTitle,
                        modifier = Modifier.padding(top = AppDimens.Space24),
                    )
                }

                ended && showEndOfList && !showContentEndMarker -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppDimens.Space16),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = WidgetsStrings.endOfList,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        if (ended && showEndOfList && !loading && error == null && displayedItems.isNotEmpty() && showContentEndMarker) {
            pageTurnContentEndMarker()
        }
    }
}
