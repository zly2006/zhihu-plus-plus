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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.questionAuthor
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import kotlin.math.roundToInt

enum class FeedAuthorBlockType {
    CONTENT_AUTHOR,
    QUESTION_AUTHOR,
}

data class FeedAuthorBlockRequest(
    val type: FeedAuthorBlockType,
    val userId: String,
    val userName: String,
)

data class QuestionAuthorActivityStats(
    val questionCount: Int,
    val answerCount: Int,
)

/**
 * 信息流作者屏蔽确认弹窗。
 *
 * 普通作者和提问者共享确认交互，但保留不同文案和作者元数据来源；真正写入哪一类黑名单由 [onConfirmBlock] 决定。
 */
@Composable
fun FeedAuthorBlockConfirmDialogContent(
    request: FeedAuthorBlockRequest?,
    displayItems: List<FeedDisplayItem>,
    questionAuthorStats: QuestionAuthorActivityStats? = null,
    isQuestionAuthorStatsLoading: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmBlock: (BlockedFeedAuthor) -> Unit,
) {
    if (request == null) return

    val isQuestionAuthor = request.type == FeedAuthorBlockType.QUESTION_AUTHOR
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isQuestionAuthor) WidgetsStrings.blockQuestionAuthor else WidgetsStrings.blockUser) },
        text = {
            Column {
                Text(
                    if (isQuestionAuthor) WidgetsStrings.confirmNamedQuestionAuthor(request.userName) else WidgetsStrings.confirmNamedUser(request.userName),
                )
                if (isQuestionAuthor) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when {
                            isQuestionAuthorStatsLoading -> {
                                WidgetsStrings.questionAuthorStatsLoading
                            }

                            questionAuthorStats != null -> {
                                WidgetsStrings.questionAuthorStats(
                                    questionAuthorStats.questionCount,
                                    questionAuthorStats.answerCount,
                                    questionAnswerRatioText(questionAuthorStats),
                                )
                            }

                            else -> {
                                WidgetsStrings.questionAuthorStatsUnavailable
                            }
                        },
                        modifier = Modifier.testTag("feed_question_author_activity_stats"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    if (isQuestionAuthor) {
                        WidgetsStrings.blockQuestionAuthorEffect
                    } else {
                        WidgetsStrings.blockUserEffect
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            AppButton(
                onClick = {
                    val author = if (isQuestionAuthor) {
                        displayItems
                            .asSequence()
                            .mapNotNull { it.feed?.target?.questionAuthor }
                            .firstOrNull { it.id == request.userId }
                    } else {
                        displayItems
                            .asSequence()
                            .mapNotNull { it.feed?.target?.author }
                            .firstOrNull { it.id == request.userId }
                    }
                    onConfirmBlock(
                        BlockedFeedAuthor(
                            id = author?.id ?: request.userId,
                            name = author?.name ?: request.userName,
                            urlToken = author?.urlToken,
                            avatarUrl = author?.avatarUrl,
                        ),
                    )
                },
            ) {
                Text(WidgetsStrings.confirmBlock)
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss) {
                Text(WidgetsStrings.cancel)
            }
        },
    )
}

private fun questionAnswerRatioText(stats: QuestionAuthorActivityStats): String {
    val questionCount = stats.questionCount.coerceAtLeast(0)
    val answerCount = stats.answerCount.coerceAtLeast(0)
    if (answerCount == 0) return if (questionCount == 0) "—" else "∞"

    val tenthsOfPercent = (questionCount.toDouble() * 1_000 / answerCount).roundToInt()
    val whole = tenthsOfPercent / 10
    val decimal = tenthsOfPercent % 10
    return if (decimal == 0) "$whole%" else "$whole.$decimal%"
}

data class BlockedFeedAuthor(
    val id: String,
    val name: String,
    val urlToken: String?,
    val avatarUrl: String?,
)
