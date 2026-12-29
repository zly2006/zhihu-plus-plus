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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import com.github.zly2006.zhihu.ui.components.createMacosGlassView
import com.github.zly2006.zhihu.ui.components.macosAppearance
import com.github.zly2006.zhihu.ui.components.setMacosGlassContentView
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.ObjCSignatureOverride
import platform.AppKit.NSAnimationContext
import platform.AppKit.NSAppearanceNameAqua
import platform.AppKit.NSAppearanceNameDarkAqua
import platform.AppKit.NSBezierPath
import platform.AppKit.NSColor
import platform.AppKit.NSEvent
import platform.AppKit.NSFont
import platform.AppKit.NSFontWeightMedium
import platform.AppKit.NSFontWeightRegular
import platform.AppKit.NSFontWeightSemibold
import platform.AppKit.NSImage
import platform.AppKit.NSImageScaleProportionallyDown
import platform.AppKit.NSImageScaleProportionallyUpOrDown
import platform.AppKit.NSImageSymbolConfiguration
import platform.AppKit.NSImageView
import platform.AppKit.NSLayoutConstraint
import platform.AppKit.NSLineBreakByTruncatingTail
import platform.AppKit.NSNoBorder
import platform.AppKit.NSOutlineView
import platform.AppKit.NSOutlineViewDataSourceProtocol
import platform.AppKit.NSOutlineViewDelegateProtocol
import platform.AppKit.NSScrollView
import platform.AppKit.NSTableCellView
import platform.AppKit.NSTableColumn
import platform.AppKit.NSTableColumnAutoresizingMask
import platform.AppKit.NSTableRowView
import platform.AppKit.NSTableViewFirstColumnOnlyAutoresizingStyle
import platform.AppKit.NSTableViewSelectionHighlightStyleRegular
import platform.AppKit.NSTableViewStyle.NSTableViewStylePlain
import platform.AppKit.NSTextField
import platform.AppKit.NSTrackingActiveInActiveApp
import platform.AppKit.NSTrackingArea
import platform.AppKit.NSTrackingInVisibleRect
import platform.AppKit.NSTrackingMouseEnteredAndExited
import platform.AppKit.NSView
import platform.AppKit.NSWindow
import platform.AppKit.bottomAnchor
import platform.AppKit.centerYAnchor
import platform.AppKit.effectiveAppearance
import platform.AppKit.heightAnchor
import platform.AppKit.labelWithString
import platform.AppKit.leadingAnchor
import platform.AppKit.topAnchor
import platform.AppKit.trailingAnchor
import platform.AppKit.translatesAutoresizingMaskIntoConstraints
import platform.AppKit.widthAnchor
import platform.CoreGraphics.CGRectInset
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSBundle
import platform.Foundation.NSEdgeInsetsMake
import platform.Foundation.NSIndexSet
import platform.Foundation.NSNotification
import platform.Foundation.NSRect
import platform.Foundation.NSSelectorFromString
import platform.darwin.NSObject

private const val SIDEBAR_MARGIN = 10.0
private const val SIDEBAR_WIDTH = 220.0
private const val SIDEBAR_TOTAL_INSET = SIDEBAR_MARGIN + SIDEBAR_WIDTH + SIDEBAR_MARGIN
private const val SIDEBAR_CORNER_RADIUS = 16.0
private const val SIDEBAR_HEADER_HEIGHT = 46.0
private const val SIDEBAR_SECTION_ROW_HEIGHT = 28.0
private const val SIDEBAR_ITEM_ROW_HEIGHT = 34.0
private const val SIDEBAR_COLUMN_IDENTIFIER = "com.github.zly2006.zhihu.macos.sidebar.column"
private const val SIDEBAR_SECTION_CELL_ID = "com.github.zly2006.zhihu.macos.sidebar.section"
private const val SIDEBAR_ITEM_CELL_ID = "com.github.zly2006.zhihu.macos.sidebar.item"
private const val MACOS_ESCAPE_KEY_CODE = 53
private const val SIDEBAR_ANIMATION_MS = 220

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
 * macOS 26 风格的侧边栏行视图：
 * - 选中态绘制柔和圆角胶囊（accent 浅染 + 细高光边），替代传统生硬通栏蓝条；
 * - 悬停态通过 `NSTrackingArea` 绘制轻透灰胶囊，提供清晰的桌面端指针反馈。
 */
