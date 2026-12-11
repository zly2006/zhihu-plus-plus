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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar as MiuixSmallTopAppBar
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixNativeTopBar

private val glassTopBarContentPadding = Modifier.padding(horizontal = AppDimens.Space4, vertical = AppDimens.Space8)

@Composable
actual fun AppOverlayHost(content: @Composable () -> Unit) {
    /** 同树 popup 必须绘制在背景 blur 外；此宿主不能登记玻璃采样源，避免悬浮控件采样自身。 */
    MiuixScaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { AppTextContextMenuSkin(content) }
}

@Composable
internal actual fun AppScaffoldSkinHost(
    modifier: Modifier,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    floatingActionButton: @Composable () -> Unit,
    snackbarHost: @Composable () -> Unit,
    containerColor: Color,
    contentWindowInsets: WindowInsets,
    content: @Composable (PaddingValues) -> Unit,
) {
    MiuixScaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        floatingActionButton = floatingActionButton,
        snackbarHost = snackbarHost,
        containerColor = containerColor,
        contentWindowInsets = contentWindowInsets,
        content = content,
    )
}

@Composable
internal actual fun MiuixTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    centered: Boolean,
    windowInsets: WindowInsets,
) {
    val useGlass = useMiuixHyperOS4Style()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .appGlassBlur(
                shape = RectangleShape,
                tint = LocalAppSkinTokens.current.surfaceContainer.copy(alpha = 0.30f),
            ).background(appGlassContainerColor(LocalAppSkinTokens.current.surface))
            .windowInsetsPadding(windowInsets),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (useGlass) glassTopBarContentPadding else Modifier)
                .heightIn(min = if (useGlass) TopAppBarDefaults.CollapsedHeight else AppDimens.MiuixTopBarHeight)
                .padding(
                    start = if (useGlass) GlassTopAppBarDefaults.HorizontalPadding else TopAppBarDefaults.NavigationIconPadding,
                    end = if (useGlass) GlassTopAppBarDefaults.HorizontalPadding else TopAppBarDefaults.ActionIconPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigationIcon()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = AppDimens.TopBarTitleHorizontalPadding),
                contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
            ) {
                ProvideTextStyle(LocalAppSkinTokens.current.title3, content = title)
            }
            MiuixTopBarActions(content = actions)
        }
    }
}

