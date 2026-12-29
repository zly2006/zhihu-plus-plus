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

@file:OptIn(
    kotlinx.cinterop.BetaInteropApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package com.github.zly2006.zhihu.macos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.platform.MacosUserMessageHost
import com.github.zly2006.zhihu.platform.macosContentAreaInsetState
import com.github.zly2006.zhihu.theme.LocalModalOverlaySuppressor
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.ui.MacosWindowChrome
import com.github.zly2006.zhihu.ui.MacosWindowNavigationItem
import com.github.zly2006.zhihu.ui.components.LocalMacosOverlayHost
import com.github.zly2006.zhihu.ui.components.MacosNativeOverlayHost
import com.github.zly2006.zhihu.ui.components.macosAppearance
import com.github.zly2006.zhihu.ui.components.toNSColor
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.useContents
import platform.AppKit.NSBackgroundStyle
import platform.AppKit.NSBackgroundStyleEmphasized
import platform.AppKit.NSColor
import platform.AppKit.NSEvent
import platform.AppKit.NSFont
import platform.AppKit.NSFontWeightMedium
import platform.AppKit.NSFontWeightSemibold
import platform.AppKit.NSImage
import platform.AppKit.NSImageScaleProportionallyDown
import platform.AppKit.NSImageSymbolConfiguration
import platform.AppKit.NSImageView
import platform.AppKit.NSLayoutConstraint
import platform.AppKit.NSLineBreakByTruncatingTail
import platform.AppKit.NSNoBorder
import platform.AppKit.NSOutlineView
import platform.AppKit.NSOutlineViewDataSourceProtocol
import platform.AppKit.NSOutlineViewDelegateProtocol
import platform.AppKit.NSScrollView
import platform.AppKit.NSSplitView
import platform.AppKit.NSSplitViewController
import platform.AppKit.NSSplitViewDividerStyleThin
import platform.AppKit.NSSplitViewItem
import platform.AppKit.NSTableCellView
import platform.AppKit.NSTableColumn
import platform.AppKit.NSTableColumnAutoresizingMask
import platform.AppKit.NSTableViewFirstColumnOnlyAutoresizingStyle
import platform.AppKit.NSTableViewRowSizeStyleMedium
import platform.AppKit.NSTableViewStyle.NSTableViewStyleSourceList
import platform.AppKit.NSTextField
import platform.AppKit.NSTitlebarSeparatorStyle.NSTitlebarSeparatorStyleNone
import platform.AppKit.NSView
import platform.AppKit.NSViewController
import platform.AppKit.NSViewFrameDidChangeNotification
import platform.AppKit.NSViewHeightSizable
import platform.AppKit.NSViewWidthSizable
import platform.AppKit.NSWindow
import platform.AppKit.NSWindowBelow
import platform.AppKit.NSWindowStyleMaskFullSizeContentView
import platform.AppKit.NSWindowTitleHidden
import platform.AppKit.NSWindowToolbarStyle.NSWindowToolbarStyleUnified
import platform.AppKit.centerYAnchor
import platform.AppKit.heightAnchor
import platform.AppKit.labelWithString
import platform.AppKit.layoutIfNeeded
import platform.AppKit.leadingAnchor
import platform.AppKit.trailingAnchor
import platform.AppKit.translatesAutoresizingMaskIntoConstraints
import platform.AppKit.widthAnchor
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSIndexSet
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSPoint
import platform.Foundation.NSSelectorFromString
import platform.darwin.NSObject
import kotlin.math.abs

private const val SIDEBAR_MIN_WIDTH = 180.0
private const val SIDEBAR_DEFAULT_WIDTH = 210.0
private const val SIDEBAR_MAX_WIDTH = 260.0
private const val SIDEBAR_COLUMN_IDENTIFIER = "com.github.zly2006.zhihu.macos.sidebar.column"
private const val SIDEBAR_SECTION_CELL_ID = "com.github.zly2006.zhihu.macos.sidebar.section"
private const val SIDEBAR_ITEM_CELL_ID = "com.github.zly2006.zhihu.macos.sidebar.item"
private const val MACOS_ESCAPE_KEY_CODE = 53

private class MacosNavigationOutlineView :
    NSOutlineView(
        frame = CGRectMake(0.0, 0.0, 0.0, 0.0),
    ) {
    override fun keyDown(event: NSEvent) {
        if (event.keyCode.toInt() == MACOS_ESCAPE_KEY_CODE) {
            nextResponder?.keyDown(event)
        } else {
            super.keyDown(event)
        }
    }
}

/**
 * 透传右侧详情区的原生 `NSSplitView`：
 * - 左侧栏（macOS 26 原生 `NSContainerConcentricGlassEffectView`）与分割线拖拽正常拦截鼠标事件；
 * - 右侧详情区透明视图不吞事件，点击、悬停和滚轮直接穿透到底层全窗 `composeView`（保持 100% 精准的窗口坐标）。
 */
private class PassthroughSplitView : NSSplitView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    var detailView: NSView? = null

    override fun hitTest(point: CValue<NSPoint>): NSView? {
        val hit = super.hitTest(point)
        if (hit == this || hit == detailView || hit == detailView?.superview) {
            return null
        }
        return hit
    }
}