private class MacosSidebarRowView(
    var isGroupRow: Boolean = false,
) : NSTableRowView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    private var hovered = false

    init {
        addTrackingArea(
            NSTrackingArea(
                rect = CGRectMake(0.0, 0.0, 0.0, 0.0),
                options = NSTrackingMouseEnteredAndExited or NSTrackingActiveInActiveApp or NSTrackingInVisibleRect,
                owner = this,
                userInfo = null,
            ),
        )
    }

    override fun mouseEntered(event: NSEvent) {
        if (!isGroupRow) {
            hovered = true
            needsDisplay = true
        }
    }

    override fun mouseExited(event: NSEvent) {
        if (hovered) {
            hovered = false
            needsDisplay = true
        }
    }

    override fun drawSelectionInRect(dirtyRect: CValue<NSRect>) {
        if (isGroupRow || !selected) return
        val isDark = effectiveAppearance()
            .bestMatchFromAppearancesWithNames(listOf(NSAppearanceNameAqua, NSAppearanceNameDarkAqua)) ==
            NSAppearanceNameDarkAqua
        val pillRect = CGRectInset(bounds, 8.0, 1.5)
        val path = NSBezierPath.bezierPathWithRoundedRect(pillRect, xRadius = 10.0, yRadius = 10.0)
        val fillColor = NSColor.controlAccentColor.colorWithAlphaComponent(if (isDark) 0.28 else 0.16)
        fillColor.setFill()
        path.fill()
    }

    override fun drawBackgroundInRect(dirtyRect: CValue<NSRect>) {
        if (isGroupRow || selected || !hovered) return
        val pillRect = CGRectInset(bounds, 8.0, 1.5)
        val path = NSBezierPath.bezierPathWithRoundedRect(pillRect, xRadius = 10.0, yRadius = 10.0)
        NSColor.labelColor.colorWithAlphaComponent(0.06).setFill()
        path.fill()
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
                titleLabel.leadingAnchor.constraintEqualToAnchor(leadingAnchor, constant = 16.0),
                titleLabel.trailingAnchor.constraintEqualToAnchor(trailingAnchor, constant = -12.0),
                titleLabel.bottomAnchor.constraintEqualToAnchor(bottomAnchor, constant = -3.0),
            ),
        )
    }

    fun bind(title: String) {
        titleLabel.stringValue = title
    }
}

private class SidebarNavigationItemCellView : NSTableCellView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    private val iconView = NSImageView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
        imageScaling = NSImageScaleProportionallyDown
        translatesAutoresizingMaskIntoConstraints = false
    }
    private val titleLabel = NSTextField.labelWithString("").apply {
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
                iconView.leadingAnchor.constraintEqualToAnchor(leadingAnchor, constant = 16.0),
                iconView.centerYAnchor.constraintEqualToAnchor(centerYAnchor),
                iconView.widthAnchor.constraintEqualToConstant(18.0),
                iconView.heightAnchor.constraintEqualToConstant(18.0),
                titleLabel.leadingAnchor.constraintEqualToAnchor(iconView.trailingAnchor, constant = 10.0),
                titleLabel.trailingAnchor.constraintEqualToAnchor(trailingAnchor, constant = -14.0),
                titleLabel.centerYAnchor.constraintEqualToAnchor(centerYAnchor),
            ),
        )
    }

    fun bind(item: MacosWindowNavigationItem) {
        val symbolWeight = if (item.selected) NSFontWeightSemibold else NSFontWeightMedium
        val baseImage = NSImage.imageWithSystemSymbolName(item.systemSymbolName, item.title)
        val config = NSImageSymbolConfiguration.configurationWithPointSize(14.5, weight = symbolWeight)
        iconView.image = baseImage?.imageWithSymbolConfiguration(config) ?: baseImage
        iconView.contentTintColor = if (item.selected) {
            NSColor.controlAccentColor
        } else {
            NSColor.secondaryLabelColor
        }
        titleLabel.stringValue = item.title
        titleLabel.font = NSFont.systemFontOfSize(
            13.5,
            weight = if (item.selected) NSFontWeightSemibold else NSFontWeightRegular,
        )
        titleLabel.textColor = NSColor.labelColor
        titleLabel.alphaValue = if (item.selected) 1.0 else 0.86
    }
}

