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

package com.github.zly2006.zhihu.ui.subscreens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.AIGC_MARKING_ENABLED_PREFERENCE_KEY
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.notification.NotificationType
import com.github.zly2006.zhihu.platform.isAnswerSwipeSupported
import com.github.zly2006.zhihu.platform.isPageTurnSupported
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.theme.UI_STYLE_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.ARTICLE_USE_WEBVIEW_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.COMMENT_STYLE_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.COMMENT_SYNC_TO_PIN_DEFAULT_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppLargeTopAppBar
import com.github.zly2006.zhihu.ui.components.AppOutlinedTextField
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.DISABLE_BOTTOM_SHEET_ROUNDED_CORNERS_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.viewmodel.QUALITY_FILTER_MODE_PREFERENCE_KEY

const val SETTINGS_SEARCH_INPUT_TAG = "settingsSearch.input"
const val SETTINGS_SEARCH_RESULTS_TAG = "settingsSearch.results"

private data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val section: String,
    val description: String,
    val destination: NavDestination,
    val keywords: List<String> = emptyList(),
) {
    fun matches(query: String): Boolean {
        val normalizedTerms = query
            .trim()
            .lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (normalizedTerms.isEmpty()) return true
        val searchableText = buildString {
            append(title)
            append('\n')
            append(section)
            append('\n')
            append(description)
            if (keywords.isNotEmpty()) {
                append('\n')
                append(keywords.joinToString(" "))
            }
        }.lowercase()
        return normalizedTerms.all(searchableText::contains)
    }
}

private fun appearanceEntry(
    id: String,
    title: String,
    description: String,
    settingKey: String,
    keywords: List<String> = emptyList(),
): SettingsSearchEntry = SettingsSearchEntry(
    id = id,
    title = title,
    section = "外观与阅读体验",
    description = description,
    destination = Account.AppearanceSettings(setting = settingKey),
    keywords = keywords,
)

private fun recommendEntry(
    id: String,
    title: String,
    description: String,
    settingKey: String,
    keywords: List<String> = emptyList(),
): SettingsSearchEntry = SettingsSearchEntry(
    id = id,
    title = title,
    section = "推荐系统与内容过滤",
    description = description,
    destination = Account.RecommendSettings(setting = settingKey),
    keywords = keywords,
)

private fun systemEntry(
    id: String,
    title: String,
    description: String,
    settingKey: String,
    keywords: List<String> = emptyList(),
): SettingsSearchEntry = SettingsSearchEntry(
    id = id,
    title = title,
    section = "系统与更新",
    description = description,
    destination = Account.SystemAndUpdateSettings(setting = settingKey),
    keywords = keywords,
)

private fun notificationEntry(
    id: String,
    title: String,
    description: String,
    settingKey: String,
    keywords: List<String> = emptyList(),
): SettingsSearchEntry = SettingsSearchEntry(
    id = id,
    title = title,
    section = "通知设置",
    description = description,
    destination = Notification.NotificationSettings(setting = settingKey),
    keywords = keywords,
)