private class SidebarOutlineViewController(
    private val contentRoot: NSView,
) : NSViewController(nibName = null, bundle = null) {
    override fun loadView() {
        view = contentRoot
    }
}

private class DetailLayoutViewController(
    private val onLayoutChanged: (sidebarInsetPt: Double, topSafeInsetPt: Double) -> Unit,
) : NSViewController(nibName = null, bundle = null) {
    override fun loadView() {
        view = NSView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0))
    }

    override fun viewDidLayout() {
        super.viewDidLayout()
        reportCurrentLayout()
    }

    fun reportCurrentLayout() {
        val originX = view.convertRect(view.bounds, toView = null).useContents { origin.x }.coerceAtLeast(0.0)
        val safeTop = view.safeAreaInsets.useContents { top }.coerceAtLeast(0.0)
        onLayoutChanged(originX, safeTop)
    }
}

private class SidebarSectionHeaderCellView : NSTableCellView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    private val titleLabel = NSTextField.labelWithString("").apply {
        font = NSFont.systemFontOfSize(11.0, weight = NSFontWeightSemibold)
        textColor = NSColor.secondaryLabelColor
        lineBreakMode = NSLineBreakByTruncatingTail
        maximumNumberOfLines = 1
        translatesAutoresizingMaskIntoConstraints = false
    }

    init {
        textField = titleLabel
        addSubview(titleLabel)
        NSLayoutConstraint.activateConstraints(
            listOf(
                titleLabel.leadingAnchor.constraintEqualToAnchor(leadingAnchor, constant = 4.0),
                titleLabel.trailingAnchor.constraintEqualToAnchor(trailingAnchor, constant = -4.0),
                titleLabel.centerYAnchor.constraintEqualToAnchor(centerYAnchor),
            ),
        )
    }

    fun bind(title: String) {
        titleLabel.stringValue = title
    }
}

/**
 * 标准 macOS SourceList 侧边栏条目 Cell：
 * 不硬编码蓝色底框或固定深色 tint，完全交给系统 `NSTableViewStyleSourceList` 绘制 macOS 26 原生圆角玻璃选中态，
 * 并在 `backgroundStyle` 切换为强调态时自动让模板 SF Symbol 反白，彻底杜绝蓝底蓝图标低对比度问题。
 */