@Composable
internal fun MacosNativeWindowChrome(
    window: NSWindow,
    chrome: MacosWindowChrome,
    content: @Composable (Modifier) -> Unit,
) {
    var sidebarVisible by remember { mutableStateOf(true) }
    val isDark = ThemeManager.isDarkTheme()
    val overlayHost = remember(window) { MacosNativeOverlayHost() }
    val sidebarInset by animateDpAsState(
        targetValue = if (sidebarVisible) SIDEBAR_TOTAL_INSET.dp else 0.dp,
        animationSpec = tween(durationMillis = SIDEBAR_ANIMATION_MS, easing = FastOutSlowInEasing),
        label = "macos-sidebar-content-inset",
    )

    SideEffect {
        macosContentAreaInsetState.value = sidebarInset
        window.appearance = macosAppearance(isDark)
        overlayHost.setAppearance(isDark)
    }

    DisposableEffect(window, overlayHost) {
        overlayHost.attach(window)
        onDispose(overlayHost::detach)
    }

    CompositionLocalProvider(
        LocalMacosOverlayHost provides overlayHost,
        LocalModalOverlaySuppressor provides overlayHost,
    ) {
        Box(Modifier.fillMaxSize()) {
            val contentAreaModifier = Modifier.padding(start = sidebarInset)
            MacosUserMessageHost(modifier = contentAreaModifier) {
                content(Modifier.fillMaxSize())
            }
        }
    }

    MacosNativeSidebar(
        window = window,
        items = chrome.navigationItems,
        visible = sidebarVisible,
        isDark = isDark,
    )
    MacosNativeToolbar(
        window = window,
        leadingActions = listOf(
            MacosNativeToolbarAction(
                identifier = "sidebar",
                label = "侧栏",
                systemSymbolName = "sidebar.left",
                action = { sidebarVisible = !sidebarVisible },
            ),
        ),
        trailingActions = chrome.trailingToolbarItems.map { item ->
            MacosNativeToolbarAction(
                identifier = item.identifier,
                label = item.label,
                systemSymbolName = item.systemSymbolName,
                action = item.action,
            )
        },
    )
}

@Composable
private fun MacosNativeSidebar(
    window: NSWindow,
    items: List<MacosWindowNavigationItem>,
    visible: Boolean,
    isDark: Boolean,
) {
    val controller = remember(window) { MacosNativeSidebarController(window) }

    SideEffect {
        controller.setAppearance(isDark)
        controller.update(items, visible)
    }

    DisposableEffect(window, controller) {
        controller.setAppearance(isDark)
        controller.update(items, visible)
        controller.attach()
        onDispose(controller::detach)
    }
}