@Composable
private fun MiuixTopBarActions(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier,
        horizontalArrangement = if (useMiuixHyperOS4Style()) Arrangement.spacedBy(AppDimens.Space8) else Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

internal actual class MiuixPageTitleBarScrollState internal constructor(
    internal val state: ScrollBehavior,
) {
    actual val nestedScrollConnection: NestedScrollConnection
        get() = state.nestedScrollConnection

    actual fun collapse() {
        state.state.heightOffset = state.state.heightOffsetLimit
    }

    actual fun expand() {
        state.state.heightOffset = 0f
        state.state.contentOffset = 0f
    }
}

@Composable
internal actual fun rememberMiuixPageTitleBarScrollState(): MiuixPageTitleBarScrollState {
    val state = MiuixScrollBehavior()
    return remember(state) { MiuixPageTitleBarScrollState(state) }
}

@Composable
internal actual fun MiuixPageTitleBar(
    title: String,
    modifier: Modifier,
    subtitle: String?,
    titleTag: String?,
    scrollState: MiuixPageTitleBarScrollState?,
    onBack: (() -> Unit)?,
    backTag: String?,
    containerColor: Color,
    multilineTitle: Boolean,
    onTitleClick: (() -> Unit)?,
    onExpandedTitleClick: (() -> Unit)?,
    onTitleDoubleClick: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
) {
    val useGlass = useMiuixHyperOS4Style()
    val state = scrollState?.state?.state
    val expandedTitleClick = if (multilineTitle) onExpandedTitleClick ?: onTitleClick else onTitleClick
    val hasCollapsedTitleAction = onTitleClick != null || onTitleDoubleClick != null
    val hasTitleAction = hasCollapsedTitleAction || expandedTitleClick != null
    val titleMeasure = if ((multilineTitle || useGlass) && state != null) {
        Modifier.layout { measurable, constraints ->
            /** 原生布局测量大标题时写入实际范围，但不会修正旧偏移。 */
            val previousLimit = state.heightOffsetLimit
            val bar = measurable.measure(constraints)
            if (state.heightOffsetLimit != previousLimit) {
                state.heightOffset = rebasedTitleBarOffset(state.heightOffset, previousLimit, state.heightOffsetLimit)
            }
            layout(bar.width, bar.height) { bar.placeRelative(0, 0) }
        }
    } else {
        Modifier
    }
    var navigationWidth by remember { mutableIntStateOf(-1) }
    var actionsWidth by remember { mutableIntStateOf(-1) }
    val collapsedTitleVisible by remember(scrollState) {
        derivedStateOf { (scrollState?.state?.state?.collapsedFraction ?: 0f) * 3f >= 1f }
    }
    val navigation: @Composable () -> Unit = {
        Box(if (hasCollapsedTitleAction) Modifier.onSizeChanged { navigationWidth = it.width } else Modifier) {
            onBack?.let {
                val button = backTag?.let { tag -> Modifier.testTag(tag) } ?: Modifier
                if (useGlass) {
                    MiuixBackButton(it, button, Icons.AutoMirrored.Filled.ArrowBack, WidgetsStrings.goBack)
                } else {
                    AppBackButton(it, modifier = button)
                }
            }
        }
    }
    val actionRow: @Composable RowScope.() -> Unit = {
        MiuixTopBarActions(
            if (hasCollapsedTitleAction) Modifier.onSizeChanged { actionsWidth = it.width } else Modifier,
            content = actions,
        )
    }
    val foreground = if (useGlass) glassTopBarContentPadding else Modifier
    Box(
        modifier.then(if (!hasTitleAction && titleTag != null) Modifier.testTag(titleTag) else Modifier),
        propagateMinConstraints = true,
    ) {
        if (useGlass) {
            val backdrop = miuixGlassBackdrop()
            GlassTopAppBar(
                title = title,
                largeTitle = title,
                subtitle = subtitle.orEmpty(),
                modifier = if (backdrop == null) titleMeasure.background(containerColor) else titleMeasure,
                backdrop = backdrop,
                style = GlassDefaults.style(LocalAppTheme.current.isDarkTheme),
                progressiveBlur = true,
                bandBrush = GlassTopAppBarDefaults.bandBrush(containerColor),
                contentModifier = foreground,
                scrollBehavior = scrollState?.state,
                navigationIcon = navigation,
                actions = actionRow,
            )
        } else {
            MiuixNativeTopBar(
                title = title,
                modifier = titleMeasure.appGlassBlur(shape = RectangleShape, tint = containerColor.copy(alpha = 0.30f)),
                color = appGlassContainerColor(containerColor),
                titleColor = LocalAppSkinTokens.current.onSurface,
                largeTitle = title,
                largeTitleColor = LocalAppSkinTokens.current.onSurface,
                subtitle = subtitle.orEmpty(),
                subtitleColor = LocalAppSkinTokens.current.onSurfaceVariantSummary,
                scrollBehavior = scrollState?.state,
                titlePadding = if (multilineTitle) AppDimens.PageHorizontalPadding else TopAppBarDefaults.TitlePadding,
                navigationIcon = navigation,
                actions = actionRow,
            )
        }
        if (hasTitleAction) {
            MiuixTitleHitArea(
                title = title,
                titleTag = titleTag,
                useGlass = useGlass,
                foreground = foreground,
                expanded = !collapsedTitleVisible,
                navigationWidth = navigationWidth,
                actionsWidth = actionsWidth,
                onTitleClick = if (collapsedTitleVisible) onTitleClick else expandedTitleClick,
                onTitleDoubleClick = onTitleDoubleClick,
            )
        }
    }
}

/** 原生顶栏只接收字符串；标题热区避开安全边距和实际测量的操作区。 */
@Composable
private fun BoxScope.MiuixTitleHitArea(
    title: String,
    titleTag: String?,
    useGlass: Boolean,
    expanded: Boolean,
    navigationWidth: Int,
    actionsWidth: Int,
    onTitleDoubleClick: (() -> Unit)?,
    foreground: Modifier,
    onTitleClick: (() -> Unit)? = null,
) {
    if (!expanded && (navigationWidth < 0 || actionsWidth < 0)) return
    val hitArea = Modifier
        .matchParentSize()
        .then(foreground)
        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
    val titleModifier = (titleTag?.let { Modifier.testTag(it) } ?: Modifier)
        .semantics {
            if (expanded) heading()
            contentDescription = title
        }.appTitleClickActions(onClick = onTitleClick, onDoubleClick = onTitleDoubleClick)
    if (expanded) {
        Column(hitArea) {
            Spacer(Modifier.height(TopAppBarDefaults.CollapsedHeight))
            Box(Modifier.fillMaxWidth().weight(1f).then(titleModifier))
        }
    } else {
        val density = LocalDensity.current
        val start = with(density) { navigationWidth.toDp() } +
            if (useGlass) GlassTopAppBarDefaults.HorizontalPadding else TopAppBarDefaults.NavigationIconPadding
        val end = with(density) { actionsWidth.toDp() } +
            if (useGlass) GlassTopAppBarDefaults.HorizontalPadding else TopAppBarDefaults.ActionIconPadding
        Box(hitArea) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(TopAppBarDefaults.CollapsedHeight)
                    .padding(start = start, end = end)
                    .then(titleModifier),
            )
        }
    }
}