private class SidebarNavigationItemCellView : NSTableCellView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    private val iconView = NSImageView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
        imageScaling = NSImageScaleProportionallyDown
        translatesAutoresizingMaskIntoConstraints = false
    }
    private val titleLabel = NSTextField.labelWithString("").apply {
        font = NSFont.systemFontOfSize(13.0)
        textColor = NSColor.labelColor
        lineBreakMode = NSLineBreakByTruncatingTail
        maximumNumberOfLines = 1
        translatesAutoresizingMaskIntoConstraints = false
    }

    init {
        imageView = iconView
        textField = titleLabel
        addSubview(iconView)
        addSubview(titleLabel)
        NSLayoutConstraint.activateConstraints(
            listOf(
                iconView.leadingAnchor.constraintEqualToAnchor(leadingAnchor, constant = 2.0),
                iconView.centerYAnchor.constraintEqualToAnchor(centerYAnchor),
                iconView.widthAnchor.constraintEqualToConstant(18.0),
                iconView.heightAnchor.constraintEqualToConstant(18.0),
                titleLabel.leadingAnchor.constraintEqualToAnchor(iconView.trailingAnchor, constant = 7.0),
                titleLabel.trailingAnchor.constraintEqualToAnchor(trailingAnchor, constant = -4.0),
                titleLabel.centerYAnchor.constraintEqualToAnchor(centerYAnchor),
            ),
        )
    }

    override fun setBackgroundStyle(backgroundStyle: NSBackgroundStyle) {
        super.setBackgroundStyle(backgroundStyle)
        updateTintForBackgroundStyle(backgroundStyle)
    }

    fun bind(item: MacosWindowNavigationItem) {
        val baseImage = NSImage.imageWithSystemSymbolName(item.systemSymbolName, item.title)
        val config = NSImageSymbolConfiguration.configurationWithPointSize(14.0, weight = NSFontWeightMedium)
        val configuredImage = (baseImage?.imageWithSymbolConfiguration(config) ?: baseImage)?.apply {
            setTemplate(true)
        }
        iconView.image = configuredImage
        titleLabel.stringValue = item.title
        updateTintForBackgroundStyle(backgroundStyle)
    }

    private fun updateTintForBackgroundStyle(style: NSBackgroundStyle) {
        iconView.contentTintColor = if (style == NSBackgroundStyleEmphasized) {
            null
        } else {
            NSColor.controlAccentColor
        }
    }
}

@Composable
internal fun MacosNativeWindowChrome(
    window: NSWindow,
    chrome: MacosWindowChrome,
    content: @Composable (Modifier) -> Unit,
) {
    val isDark = ThemeManager.isDarkTheme()
    val surfaceBackground = MaterialTheme.colorScheme.background
    val overlayHost = remember(window) { MacosNativeOverlayHost() }
    var sidebarInset by remember { mutableStateOf(SIDEBAR_DEFAULT_WIDTH.dp) }
    var topSafeInset by remember { mutableStateOf(52.dp) }

    val sidebarController = remember(window) {
        MacosNativeSidebarController(
            window = window,
            overlayHost = overlayHost,
            onLayoutChanged = { leftPt, topPt ->
                NSOperationQueue.mainQueue.addOperationWithBlock {
                    val nextLeft = leftPt.dp
                    val nextTop = topPt.dp
                    if (abs(sidebarInset.value - nextLeft.value) > 0.25f) {
                        sidebarInset = nextLeft
                    }
                    if (abs(topSafeInset.value - nextTop.value) > 0.25f) {
                        topSafeInset = nextTop
                    }
                    overlayHost.updateContentClip(leftPt = leftPt, topPt = topPt)
                }
            },
        )
    }

    LaunchedEffect(window, isDark, surfaceBackground, overlayHost, sidebarController) {
        window.appearance = macosAppearance(isDark)
        window.backgroundColor = surfaceBackground.toNSColor()
        overlayHost.setAppearance(isDark)
        sidebarController.setAppearance(isDark)
    }

    SideEffect {
        macosContentAreaInsetState.value = sidebarInset
        sidebarController.update(chrome.navigationItems)
    }

    DisposableEffect(window, sidebarController) {
        var active = true
        sidebarController.update(chrome.navigationItems)
        // Must defer off ComposeWindow.<init>'s initial compose pass: reparenting composeView
        // triggers SkiaLayer.frameDidChange -> renderImmediately(), which would otherwise re-enter
        // Recomposer.composeInitial / RememberEventDispatcher and crash with SIGSEGV.
        NSOperationQueue.mainQueue.addOperationWithBlock {
            if (active) {
                sidebarController.attach()
            }
        }
        onDispose {
            active = false
            NSOperationQueue.mainQueue.addOperationWithBlock {
                sidebarController.detach()
            }
        }
    }

    CompositionLocalProvider(
        LocalMacosOverlayHost provides overlayHost,
        LocalModalOverlaySuppressor provides overlayHost,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(surfaceBackground),
        ) {
            val contentAreaModifier = Modifier.padding(
                start = sidebarInset,
                top = topSafeInset,
            )
            MacosUserMessageHost(modifier = contentAreaModifier) {
                content(Modifier.fillMaxSize())
            }
        }
    }

    MacosNativeToolbar(
        window = window,
        leadingActions = emptyList(),
        trailingActions = chrome.trailingToolbarItems.map { item ->
            MacosNativeToolbarAction(
                identifier = item.identifier,
                label = item.label,
                systemSymbolName = item.systemSymbolName,
                action = item.action,
            )
        },
        useSystemSidebarToggle = true,
        onToolbarAttached = { sidebarController.refreshLayoutMetrics() },
    )
}

