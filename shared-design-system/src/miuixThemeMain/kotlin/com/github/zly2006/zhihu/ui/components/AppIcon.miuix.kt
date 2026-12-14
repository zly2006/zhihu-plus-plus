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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.AddCircle
import top.yukonga.miuix.kmp.icon.symbol.AddFolder
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Cut
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Forward
import top.yukonga.miuix.kmp.icon.symbol.Help
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Mic
import top.yukonga.miuix.kmp.icon.symbol.MicSlash
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Paste
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.icon.symbol.Redo
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Remove2
import top.yukonga.miuix.kmp.icon.symbol.Reply
import top.yukonga.miuix.kmp.icon.symbol.ReplyAll
import top.yukonga.miuix.kmp.icon.symbol.Scan
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.SearchBoxClear
import top.yukonga.miuix.kmp.icon.symbol.Send
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.icon.symbol.Translate
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.icon.symbol.Undo
import top.yukonga.miuix.kmp.icon.symbol.Unlock
import top.yukonga.miuix.kmp.icon.symbol.VolumeOff
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp
import top.yukonga.miuix.kmp.symbol.toImageVector

/** 只匹配 Material 图标，未确认的业务语义不能用相似字形替代。 */
@Composable
internal actual fun miuixAppIconVector(image: ImageVector): ImageVector {
    when (image.name.substringBeforeLast('.')) {
        "Filled", "Outlined", "Rounded", "Sharp", "TwoTone",
        "AutoMirrored.Filled", "AutoMirrored.Outlined", "AutoMirrored.Rounded",
        "AutoMirrored.Sharp", "AutoMirrored.TwoTone",
        -> Unit

        else -> return image
    }
    val symbol = when (image.name.substringAfterLast('.')) {
        "Home" -> MiuixIcons.Symbol.HomeScreen
        "Sort" -> MiuixIcons.Symbol.Sort1
        "Remove" -> MiuixIcons.Symbol.Remove2
        "Newspaper", "Summarize" -> MiuixIcons.Symbol.Notes
        "History" -> MiuixIcons.Symbol.Recent
        "Bookmarks", "Folder" -> MiuixIcons.Symbol.Folder
        "AccountCircle", "Person" -> MiuixIcons.Symbol.Contacts
        "Add" -> MiuixIcons.Symbol.Add
        "AddCircle", "AddCircleOutline" -> MiuixIcons.Symbol.AddCircle
        "CreateNewFolder" -> MiuixIcons.Symbol.AddFolder
        "ArrowBack" -> MiuixIcons.Symbol.Back
        "ArrowBackIos", "ArrowBackIosNew", "KeyboardArrowLeft", "ChevronLeft", "NavigateBefore" -> MiuixIcons.Symbol.ChevronBackward
        "ArrowForward" -> MiuixIcons.Symbol.Forward
        "ArrowForwardIos" -> MiuixIcons.Symbol.ChevronForward
        "KeyboardArrowRight", "ChevronRight", "NavigateNext" -> MiuixIcons.Symbol.Next
        "Comment", "ChatBubbleOutline" -> MiuixIcons.Symbol.Messages
        "Search" -> MiuixIcons.Symbol.Search
        "Clear" -> MiuixIcons.Symbol.SearchBoxClear
        "Close" -> MiuixIcons.Symbol.Close1
        "Check", "Done" -> MiuixIcons.Symbol.Ok
        "MoreVert" -> MiuixIcons.Symbol.More
        "Settings" -> MiuixIcons.Symbol.Settings
        "Share" -> MiuixIcons.Symbol.Share
        "Edit" -> MiuixIcons.Symbol.Edit
        "ContentCopy" -> MiuixIcons.Symbol.Copy
        "ContentCut" -> MiuixIcons.Symbol.Cut
        "ContentPaste" -> MiuixIcons.Symbol.Paste
        "Download", "FileDownload", "GetApp" -> MiuixIcons.Symbol.Download
        "Send" -> MiuixIcons.Symbol.Send
        "PlayArrow" -> MiuixIcons.Symbol.Play
        "Pause" -> MiuixIcons.Symbol.Pause
        "Mic", "MicNone" -> MiuixIcons.Symbol.Mic
        "MicOff" -> MiuixIcons.Symbol.MicSlash
        "VolumeUp" -> MiuixIcons.Symbol.VolumeUp
        "VolumeOff" -> MiuixIcons.Symbol.VolumeOff
        "Visibility" -> MiuixIcons.Symbol.Show
        "VisibilityOff" -> MiuixIcons.Symbol.Hide
        "Delete", "DeleteOutline" -> MiuixIcons.Symbol.Delete
        "Refresh" -> MiuixIcons.Symbol.Refresh
        "Undo" -> MiuixIcons.Symbol.Undo
        "Redo" -> MiuixIcons.Symbol.Redo
        "Reply" -> MiuixIcons.Symbol.Reply
        "ReplyAll" -> MiuixIcons.Symbol.ReplyAll
        "QueueMusic" -> MiuixIcons.Symbol.Playlist
        "Link" -> MiuixIcons.Symbol.Link
        "Image" -> MiuixIcons.Symbol.Image
        "Info", "InfoOutline" -> MiuixIcons.Symbol.Info
        "Help", "HelpOutline" -> MiuixIcons.Symbol.Help
        "FilterList", "FilterAlt" -> MiuixIcons.Symbol.Filter
        "Tune" -> MiuixIcons.Symbol.Tune
        "List", "ViewList" -> MiuixIcons.Symbol.ListView
        "Translate", "GTranslate" -> MiuixIcons.Symbol.Translate
        "Lock", "LockOutline" -> MiuixIcons.Symbol.Lock
        "LockOpen" -> MiuixIcons.Symbol.Unlock
        "QrCodeScanner" -> MiuixIcons.Symbol.Scan
        else -> return image
    }
    // Symbol 转出的矢量不继承调用者的自动镜像设置。
    return remember(symbol, image.autoMirror) {
        val native = symbol.toImageVector()
        if (!image.autoMirror || native.autoMirror) return@remember native
        val builder = ImageVector.Builder(
            name = native.name,
            defaultWidth = native.defaultWidth,
            defaultHeight = native.defaultHeight,
            viewportWidth = native.viewportWidth,
            viewportHeight = native.viewportHeight,
            tintColor = native.tintColor,
            tintBlendMode = native.tintBlendMode,
            autoMirror = true,
        )

        fun copyGroup(group: VectorGroup) {
            builder.addGroup(
                name = group.name,
                rotate = group.rotation,
                pivotX = group.pivotX,
                pivotY = group.pivotY,
                scaleX = group.scaleX,
                scaleY = group.scaleY,
                translationX = group.translationX,
                translationY = group.translationY,
                clipPathData = group.clipPathData,
            )
            for (node in group) {
                when (node) {
                    is VectorGroup -> {
                        copyGroup(node)
                    }

                    is VectorPath -> {
                        builder.addPath(
                            pathData = node.pathData,
                            pathFillType = node.pathFillType,
                            name = node.name,
                            fill = node.fill,
                            fillAlpha = node.fillAlpha,
                            stroke = node.stroke,
                            strokeAlpha = node.strokeAlpha,
                            strokeLineWidth = node.strokeLineWidth,
                            strokeLineCap = node.strokeLineCap,
                            strokeLineJoin = node.strokeLineJoin,
                            strokeLineMiter = node.strokeLineMiter,
                            trimPathStart = node.trimPathStart,
                            trimPathEnd = node.trimPathEnd,
                            trimPathOffset = node.trimPathOffset,
                        )
                    }
                }
            }
            builder.clearGroup()
        }
        copyGroup(native.root)
        builder.build()
    }
}
