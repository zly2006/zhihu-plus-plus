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

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import coil3.compose.LocalPlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.navDestination
import com.github.zly2006.zhihu.data.plainSearchText
import com.github.zly2006.zhihu.data.prepareNavigation
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.platform.UserMessageDuration
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.LocalSelectedContentDestination
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.ui.subscreens.FEED_CARD_STYLE_PREFERENCE_KEY
import io.ktor.util.PlatformUtils
import kotlinx.coroutines.flow.first

const val FEED_CARD_PREVIEW_TAG = "feed_card_preview"
const val FEED_CARD_PREVIEW_CLOSE_TAG = "feed_card_preview_close"
const val FEED_CARD_PREVIEW_OPEN_TAG = "feed_card_preview_open"

/** 实际承载内容的底色；透明分割线条目继承列表提供的背景。 */
val LocalFeedItemSurfaceColor = compositionLocalOf { Color.Unspecified }

/**
 * 两套皮肤共用完整标题、摘要和作者层级；卡片与分割线外观均支持长按预览列表内容。
 * 默认点击保留导航目标与阅读队列来源，页面可以提供独立点击行为和业务菜单。
 */
@Composable
fun FeedCard(
    item: FeedDisplayItem,
    modifier: Modifier = Modifier,
    readingQueueSourceId: String? = null,
    thumbnailUrl: String? = null,
    horizontalPadding: Dp = Dp.Unspecified,
    menuItems: @Composable ColumnScope.(dismissMenu: () -> Unit) -> Unit = { _ -> },
    showSourceLabel: Boolean = false,
    titleTrailingContent: (@Composable () -> Unit)? = null,
    cardBody: (@Composable (showImages: Boolean, moreMenu: @Composable () -> Unit) -> Unit)? = null,
    prominentMetadata: (@Composable () -> Unit)? = null,
    /** 卡片点击执行原地操作（例如批量选择）时，用实际命令代替「查看内容」。 */
    previewActionLabel: String? = null,
    previewActionEnabled: Boolean = true,
    detailsContent: (@Composable () -> Unit)? = null,
    /**
     * 默认点击行为：优先跳转到信息流条目的详情页；如果只能识别为外链则打开外链，否则提示暂不支持。
     */
    onClick: ((item: FeedDisplayItem, destination: NavDestination?) -> Unit)? = null,
) {
    val navigator = LocalNavigator.current
    val uriHandler = LocalUriHandler.current
    val userMessages = rememberUserMessageSink()
    val settings = rememberSettingsStore()
    val selectedDestination = LocalSelectedContentDestination.current
    var showMenu by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var restoreCardFocus by remember { mutableStateOf(false) }
    val cardFocus = remember { FocusRequester() }
    val window = LocalWindowInfo.current
    LaunchedEffect(showPreview, window) {
        if (!showPreview && restoreCardFocus) {
            snapshotFlow { window.isWindowFocused }.first { it }
            withFrameNanos { }
            cardFocus.requestFocus()
            restoreCardFocus = false
        }
    }
    val imageContext = LocalPlatformContext.current
    val thumbnailModel = remember(imageContext, thumbnailUrl) {
        thumbnailUrl?.takeIf { it.isNotBlank() }?.let {
            ImageRequest
                .Builder(imageContext)
                .data(it)
                .apply {
                    /** 部分缩略图拒绝非浏览器 UA；Web 由浏览器设置该请求头。 */
                    if (!PlatformUtils.IS_BROWSER) httpHeaders(NetworkHeaders.Builder().set("User-Agent", "Mozilla/5.0").build())
                }.build()
        }
    }
    val showFeedThumbnail by rememberObservedSetting(settings, "showFeedThumbnail") {
        getBoolean("showFeedThumbnail", true)
    }
    val pinImages = (item.feed?.target as? Feed.PinTarget)
        ?.content
        ?.filterIsInstance<DataHolder.Pin.ContentImage>()
        .orEmpty()
    val isSelected = item.navDestination != null && item.navDestination == selectedDestination
    val performClick: (FeedDisplayItem) -> Unit = { clickedItem ->
        val destination = clickedItem.prepareNavigation(readingQueueSourceId)
        if (onClick != null) {
            onClick(clickedItem, destination)
        } else {
            destination?.let(navigator.onNavigate) ?: run {
                val contentUrl = clickedItem.content
                if (contentUrl?.startsWith("http") == true) {
                    uriHandler.openUri(contentUrl)
                } else {
                    userMessages.showMessage(WidgetsStrings.unsupportedContent, UserMessageDuration.Short)
                }
            }
        }
    }
    val moreMenu: @Composable () -> Unit = {
        FeedCardMenuBox(item, showMenu, { showMenu = it }, menuItems)
    }
    val cardContent: @Composable () -> Unit = {
        if (cardBody != null && !item.isFiltered) {
            cardBody(showFeedThumbnail, moreMenu)
        } else {
            FeedCardContent(
                item = item,
                showFeedThumbnail = showFeedThumbnail,
                thumbnailModel = thumbnailModel,
                pinImages = pinImages,
                moreMenu = moreMenu,
                showSourceLabel = showSourceLabel,
                titleTrailingContent = titleTrailingContent,
                prominentMetadata = prominentMetadata,
                detailsContent = detailsContent,
            )
        }
    }
    if (showPreview) {
        val pinCover = pinImages.firstOrNull()?.let { it.thumbnail.ifBlank { it.url } }?.takeIf(String::isNotBlank)
        val cover = thumbnailUrl?.takeIf(String::isNotBlank) ?: pinCover
        FeedCardPreviewDialog(
            item = item,
            coverUrl = cover,
            coverDescription = if (pinCover != null && cover == pinCover) WidgetsStrings.pinImagePosition(1, pinImages.size) else null,
            actionLabel = previewActionLabel ?: ReaderStrings.viewContent,
            actionEnabled = previewActionEnabled,
            onDismissRequest = {
                restoreCardFocus = true
                showPreview = false
            },
            onOpen = {
                restoreCardFocus = previewActionLabel != null
                showPreview = false
                performClick(item)
            },
        )
    }

    val cardLabel = item.feed.plainSearchText(item.title).takeIf(String::isNotBlank)
        ?: item.summary?.let { item.feed.plainSearchText(it) }?.takeIf(String::isNotBlank)
        ?: item.feed.plainSearchText(item.displayDetails).takeIf(String::isNotBlank)
        ?: DomainStrings.untitled
    FeedItemSurface(
        modifier = modifier
            .focusRequester(cardFocus)
            .semantics(mergeDescendants = true) {
                contentDescription = cardLabel
                selected = isSelected
                if (menuItems != null || item.feed != null) {
                    customActions = listOf(
                        CustomAccessibilityAction(WidgetsStrings.moreOptions) {
                            showMenu = true
                            true
                        },
                    )
                }
            },
        horizontalPadding = horizontalPadding,
        onClick = { performClick(item) },
        onClickLabel = previewActionLabel ?: ReaderStrings.viewContent,
        // combinedClickable 也将聚焦后的长按确认键交给同一预览动作。
        onLongClick = { showPreview = true },
        onLongClickLabel = WidgetsStrings.previewContent,
        content = cardContent,
    )
}