internal class MacosNativeSidebarController(
    private val window: NSWindow,
    private val overlayHost: MacosNativeOverlayHost? = null,
    private val onLayoutChanged: (sidebarInsetPt: Double, topSafeInsetPt: Double) -> Unit = { _, _ -> },
) : NSObject(),
    NSOutlineViewDataSourceProtocol,
    NSOutlineViewDelegateProtocol {
    private class SectionNode(
        val title: String,
        val items: List<ItemNode>,
    ) : NSObject()

    private class ItemNode(
        var model: MacosWindowNavigationItem,
    ) : NSObject()

    private data class StructuralItem(
        val identifier: String,
        val title: String,
        val systemSymbolName: String,
        val sectionTitle: String,
    )

    private var sections: List<SectionNode> = emptyList()
    private var items: List<MacosWindowNavigationItem> = emptyList()
    private var structuralItems: List<StructuralItem> = emptyList()
    private var selectedIdentifier: String? = null
    private var attached = false
    private var isSyncingSelection = false
    private var originalContentView: NSView? = null
    private var migratedResponder: platform.AppKit.NSResponder? = null
    private var splitViewOriginalNextResponder: platform.AppKit.NSResponder? = null

    private val tableColumn = NSTableColumn(SIDEBAR_COLUMN_IDENTIFIER).apply {
        width = SIDEBAR_DEFAULT_WIDTH
        minWidth = SIDEBAR_MIN_WIDTH
        resizingMask = NSTableColumnAutoresizingMask
    }
    internal val outlineView: NSOutlineView = MacosNavigationOutlineView().apply {
        addTableColumn(tableColumn)
        outlineTableColumn = tableColumn
        columnAutoresizingStyle = NSTableViewFirstColumnOnlyAutoresizingStyle
        headerView = null
        style = NSTableViewStyleSourceList
        rowSizeStyle = NSTableViewRowSizeStyleMedium
        floatsGroupRows = false
        allowsMultipleSelection = false
        allowsEmptySelection = false
        backgroundColor = NSColor.clearColor
        target = this@MacosNativeSidebarController
        action = NSSelectorFromString("selectNavigation:")
        setDataSource(this@MacosNativeSidebarController)
        setDelegate(this@MacosNativeSidebarController)
    }
    private val scrollView = NSScrollView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
        drawsBackground = false
        borderType = NSNoBorder
        hasVerticalScroller = true
        autohidesScrollers = true
        automaticallyAdjustsContentInsets = true
        documentView = outlineView
    }
    private val sidebarViewController = SidebarOutlineViewController(scrollView)
    private val detailViewController = DetailLayoutViewController(onLayoutChanged)
    private val customSplitView = PassthroughSplitView().apply {
        vertical = true
        dividerStyle = NSSplitViewDividerStyleThin
        detailView = detailViewController.view
    }
    internal val sidebarSplitViewItem: NSSplitViewItem =
        NSSplitViewItem.sidebarWithViewController(sidebarViewController).apply {
            minimumThickness = SIDEBAR_MIN_WIDTH
            maximumThickness = SIDEBAR_MAX_WIDTH
            canCollapse = true
            titlebarSeparatorStyle = NSTitlebarSeparatorStyleNone
        }
    private val detailSplitViewItem: NSSplitViewItem =
        NSSplitViewItem.splitViewItemWithViewController(detailViewController).apply {
            titlebarSeparatorStyle = NSTitlebarSeparatorStyleNone
        }
    internal val splitViewController: NSSplitViewController = NSSplitViewController().apply {
        splitView = customSplitView
        addSplitViewItem(sidebarSplitViewItem)
        addSplitViewItem(detailSplitViewItem)
    }

    fun setAppearance(isDark: Boolean) {
        splitViewController.view.appearance = macosAppearance(isDark)
        outlineView.needsDisplay = true
    }

    fun update(items: List<MacosWindowNavigationItem>) {
        this.items = items
        val newStructural = items.map { item ->
            StructuralItem(
                identifier = item.identifier,
                title = item.title,
                systemSymbolName = item.systemSymbolName,
                sectionTitle = item.sectionTitle,
            )
        }
        val newSelectedId = items.firstOrNull { it.selected }?.identifier

        if (newStructural != structuralItems) {
            structuralItems = newStructural
            selectedIdentifier = newSelectedId
            sections = items
                .groupBy(MacosWindowNavigationItem::sectionTitle)
                .map { (title, sectionItems) ->
                    SectionNode(title, sectionItems.map(::ItemNode))
                }
            if (attached) reloadAll()
        } else if (newSelectedId != selectedIdentifier) {
            selectedIdentifier = newSelectedId
            val itemsById = items.associateBy(MacosWindowNavigationItem::identifier)
            sections.flatMap(SectionNode::items).forEach { node ->
                itemsById[node.model.identifier]?.let { node.model = it }
            }
            if (attached) syncSelectionOnly()
        }
    }

    fun attach() {
        if (attached || sections.isEmpty()) return
        val savedFrame = window.frame
        val composeView = window.contentView
        originalContentView = composeView

        // Preserve any custom responder (e.g. MacosBackNavigationHost's ESC responder) inserted
        // between composeView and window before reparenting composeView into splitViewController.view.
        val existingCustomResponder = composeView?.nextResponder?.takeIf {
            it != window && it != splitViewController.view && it != splitViewController
        }
        val previousPostsFrame = composeView?.postsFrameChangedNotifications ?: false
        composeView?.postsFrameChangedNotifications = false

        window.styleMask = window.styleMask or NSWindowStyleMaskFullSizeContentView
        window.titlebarAppearsTransparent = true
        window.titleVisibility = NSWindowTitleHidden
        window.toolbarStyle = NSWindowToolbarStyleUnified
        window.contentViewController = splitViewController
        window.setFrame(savedFrame, display = false)

        if (composeView != null && composeView != splitViewController.view) {
            composeView.translatesAutoresizingMaskIntoConstraints = true
            composeView.setAutoresizingMask(NSViewWidthSizable or NSViewHeightSizable)
            splitViewController.view.addSubview(
                composeView,
                positioned = NSWindowBelow,
                relativeTo = splitViewController.splitView,
            )
            composeView.postsFrameChangedNotifications = previousPostsFrame
            composeView.frame = splitViewController.view.bounds
            NSNotificationCenter.defaultCenter.postNotificationName(
                NSViewFrameDidChangeNotification,
                `object` = composeView,
            )
            window.makeFirstResponder(composeView)
        }

        if (existingCustomResponder != null) {
            val baseNext = splitViewController.nextResponder
            splitViewOriginalNextResponder = baseNext
            migratedResponder = existingCustomResponder
            existingCustomResponder.nextResponder = baseNext
            splitViewController.nextResponder = existingCustomResponder
        }

        overlayHost?.attachToView(splitViewController.view)
        splitViewController.splitView.setPosition(SIDEBAR_DEFAULT_WIDTH, ofDividerAtIndex = 0)

        attached = true
        reloadAll()
        refreshLayoutMetrics()
    }

    fun detach() {
        if (!attached) return
        attached = false
        outlineView.setDelegate(null)
        outlineView.setDataSource(null)
        overlayHost?.detach()
        val restoredResponder = migratedResponder
        migratedResponder = null
        val restoredNext = splitViewOriginalNextResponder
        splitViewOriginalNextResponder = null
        if (restoredResponder != null && splitViewController.nextResponder == restoredResponder) {
            splitViewController.nextResponder = restoredNext
        }
        val composeView = originalContentView
        originalContentView = null
        if (window.contentViewController == splitViewController) {
            val savedFrame = window.frame
            val previousPostsFrame = composeView?.postsFrameChangedNotifications ?: false
            composeView?.postsFrameChangedNotifications = false
            window.contentViewController = null
            if (composeView != null) {
                composeView.removeFromSuperview()
                window.contentView = composeView
                if (restoredResponder != null) {
                    restoredResponder.nextResponder = window
                    composeView.nextResponder = restoredResponder
                }
                composeView.postsFrameChangedNotifications = previousPostsFrame
                window.setFrame(savedFrame, display = false)
            }
        }
    }

    fun refreshLayoutMetrics() {
        window.layoutIfNeeded()
        detailViewController.reportCurrentLayout()
    }

    @ObjCSignatureOverride
    override fun outlineView(
        outlineView: NSOutlineView,
        numberOfChildrenOfItem: Any?,
    ): Long = when (numberOfChildrenOfItem) {
        null -> sections.size.toLong()
        is SectionNode -> numberOfChildrenOfItem.items.size.toLong()
        else -> 0L
    }

    @ObjCSignatureOverride
    override fun outlineView(
        outlineView: NSOutlineView,
        child: Long,
        ofItem: Any?,
    ): Any = when (ofItem) {
        null -> sections[child.toInt()]
        is SectionNode -> ofItem.items[child.toInt()]
        else -> error("Unsupported sidebar parent")
    }

    @ObjCSignatureOverride
    override fun outlineView(
        outlineView: NSOutlineView,
        isItemExpandable: Any,
    ): Boolean = isItemExpandable is SectionNode

    @ObjCSignatureOverride
    override fun outlineView(
        outlineView: NSOutlineView,
        isGroupItem: Any,
    ): Boolean = isGroupItem is SectionNode

    @ObjCSignatureOverride
    override fun outlineView(
        outlineView: NSOutlineView,
        shouldShowOutlineCellForItem: Any,
    ): Boolean = false

    @ObjCSignatureOverride
    override fun outlineView(
        outlineView: NSOutlineView,
        shouldSelectItem: Any,
    ): Boolean = shouldSelectItem is ItemNode

    override fun outlineView(
        outlineView: NSOutlineView,
        viewForTableColumn: NSTableColumn?,
        item: Any,
    ): NSView = when (item) {
        is SectionNode -> {
            val cell = (outlineView.makeViewWithIdentifier(SIDEBAR_SECTION_CELL_ID, owner = this) as? SidebarSectionHeaderCellView)
                ?: SidebarSectionHeaderCellView().apply { identifier = SIDEBAR_SECTION_CELL_ID }
            cell.bind(item.title)
            cell
        }
        is ItemNode -> {
            val cell = (outlineView.makeViewWithIdentifier(SIDEBAR_ITEM_CELL_ID, owner = this) as? SidebarNavigationItemCellView)
                ?: SidebarNavigationItemCellView().apply { identifier = SIDEBAR_ITEM_CELL_ID }
            cell.bind(item.model)
            cell
        }
        else -> error("Unsupported sidebar item")
    }

    override fun outlineViewSelectionDidChange(notification: NSNotification) {
        if (isSyncingSelection) return
        dispatchSelectedRow()
    }

    @ObjCAction
    fun selectNavigation(sender: NSObject) {
        if (isSyncingSelection) return
        dispatchSelectedRow()
    }

    private fun dispatchSelectedRow() {
        val selectedItem = outlineView.itemAtRow(outlineView.selectedRow) as? ItemNode ?: return
        if (selectedItem.model.identifier == selectedIdentifier) return
        items.firstOrNull { it.identifier == selectedItem.model.identifier }?.action?.invoke()
    }

    private fun reloadAll() {
        isSyncingSelection = true
        try {
            outlineView.reloadData()
            sections.forEach(outlineView::expandItem)
            outlineView.sizeLastColumnToFit()
            applySelectedRow()
        } finally {
            isSyncingSelection = false
        }
    }

    private fun syncSelectionOnly() {
        isSyncingSelection = true
        try {
            applySelectedRow()
        } finally {
            isSyncingSelection = false
        }
    }

    private fun applySelectedRow() {
        val selectedNode = sections
            .flatMap(SectionNode::items)
            .firstOrNull { it.model.selected }
            ?: return
        val selectedRow = outlineView.rowForItem(selectedNode)
        if (selectedRow >= 0) {
            outlineView.selectRowIndexes(NSIndexSet.indexSetWithIndex(selectedRow.toULong()), false)
            outlineView.scrollRowToVisible(selectedRow)
        }
    }
}