internal class MacosNativeSidebarController(
    private val window: NSWindow,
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
    private var sidebarVisible = true
    private var isSyncingSelection = false
    private var leadingConstraint: NSLayoutConstraint? = null
    private var activeConstraints: List<NSLayoutConstraint> = emptyList()

    private val tableColumn = NSTableColumn(SIDEBAR_COLUMN_IDENTIFIER).apply {
        width = SIDEBAR_WIDTH
        minWidth = SIDEBAR_WIDTH
        resizingMask = NSTableColumnAutoresizingMask
    }
    internal val outlineView: NSOutlineView = MacosNavigationOutlineView().apply {
        addTableColumn(tableColumn)
        outlineTableColumn = tableColumn
        columnAutoresizingStyle = NSTableViewFirstColumnOnlyAutoresizingStyle
        headerView = null
        style = NSTableViewStylePlain
        selectionHighlightStyle = NSTableViewSelectionHighlightStyleRegular
        indentationPerLevel = 0.0
        intercellSpacing = CGSizeMake(0.0, 2.0)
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
        automaticallyAdjustsContentInsets = false
        contentInsets = NSEdgeInsetsMake(6.0, 0.0, 12.0, 0.0)
        documentView = outlineView
        translatesAutoresizingMaskIntoConstraints = false
    }
    private val brandHeaderView = buildBrandHeaderView()
    private val sidebarContentView = NSView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
        translatesAutoresizingMaskIntoConstraints = false
        addSubview(brandHeaderView)
        addSubview(scrollView)
        NSLayoutConstraint.activateConstraints(
            listOf(
                brandHeaderView.leadingAnchor.constraintEqualToAnchor(leadingAnchor),
                brandHeaderView.trailingAnchor.constraintEqualToAnchor(trailingAnchor),
                brandHeaderView.topAnchor.constraintEqualToAnchor(topAnchor),
                brandHeaderView.heightAnchor.constraintEqualToConstant(SIDEBAR_HEADER_HEIGHT),
                scrollView.leadingAnchor.constraintEqualToAnchor(leadingAnchor),
                scrollView.trailingAnchor.constraintEqualToAnchor(trailingAnchor),
                scrollView.topAnchor.constraintEqualToAnchor(brandHeaderView.bottomAnchor),
                scrollView.bottomAnchor.constraintEqualToAnchor(bottomAnchor),
            ),
        )
    }
    internal val sidebarView: NSView = createMacosGlassView(
        cornerRadius = SIDEBAR_CORNER_RADIUS,
        clear = false,
        sidebarFallback = true,
    ).apply {
        translatesAutoresizingMaskIntoConstraints = false
        setMacosGlassContentView(this, sidebarContentView)
    }

    private fun buildBrandHeaderView(): NSView {
        val header = NSView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
            translatesAutoresizingMaskIntoConstraints = false
        }
        val iconImage = NSBundle.mainBundle
            .pathForResource("desktop-icon", ofType = "png")
            ?.let { NSImage(contentsOfFile = it) }
            ?: NSImage.imageWithSystemSymbolName("book.pages.fill", "Zhihu++")
        val iconView = NSImageView(frame = CGRectMake(0.0, 0.0, 24.0, 24.0)).apply {
            image = iconImage
            imageScaling = NSImageScaleProportionallyUpOrDown
            wantsLayer = true
            layer?.cornerRadius = 6.0
            layer?.masksToBounds = true
            translatesAutoresizingMaskIntoConstraints = false
        }
        val titleLabel = NSTextField.labelWithString("Zhihu++").apply {
            font = NSFont.systemFontOfSize(14.0, weight = NSFontWeightSemibold)
            textColor = NSColor.labelColor
            translatesAutoresizingMaskIntoConstraints = false
        }
        val divider = NSView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
            wantsLayer = true
            layer?.backgroundColor = NSColor.separatorColor.colorWithAlphaComponent(0.5).CGColor
            translatesAutoresizingMaskIntoConstraints = false
        }
        header.addSubview(iconView)
        header.addSubview(titleLabel)
        header.addSubview(divider)
        NSLayoutConstraint.activateConstraints(
            listOf(
                iconView.leadingAnchor.constraintEqualToAnchor(header.leadingAnchor, constant = 14.0),
                iconView.centerYAnchor.constraintEqualToAnchor(header.centerYAnchor),
                iconView.widthAnchor.constraintEqualToConstant(24.0),
                iconView.heightAnchor.constraintEqualToConstant(24.0),
                titleLabel.leadingAnchor.constraintEqualToAnchor(iconView.trailingAnchor, constant = 9.0),
                titleLabel.centerYAnchor.constraintEqualToAnchor(header.centerYAnchor),
                titleLabel.trailingAnchor.constraintLessThanOrEqualToAnchor(header.trailingAnchor, constant = -12.0),
                divider.leadingAnchor.constraintEqualToAnchor(header.leadingAnchor, constant = 14.0),
                divider.trailingAnchor.constraintEqualToAnchor(header.trailingAnchor, constant = -14.0),
                divider.bottomAnchor.constraintEqualToAnchor(header.bottomAnchor),
                divider.heightAnchor.constraintEqualToConstant(0.5),
            ),
        )
        return header
    }

    fun setAppearance(isDark: Boolean) {
        sidebarView.appearance = macosAppearance(isDark)
        outlineView.needsDisplay = true
    }

    fun update(
        items: List<MacosWindowNavigationItem>,
        visible: Boolean,
    ) {
        this.items = items
        if (attached && sidebarVisible != visible) {
            animateVisibility(visible)
        }
        sidebarVisible = visible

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

    private fun animateVisibility(visible: Boolean) {
        val leading = leadingConstraint ?: return
        if (visible) {
            sidebarView.hidden = false
        }
        val targetLeading = if (visible) SIDEBAR_MARGIN else -(SIDEBAR_WIDTH + SIDEBAR_MARGIN * 2)
        val targetAlpha = if (visible) 1.0 else 0.0
        NSAnimationContext.runAnimationGroup(
            changes = { ctx ->
                ctx?.duration = SIDEBAR_ANIMATION_MS / 1000.0
                ctx?.allowsImplicitAnimation = true
                leading.constant = targetLeading
                sidebarView.animator().setAlphaValue(targetAlpha)
                window.contentView?.layoutSubtreeIfNeeded()
            },
            completionHandler = {
                if (!sidebarVisible) {
                    sidebarView.hidden = true
                }
            },
        )
    }

    fun attach() {
        if (attached || sections.isEmpty()) return
        val contentView = window.contentView ?: return
        contentView.addSubview(sidebarView)
        val initialLeading = if (sidebarVisible) SIDEBAR_MARGIN else -(SIDEBAR_WIDTH + SIDEBAR_MARGIN * 2)
        val leading = sidebarView.leadingAnchor.constraintEqualToAnchor(
            contentView.leadingAnchor,
            constant = initialLeading,
        )
        val constraints = listOf(
            leading,
            sidebarView.topAnchor.constraintEqualToAnchor(contentView.topAnchor, constant = SIDEBAR_MARGIN),
            sidebarView.bottomAnchor.constraintEqualToAnchor(contentView.bottomAnchor, constant = -SIDEBAR_MARGIN),
            sidebarView.widthAnchor.constraintEqualToConstant(SIDEBAR_WIDTH),
        )
        NSLayoutConstraint.activateConstraints(constraints)
        leadingConstraint = leading
        activeConstraints = constraints
        sidebarView.alphaValue = if (sidebarVisible) 1.0 else 0.0
        sidebarView.hidden = !sidebarVisible
        attached = true
        reloadAll()
    }

    fun detach() {
        if (!attached) return
        attached = false
        outlineView.setDelegate(null)
        outlineView.setDataSource(null)
        if (activeConstraints.isNotEmpty()) {
            NSLayoutConstraint.deactivateConstraints(activeConstraints)
            activeConstraints = emptyList()
        }
        leadingConstraint = null
        sidebarView.removeFromSuperview()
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

    @ObjCSignatureOverride
    override fun outlineView(
        outlineView: NSOutlineView,
        heightOfRowByItem: Any,
    ): Double = when (heightOfRowByItem) {
        is SectionNode -> SIDEBAR_SECTION_ROW_HEIGHT
        is ItemNode -> SIDEBAR_ITEM_ROW_HEIGHT
        else -> SIDEBAR_ITEM_ROW_HEIGHT
    }

    @ObjCSignatureOverride
    override fun outlineView(
        outlineView: NSOutlineView,
        rowViewForItem: Any,
    ): NSTableRowView = MacosSidebarRowView(isGroupRow = rowViewForItem is SectionNode)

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
            for (row in 0 until outlineView.numberOfRows.toInt()) {
                val node = outlineView.itemAtRow(row.toLong()) as? ItemNode ?: continue
                val cell = outlineView.viewAtColumn(0, row = row.toLong(), makeIfNecessary = false)
                    as? SidebarNavigationItemCellView
                cell?.bind(node.model)
            }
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