private val settingsSearchEntries = buildList {
    add(appearanceEntry("appearance.uiStyle", "界面风格", "在 Material 3、Miuix 与 Liquid Glass 之间实时切换。", UI_STYLE_PREFERENCE_KEY, listOf("皮肤", "主题风格", "液态玻璃", "Liquid Glass", "Miuix", "HyperOS", "Material")))
    add(appearanceEntry("appearance.nightMode", "主题模式", "切换浅色、深色或跟随系统。", "nightMode", listOf("夜间模式", "深色模式", "暗色模式", "浅色模式", "跟随系统")))
    add(appearanceEntry("appearance.dynamicColor", "使用 Material You 动态取色", "Android 12+ 根据系统壁纸取色。", "dynamicColor", listOf("动态颜色", "壁纸取色", "主题色")))
    add(appearanceEntry("appearance.landscapeListDetail", "横屏双栏布局", "控制平板和电脑横屏时是否同时显示列表与详情。", LANDSCAPE_LIST_DETAIL_PREFERENCE_KEY, listOf("双栏", "分栏", "平板", "横屏")))
    add(appearanceEntry("appearance.bottomSheetCorners", "禁用 popup 圆角", "评论等 popup 顶部改为直角。", DISABLE_BOTTOM_SHEET_ROUNDED_CORNERS_PREFERENCE_KEY, listOf("评论圆角", "popup", "直角")))
    add(appearanceEntry("appearance.commentStyle", "评论区样式", "切换默认或简洁评论输入栏样式。", COMMENT_STYLE_PREFERENCE_KEY, listOf("评论", "简洁", "输入框", "发送按钮")))
    add(appearanceEntry("appearance.commentSyncToPinDefault", "默认同步评论到想法", "开启后发评论时默认勾选同步到想法。", COMMENT_SYNC_TO_PIN_DEFAULT_PREFERENCE_KEY, listOf("评论", "同步", "想法", "转发")))
    add(appearanceEntry("appearance.fontScale", "字号与行高", "调整正文阅读字号和行距。", "fontScale", listOf("字体大小", "内容字体", "正文字号", "行距")))
    add(appearanceEntry("appearance.mathFont", "公式字体", "导入并选择 OpenType 数学字体。", "selectedMathFont", listOf("公式", "数学", "字体", "OTF", "TTF")))
    add(appearanceEntry("appearance.showFeedThumbnail", "显示 Feed 卡片缩略图", "控制信息流卡片图片显示。", "showFeedThumbnail", listOf("图片", "封面")))
    add(appearanceEntry("appearance.showRefreshFab", "显示刷新 FAB 按钮", "控制首页和列表的浮动刷新按钮。", "showRefreshFab", listOf("刷新按钮", "浮动按钮")))
    add(appearanceEntry("appearance.feedCardStyle", "信息流样式", "切换卡片或分割线样式。", "feedCardStyle", listOf("Feed", "列表样式", "卡片样式", "分割线")))
    add(appearanceEntry("appearance.webviewRender", "使用 WebView 显示文章", "切换文章、回答、想法正文渲染方式。", ARTICLE_USE_WEBVIEW_PREFERENCE_KEY))
    add(appearanceEntry("appearance.titleAutoHide", "自动隐藏回答标题", "阅读时自动收起顶部标题。", "titleAutoHide", listOf("标题栏")))
    add(appearanceEntry("appearance.autoHideArticleBottomBar", "自动隐藏回答底部按钮", "滚动阅读时自动隐藏底部操作栏。", "autoHideArticleBottomBar"))
    add(appearanceEntry("appearance.buttonSkipAnswer", "显示跳转下一个回答按钮", "在回答页显示快速跳转按钮。", "buttonSkipAnswer", listOf("下一个回答")))
    add(appearanceEntry("appearance.pinAnswerDate", "置顶回答日期", "调整回答日期在正文中的位置。", "pinAnswerDate"))
    if (isAnswerSwipeSupported) {
        add(appearanceEntry("appearance.answerSwitchMode", "回答切换手势", "设置回答之间的上下或左右切换。", "answerSwitchMode", listOf("手势", "上下滑动", "左右滑动", "切换回答")))
    }
    if (isPageTurnSupported) {
        add(appearanceEntry("appearance.pageTurnVolume", "音量键翻页", "在支持翻页的可滚动页面使用物理按键翻页。", PREF_VOLUME_KEY_PAGE_TURN, listOf("电纸书", "翻页")))
        add(appearanceEntry("appearance.pageTurnSwitchAnswer", "翻页切换回答", "在回答顶部或底部继续翻页，切换到相邻回答。", PREF_PAGE_TURN_SWITCH_ANSWER, listOf("电纸书", "翻页", "上一个回答", "下一个回答")))
        add(appearanceEntry("appearance.pageTurnFab", "显示翻页悬浮按钮", "在支持翻页的可滚动页面显示上下翻页按钮。", PREF_SHOW_PAGE_TURN_FAB, listOf("电纸书", "翻页")))
        add(appearanceEntry("appearance.pageTurnDistance", "翻页距离", "设置每次滚动占可见区域的比例。", PREF_PAGE_TURN_PERCENT, listOf("电纸书", "翻页", "重叠")))
        add(appearanceEntry("appearance.pageTurnGuide", "显示翻页位置线", "标记相邻两页的重叠位置。", PREF_SHOW_PAGE_TURN_GUIDE, listOf("电纸书", "翻页", "引导线")))
        add(appearanceEntry("appearance.contentEndMarker", "显示内容结束标记", "方便电纸书用户确定内容结束。", PREF_SHOW_CONTENT_END_MARKER, listOf("电纸书", "翻页", "阅读结束", "内容末尾")))
    }
    add(appearanceEntry("appearance.answerDoubleTapAction", "双击回答动作", "设置双击正文后的默认动作。", ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY, listOf("双击")))
    add(
        appearanceEntry(
            "appearance.bottomBar",
            "底部导航栏",
            "启动页、底栏显示页面和底栏行为。",
            APPEARANCE_SETTINGS_BOTTOM_BAR_SECTION_KEY,
            listOf(
                "启动默认页面",
                "底部栏",
                "主页",
                "首页",
                "关注",
                "日报",
                "热榜",
                "历史",
                "浏览历史",
                "收藏",
                "收藏夹",
                "账号",
                "回到顶部",
                "双击刷新",
                "自动隐藏底栏",
            ),
        ),
    )
    add(appearanceEntry("appearance.shareAction", "分享操作", "设置分享按钮默认复制、分享或询问。", "shareAction", listOf("复制链接", "分享链接", "分享按钮")))
    add(appearanceEntry("appearance.showSearchHotSearch", "搜索界面显示热搜", "控制搜索页空查询时是否展示热搜。", "showSearchHotSearch", listOf("热搜")))
    add(appearanceEntry("appearance.showSearchHistory", "记录并显示搜索历史", "控制搜索历史记录和展示。", "showSearchHistory", listOf("搜索记录", "历史记录", "清除搜索历史")))
    add(appearanceEntry("appearance.customNavHost", "使用自定义导航", "切换实验性的导航实现。", "use_custom_nav_host"))
    add(appearanceEntry("appearance.predictiveBack", "启用预测性返回", "控制 Android 预测性返回动画。", "enable_predictive_back", listOf("返回手势")))
    add(appearanceEntry("appearance.duo3", "123Duo3 新 UI", "集中管理 Duo3 视觉和交互开关。", "123Duo3", listOf("新UI", "Duo3")))

    add(recommendEntry("recommend.recommendationMode", "推荐算法", "选择 Web、Android、本地或混合推荐。", "recommendationMode", listOf("推荐来源", "Web 推荐", "Android 推荐", "本地推荐", "混合推荐")))
    add(recommendEntry("recommend.loginForRecommendation", "推荐内容时登录", "获取推荐内容时是否带登录凭证。", "loginForRecommendation"))
    add(recommendEntry("recommend.qualityFilterMode", "质量屏蔽", "选择不屏蔽、显示屏蔽规则或直接隐藏低质量内容。", QUALITY_FILTER_MODE_PREFERENCE_KEY, listOf("低质量", "屏蔽规则", "隐藏")))
    add(recommendEntry("recommend.enableContentFilter", "启用智能内容过滤", "过滤重复出现但未点击内容。", "enableContentFilter"))
    add(recommendEntry("recommend.filterFollowedUserContent", "过滤已关注用户内容", "控制是否过滤已关注用户的内容。", "filterFollowedUserContent"))
    add(recommendEntry("recommend.enableKeywordBlocking", "启用关键词屏蔽", "按关键词过滤内容。", "enableKeywordBlocking", listOf("关键词", "屏蔽词")))
    add(recommendEntry("recommend.enableUserBlocking", "启用用户屏蔽", "按用户过滤内容。", "enableUserBlocking", listOf("作者屏蔽", "屏蔽用户")))
    add(recommendEntry("recommend.enableTopicBlocking", "启用主题屏蔽", "按命中主题过滤内容。", "enableTopicBlocking", listOf("话题屏蔽", "屏蔽话题")))
    add(recommendEntry("recommend.topicBlockingThreshold", "主题屏蔽阈值", "设置命中多少个被屏蔽主题后才过滤内容。", "topicBlockingThreshold", listOf("主题阈值")))
    add(recommendEntry("recommend.blockZhihuAdPlatform", "屏蔽知乎广告平台内容", "过滤知乎广告平台推广内容。", "blockZhihuAdPlatform", listOf("广告")))
    add(recommendEntry("recommend.blockZhihuSchool", "屏蔽知乎学堂内容", "过滤知乎学堂和教育推广内容。", "blockZhihuSchool", listOf("学堂")))
    add(recommendEntry("recommend.blockWeChatOfficialAccount", "屏蔽微信公众号文章", "过滤微信公众号外链内容。", "blockWeChatOfficialAccount", listOf("微信")))
    add(recommendEntry("recommend.blockPaidContent", "屏蔽知乎盐选付费内容", "过滤会员付费内容。", "blockPaidContent", listOf("盐选", "付费")))
    add(recommendEntry("recommend.reverseBlock", "反向屏蔽", "只保留广告和付费内容的调试模式。", "reverseBlock"))
    add(
        SettingsSearchEntry(
            id = "recommend.blocklist",
            title = "管理屏蔽列表",
            section = "推荐系统与内容过滤",
            description = "管理关键词、用户和主题屏蔽。",
            destination = Account.RecommendSettings.Blocklist,
            keywords = listOf("黑名单", "屏蔽词", "屏蔽用户", "屏蔽话题"),
        ),
    )
    add(
        SettingsSearchEntry(
            id = "recommend.blockedHistory",
            title = "屏蔽记录",
            section = "推荐系统与内容过滤",
            description = "查看最近被过滤的内容。",
            destination = Account.RecommendSettings.BlockedFeedHistory,
            keywords = listOf("过滤记录"),
        ),
    )

    add(systemEntry("system.githubToken", "GitHub Token", "配置更新检查时使用的 GitHub API 令牌。", "githubToken", listOf("限速", "更新检查", "令牌")))
    add(systemEntry("system.checkNightlyUpdates", "检查 Nightly 版本更新", "检查每日构建版本。", "checkNightlyUpdates", listOf("每日构建")))
    add(systemEntry("system.allowTelemetry", "允许发送遥测统计数据", "控制匿名使用统计。", "allowTelemetry", listOf("统计", "隐私", "数据收集", "使用数据")))
    add(systemEntry("system.aigcMarking", "启用 AIGC 标记", "开启后可查看其他用户对内容是否疑似 AIGC 的标记。", AIGC_MARKING_ENABLED_PREFERENCE_KEY, listOf("AI", "AIGC")))
    add(systemEntry("system.reminder", "防沉迷提醒", "设置连续使用提醒的间隔。", CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY, listOf("连续使用", "休息提醒")))
    if (platformName == "macOS") {
        add(
            systemEntry(
                "system.macosQuitOnWindowClose",
                "关闭窗口时退出应用",
                "关闭最后一个窗口时同时退出 macOS 应用；默认关闭。",
                MACOS_QUIT_ON_WINDOW_CLOSE_PREFERENCE_KEY,
                listOf("macOS", "退出应用", "关闭窗口", "退出程序"),
            ),
        )
    }

    add(notificationEntry("notification.autoMarkAsRead", "打开通知自动已读", "进入通知页后自动标记当前批次为已读。", "autoMarkAsRead", listOf("已读", "标记已读")))
    add(notificationEntry("notification.unreadBadge", "显示未读红点", "控制首页和账号入口的未读角标。", "unreadBadge", listOf("角标", "红点", "未读数")))
    add(notificationEntry("notification.systemNotifications", "系统通知", "控制是否向系统发送各类通知。", "systemNotifications", NotificationType.entries.map { it.displayName }))
    add(notificationEntry("notification.displayInAppNotifications", "应用内显示", "控制通知页展示哪些通知类型。", "displayInAppNotifications", NotificationType.entries.map { it.displayName }))

    add(
        SettingsSearchEntry(
            id = "developer.page",
            title = "开发者选项",
            section = "开发者",
            description = "调试、签名、Cookie 和实验入口。",
            destination = Account.DeveloperSettings,
            keywords = listOf("Cookie", "调试", "签名请求", "验证登录", "刷新Token"),
        ),
    )
    add(
        SettingsSearchEntry(
            id = "about.licenses",
            title = "开源许可",
            section = "关于",
            description = "查看第三方组件许可证。",
            destination = Account.OpenSourceLicenses,
            keywords = listOf("许可证"),
        ),
    )
}