@Composable
fun usesFeedCards(): Boolean {
    val settings = rememberSettingsStore()
    val cards by rememberObservedSetting(settings, FEED_CARD_STYLE_PREFERENCE_KEY) {
        getString(FEED_CARD_STYLE_PREFERENCE_KEY, "card") != "divider"
    }
    return cards
}

/** 统一列表条目的外观与内外间距。 */
@Composable
fun FeedItemSurface(
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = Dp.Unspecified,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    containerTint: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    val cards = usesFeedCards()
    val isMiuix = settingSkinIsMiuix()
    val resolvedHorizontalPadding = if (horizontalPadding == Dp.Unspecified) {
        if (isMiuix) AppDimens.FeedCardHorizontalPaddingMiuix else AppDimens.FeedCardHorizontalPaddingM3e
    } else {
        horizontalPadding
    }
    val outline = if (cards) CardDefaults.shape else RectangleShape
    val clickModifier = if ((onClick != null || onLongClick != null) && (!cards || !isMiuix)) {
        Modifier.clip(outline).combinedClickable(
            interactionSource = null,
            indication = contentClickFeedback(outline),
            role = Role.Button,
            onClickLabel = onClickLabel,
            onLongClickLabel = onLongClickLabel,
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick,
        )
    } else {
        Modifier
    }
    if (!cards) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RectangleShape)
                .background(containerTint)
                .then(clickModifier),
        ) {
            Column(
                Modifier
                    .padding(horizontal = resolvedHorizontalPadding)
                    .padding(
                        start = AppDimens.FeedCardContentHorizontalPadding,
                        top = AppDimens.FeedCardContentTopPadding,
                        end = AppDimens.FeedCardContentHorizontalPadding,
                        bottom = AppDimens.FeedCardContentBottomPadding,
                    ),
            ) {
                content()
            }
            HorizontalDivider(
                thickness = AppDimens.DividerThickness,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
        return
    }

    if (isMiuix) {
        MiuixFeedCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(
                    horizontal = resolvedHorizontalPadding,
                    vertical = AppDimens.FeedCardVerticalSpacingMiuix,
                ),
            onClick = onClick,
            onLongClick = onLongClick,
            onClickLabel = onClickLabel,
            onLongClickLabel = onLongClickLabel,
            containerTint = containerTint,
            content = content,
        )
        return
    }

    val containerColor = containerTint.compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)
    val colors = CardDefaults.cardColors(containerColor = containerColor)
    val elevation = CardDefaults.cardElevation(defaultElevation = AppDimens.ElevationNone)
    val cardModifier = modifier.fillMaxWidth().padding(horizontal = resolvedHorizontalPadding, vertical = AppDimens.FeedCardVerticalSpacingM3e)
    val cardBody: @Composable ColumnScope.() -> Unit = {
        Column(
            Modifier.padding(
                start = AppDimens.FeedCardContentHorizontalPadding,
                top = AppDimens.FeedCardContentTopPadding,
                end = AppDimens.FeedCardContentHorizontalPadding,
                bottom = AppDimens.FeedCardContentBottomPadding,
            ),
        ) {
            CompositionLocalProvider(LocalFeedItemSurfaceColor provides containerColor) {
                content()
            }
        }
    }
    Card(modifier = cardModifier.then(clickModifier), colors = colors, elevation = elevation, content = cardBody)
}