@Composable
internal actual fun MiuixCompactTopBar(
    title: String,
    modifier: Modifier,
    subtitle: String?,
    titleTag: String?,
    onBack: (() -> Unit)?,
    backTag: String?,
    containerColor: Color?,
    onTitleDoubleClick: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
) {
    val useGlass = useMiuixHyperOS4Style()
    val hasTitleAction = onTitleDoubleClick != null
    val foreground = if (useGlass) glassTopBarContentPadding else Modifier
    var navigationWidth by remember { mutableIntStateOf(-1) }
    var actionsWidth by remember { mutableIntStateOf(-1) }
    val navigation: @Composable () -> Unit = {
        Box(if (hasTitleAction) Modifier.onSizeChanged { navigationWidth = it.width } else Modifier) {
            onBack?.let {
                val button = backTag?.let { tag -> Modifier.testTag(tag) } ?: Modifier
                if (useGlass) {
                    MiuixBackButton(it, button, Icons.AutoMirrored.Filled.ArrowBack, WidgetsStrings.goBack)
                } else {
                    AppBackButton(it, modifier = button)
                }
            }
        }
    }
    val actionRow: @Composable RowScope.() -> Unit = {
        val measureActions = if (hasTitleAction) Modifier.onSizeChanged { actionsWidth = it.width } else Modifier
        MiuixTopBarActions(measureActions, content = actions)
    }
    Box(
        modifier.then(if (!hasTitleAction && titleTag != null) Modifier.testTag(titleTag) else Modifier),
        propagateMinConstraints = true,
    ) {
        val surface = containerColor ?: LocalAppSkinTokens.current.surface
        if (useGlass) {
            val backdrop = miuixGlassBackdrop()
            GlassTopAppBar(
                title = title,
                subtitle = subtitle.orEmpty(),
                expandable = false,
                modifier = if (backdrop == null) Modifier.background(surface) else Modifier,
                backdrop = backdrop,
                style = GlassDefaults.style(LocalAppTheme.current.isDarkTheme),
                progressiveBlur = true,
                bandBrush = GlassTopAppBarDefaults.bandBrush(surface),
                contentModifier = foreground,
                navigationIcon = navigation,
                actions = actionRow,
            )
        } else {
            MiuixSmallTopAppBar(
                title = title,
                navigationIcon = navigation,
                subtitle = subtitle.orEmpty(),
                modifier = Modifier.appGlassBlur(
                    shape = RectangleShape,
                    tint = (containerColor ?: LocalAppSkinTokens.current.surfaceContainer).copy(alpha = 0.30f),
                ),
                color = appGlassContainerColor(surface),
                actions = actionRow,
            )
        }
        if (hasTitleAction) {
            MiuixTitleHitArea(
                title = title,
                titleTag = titleTag,
                useGlass = useGlass,
                foreground = foreground,
                expanded = false,
                navigationWidth = navigationWidth,
                actionsWidth = actionsWidth,
                onTitleDoubleClick = onTitleDoubleClick,
            )
        }
    }
}

@Composable
internal actual fun MiuixBackButton(
    onClick: () -> Unit,
    modifier: Modifier,
    image: ImageVector,
    contentDescription: String,
) {
    val tokens = LocalAppSkinTokens.current
    val isDefaultBack = image.name.substringAfterLast('.') == "ArrowBack"
    val backImage = if (isDefaultBack) remember { MiuixIcons.Symbol.ChevronBackward.toImageVector() } else image
    val mirrorChevron = isDefaultBack && image.autoMirror && LocalLayoutDirection.current == LayoutDirection.Rtl
    if (useMiuixHyperOS4Style()) {
        GlassIconButton(
            onClick = onClick,
            modifier = modifier
                .requiredSizeIn(minWidth = AppDimens.TouchTarget, minHeight = AppDimens.TouchTarget)
                .padding((AppDimens.TouchTarget - GlassTopAppBarDefaults.ButtonSize) / 2)
                .semantics(mergeDescendants = true) { role = Role.Button },
            backdrop = miuixGlassBackdrop(),
            style = GlassDefaults.style(LocalAppTheme.current.isDarkTheme),
        ) {
            AppIcon(
                imageVector = backImage,
                contentDescription = contentDescription,
                modifier = if (mirrorChevron) Modifier.graphicsLayer { scaleX = -1f } else Modifier,
                tint = tokens.onSurface,
            )
        }
        return
    }
    MiuixIconButton(
        onClick = onClick,
        modifier = modifier,
        backgroundColor = tokens.secondaryVariant.copy(alpha = 0.5f).compositeOver(tokens.surface),
        cornerRadius = AppDimens.IconButtonMinSize / 2,
        minHeight = AppDimens.IconButtonMinSize,
        minWidth = AppDimens.IconButtonMinSize,
    ) {
        AppIcon(
            imageVector = backImage,
            contentDescription = contentDescription,
            modifier = if (mirrorChevron) Modifier.graphicsLayer { scaleX = -1f } else Modifier,
            tint = tokens.onSurface,
        )
    }
}
