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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.zly2006.zhihu.i18n.ContentStrings

enum class MarkdownShortcut(
    private val symbol: String,
    private val operationText: () -> String,
) {
    H1("H1", { ContentStrings.headingOne }),
    H2("H2", { ContentStrings.headingTwo }),
    Bold("B", { ContentStrings.bold }),
    Italic("I", { ContentStrings.italic }),
    Link("Link", { ContentStrings.insertLink }),
    Quote(">", { ContentStrings.quote }),
    InlineCode("</>", { ContentStrings.inlineCode }),
    CodeBlock("```", { ContentStrings.codeBlock }),
    Divider("HR", { ContentStrings.divider }),
    Math("∑", { ContentStrings.mathFormula }),
    Topic("#", { ContentStrings.insertTopic }),
    ;

    val label: String get() = if (this == Link) ContentStrings.link else symbol
    val operationName: String get() = operationText()
}

@Composable
fun MarkdownShortcutToolbar(
    onApplyShortcut: (MarkdownShortcut) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shortcuts: List<MarkdownShortcut> = MarkdownShortcut.entries,
) {
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("markdown_shortcut_toolbar"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            shortcuts.forEach { shortcut ->
                ShortcutButton(
                    label = shortcut.label,
                    operationName = shortcut.operationName,
                    enabled = enabled,
                    onClick = { onApplyShortcut(shortcut) },
                )
            }
            Spacer(Modifier.width(2.dp))
        }
    }
}

@Composable
private fun ShortcutButton(
    label: String,
    operationName: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    AppTextButton(
        onClick = onClick,
        enabled = enabled,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { contentDescription = operationName },
    ) {
        Text(
            text = label,
            modifier = Modifier.clearAndSetSemantics { },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