/**
 * 设置搜索页。
 *
 * 这里维护的是“可搜索标签 -> 已有设置页 route”的轻量索引，不复制设置项实现。新增设置如果已经支持 `settingKey`
 * 高亮，应补一条索引；不支持高亮的页面级入口只跳到对应页面。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSearchScreen() {
    val navigator = LocalNavigator.current
    val settings = rememberSettingsStore()
    var query by rememberSaveable { mutableStateOf("") }
    var developerModeEnabled by remember {
        mutableStateOf(settings.getBoolean("developer", false))
    }
    DisposableEffect(settings) {
        val subscription = settings.observeKeyChanges { key ->
            if (key == "developer") {
                developerModeEnabled = settings.getBoolean("developer", false)
            }
        }
        onDispose(subscription::close)
    }
    val results = remember(query, developerModeEnabled) {
        settingsSearchEntries
            .filter { entry -> entry.id != "developer.page" || developerModeEnabled }
            .filter { entry -> entry.matches(query) }
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val pageTurnTarget = rememberPageTurnTarget(listState, enabled = true)

    AppScaffold(
        settingsAmbientBackground = true,
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            AppLargeTopAppBar(
                title = { Text("搜索设置项") },
                navigationIcon = {
                    AppIconButton(
                        onClick = navigator.onNavigateBack,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors().copy(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .pageTurnViewportWithGuide(pageTurnTarget, innerPadding)
                .testTag(SETTINGS_SEARCH_RESULTS_TAG),
            contentPadding = innerPadding,
            state = listState,
        ) {
            item {
                AppOutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 8.dp, bottom = 16.dp)
                        .testTag(SETTINGS_SEARCH_INPUT_TAG),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("搜索设置名称或关键词") },
                    singleLine = true,
                )
            }

            if (results.isEmpty()) {
                item {
                    Text(
                        text = "没有找到相关设置",
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(
                    items = results,
                    key = { it.id },
                ) { entry ->
                    SettingItemGroup {
                        SettingItem(
                            modifier = Modifier.testTag("settingsSearch.result.${entry.id}"),
                            title = {
                                Column {
                                    Text(entry.title)
                                    Text(
                                        text = entry.section,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                            description = {
                                Text(entry.description)
                            },
                            onClick = {
                                if (entry.id != "developer.page" || settings.getBoolean("developer", false)) {
                                    navigator.onNavigate(entry.destination)
                                }
                            },
                            endAction = {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
