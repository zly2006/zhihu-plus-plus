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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.decodePinContentDetail
import com.github.zly2006.zhihu.data.officialBadge
import com.github.zly2006.zhihu.filter.ContentOpenFrom
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.LocalZhihuNavEntry
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.navigation.withListPreview
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.reading.ReadingPlaybackStatus
import com.github.zly2006.zhihu.reading.ReadingQueueSourceRegistry
import com.github.zly2006.zhihu.reading.ReadingStartRequest
import com.github.zly2006.zhihu.reading.hasReadableFields
import com.github.zly2006.zhihu.reading.isReadingPlayerSupported
import com.github.zly2006.zhihu.reading.loadReadingPlaybackSpeed
import com.github.zly2006.zhihu.reading.loadReadingPreferences
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.reading.toReadingQueueItem
import com.github.zly2006.zhihu.ui.components.AppCard
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.AppFilledTonalButton
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTopAppBar
import com.github.zly2006.zhihu.ui.components.AuthorBadge
import com.github.zly2006.zhihu.ui.components.CommentScreenComponent
import com.github.zly2006.zhihu.ui.components.ContentEndMarker
import com.github.zly2006.zhihu.ui.components.PageTurnTarget
import com.github.zly2006.zhihu.ui.components.ShareDialog
import com.github.zly2006.zhihu.ui.components.VotersSheet
import com.github.zly2006.zhihu.ui.components.getShareText
import com.github.zly2006.zhihu.ui.components.handleShareAction
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.rememberShareActionExecutor
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.util.jsonObject
import com.github.zly2006.zhihu.util.twoDigitString
import com.github.zly2006.zhihu.viewmodel.ContentLoadEnvironment
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import com.github.zly2006.zhihu.viewmodel.addReadHistory
import com.github.zly2006.zhihu.viewmodel.loadVotersPage
import com.github.zly2006.zhihu.viewmodel.nextUrlOrNull
import com.github.zly2006.zhihu.viewmodel.rememberPaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.replaceOrAppendUniqueVoters
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Instant
import androidx.compose.material.icons.outlined.ThumbUp as OutlinedThumbUp

const val PIN_SCREEN_BACK_BUTTON_TAG = "pin_screen_back_button"
const val PIN_SCREEN_SHARE_BUTTON_TAG = "pin_screen_share_button"
const val PIN_SCREEN_READING_BUTTON_TAG = "pin_screen_reading_button"
const val PIN_SCREEN_LOADING_TAG = "pin_screen_loading"
const val PIN_SCREEN_ERROR_TAG = "pin_screen_error"
const val PIN_SCREEN_SCROLL_TAG = "pin_screen_scroll"
const val PIN_SCREEN_POLL_CARD_TAG = "pin_screen_poll_card"

fun pinScreenPollOptionTag(optionId: String): String = "pin_screen_poll_option_$optionId"

private suspend fun togglePinLike(
    environment: ZhihuApiEnvironment,
    pin: Pin,
    isLiked: Boolean,
): PinLikeResult {
    val endpoint = "https://www.zhihu.com/api/v4/pins/${pin.id}/voters/up"
    val jojo = if (isLiked) {
        environment.delete(endpoint).jsonObject()
    } else {
        environment.post(endpoint).jsonObject()
    }
    return PinLikeResult(
        isLiked = !isLiked,
        likeCount = jojo["liked_count"]?.jsonPrimitive?.intOrNull ?: -1,
    )
}

private suspend fun submitPinPollVote(
    environment: ZhihuApiEnvironment,
    pollId: String,
    optionId: String,
) {
    val requestBody = buildJsonObject {
        putJsonArray("options") {
            add(optionId)
        }
    }.toString()
    environment.post("https://www.zhihu.com/api/v4/polls/$pollId") {
        contentType(ContentType.Application.Json)
        setBody(requestBody)
    }
}

private suspend fun loadPinDetail(
    environment: ContentLoadEnvironment,
    pin: Pin,
    openFrom: String,
): DataHolder.Pin {
    environment.addReadHistory(pin.id.toString(), "pin")
    val jsonObject = environment.fetchJson("https://www.zhihu.com/api/v4/pins/${pin.id}?include=topics", "")
        ?: error("想法详情为空")
    val content = decodePinContentDetail(jsonObject)
    environment.postHistoryDestination(pin.copy(authorName = content.author.name))
    environment.recordContentOpenEvent(destination = pin, openFrom = openFrom)
    return content
}

const val PIN_SCREEN_AUTHOR_TAG = "pin_screen_author"
const val PIN_SCREEN_LINK_CARD_TAG = "pin_screen_link_card"
const val PIN_SCREEN_LIKE_BUTTON_TAG = "pin_screen_like_button"
const val PIN_SCREEN_COMMENT_BUTTON_TAG = "pin_screen_comment_button"

/**
 * 想法详情页。
 *
 * 页面展示想法正文、链接卡片、图片、评论入口、点赞和分享操作。正文渲染会受 WebView/Markdown 设置影响，图片长按菜单和评论弹窗
 * 也在这里串联，因此改动内容渲染或图片交互时要同时验证想法页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinScreen(
    pin: Pin,
) {
    val navigator = LocalNavigator.current
    val openFrom = LocalZhihuNavEntry.current?.openFrom ?: ContentOpenFrom.UNKNOWN
    val coroutineScope = rememberCoroutineScope()
    val paginationEnvironment = rememberPaginationEnvironment(allowGuestAccess = false)

    val settings = rememberSettingsStore()
    val readingPreferences = loadReadingPreferences(settings)
    val readingPlaybackSpeed = loadReadingPlaybackSpeed(settings)
    val readingPlayer = rememberReadingPlayerController()
    val readingPlayerState by readingPlayer.state
    val executeShareAction = rememberShareActionExecutor()
    var isLoading by remember(pin.id) { mutableStateOf(true) }
    var errorMessage by remember(pin.id) { mutableStateOf<String?>(null) }
    var pinContent by remember(pin.id) { mutableStateOf<DataHolder.Pin?>(null) }
    var isLiked by remember(pin.id) { mutableStateOf(false) }
    var likeCount by remember(pin.id) { mutableIntStateOf(0) }
    var pollVotingOptionId by remember(pin.id) { mutableStateOf<String?>(null) }
    var pollErrorMessage by remember(pin.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(pin.id) {
        isLoading = true
        errorMessage = null
        pinContent = null
        try {
            val loadedPin = loadPinDetail(paginationEnvironment, pin, openFrom)
            pinContent = loadedPin
            isLiked = loadedPin.virtuals.booleanCompat("isLiked", "is_liked")
            likeCount = loadedPin.likeCount
        } catch (e: Exception) {
            errorMessage = e.message ?: "未知错误"
        } finally {
            isLoading = false
        }
    }

    var showShareDialog by remember { mutableStateOf(false) }
    var showComments by rememberSaveable(pin.id) { mutableStateOf(false) }
    var showVoters by rememberSaveable(pin.id) { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    var votersNextUrl by rememberSaveable(pin.id) { mutableStateOf<String?>(null) }
    var votersLoading by rememberSaveable(pin.id) { mutableStateOf(false) }
    var votersError by rememberSaveable(pin.id) { mutableStateOf<String?>(null) }
    val voters = remember(pin.id) { mutableStateListOf<DataHolder.Author>() }
    val pageTurnActive = pinContent != null && !showComments && !showVoters && !showShareDialog
    val pageTurnTarget = rememberPageTurnTarget(
        scrollState = scrollState,
        enabled = pageTurnActive,
    )

    fun loadMoreVoters(reset: Boolean = false) {
        if (votersLoading) return
        coroutineScope.launch {
            votersLoading = true
            votersError = null
            try {
                val page = loadVotersPage(
                    environment = paginationEnvironment,
                    initialUrl = "https://www.zhihu.com/api/v4/pins/${pin.id}/upvoters?limit=10&offset=0",
                    nextUrl = votersNextUrl,
                    reset = reset,
                )
                voters.replaceOrAppendUniqueVoters(page.data, reset)
                val total = page.paging.totals.takeIf { it > 0 } ?: likeCount
                likeCount = total
                votersNextUrl = page.nextUrlOrNull()
            } catch (e: Exception) {
                votersError = e.message ?: "加载赞同者失败"
            } finally {
                votersLoading = false
            }
        }
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            AppTopAppBar(
                title = {
                    val titleAuthor = pinContent?.author?.name
                    Text(
                        buildString {
                            if (titleAuthor != null) {
                                append(titleAuthor)
                                append("的")
                            }
                            append("想法")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                navigationIcon = {
                    AppIconButton(
                        onClick = navigator.onNavigateBack,
                        modifier = Modifier.testTag(PIN_SCREEN_BACK_BUTTON_TAG),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    val readingItem = pinContent?.toReadingQueueItem(pin)
                    val isCurrentReadingItem = readingItem?.key == readingPlayerState.currentItem?.key
                    AppIconButton(
                        onClick = {
                            val item = readingItem ?: return@AppIconButton
                            if (isCurrentReadingItem) {
                                readingPlayer.togglePlayPause()
                            } else {
                                coroutineScope.launch {
                                    readingPlayer.start(
                                        ReadingStartRequest(
                                            queue = ReadingQueueSourceRegistry.queueStartingAt(
                                                current = item,
                                                sourceId = pin.readingQueueSourceId,
                                                limit = readingPreferences.queueLimit,
                                            ),
                                            preferences = readingPreferences,
                                            sourceId = pin.readingQueueSourceId,
                                            playbackSpeed = readingPlaybackSpeed,
                                        ),
                                    )
                                }
                            }
                        },
                        enabled = isReadingPlayerSupported && readingItem?.hasReadableFields(readingPreferences) == true,
                        modifier = Modifier.testTag(PIN_SCREEN_READING_BUTTON_TAG),
                    ) {
                        when {
                            isCurrentReadingItem &&
                                readingPlayerState.status in setOf(
                                    ReadingPlaybackStatus.Initializing,
                                    ReadingPlaybackStatus.Loading,
                                ) -> AppCircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                            )
                            isCurrentReadingItem && readingPlayerState.isActivelyPlaying -> Icon(
                                Icons.Default.Pause,
                                contentDescription = "暂停朗读",
                            )
                            else -> Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isCurrentReadingItem) "继续朗读" else "开始连续朗读",
                            )
                        }
                    }
                    AppIconButton(
                        onClick = {
                            val shareText = getShareText(pin)
                            if (shareText != null) {
                                handleShareAction(pin, settings, executeShareAction) {
                                    showShareDialog = true
                                }
                            }
                        },
                        modifier = Modifier.testTag(PIN_SCREEN_SHARE_BUTTON_TAG),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "分享")
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .testTag(PIN_SCREEN_LOADING_TAG),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppCircularProgressIndicator()
                    }
                }

                errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "加载失败: ${errorMessage.orEmpty()}",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag(PIN_SCREEN_ERROR_TAG),
                        )
                    }
                }

                pinContent != null -> {
                    val loadedPin = pinContent ?: return@Box
                    PinContent(
                        pin = loadedPin,
                        contentPadding = innerPadding,
                        scrollState = scrollState,
                        pageTurnTarget = pageTurnTarget,
                        environment = paginationEnvironment,
                        isLiked = isLiked,
                        likeCount = likeCount,
                        pollVotingOptionId = pollVotingOptionId,
                        pollErrorMessage = pollErrorMessage,
                        onLikeClick = {
                            coroutineScope.launch {
                                val result = togglePinLike(paginationEnvironment, pin, isLiked)
                                isLiked = result.isLiked
                                likeCount = result.likeCount
                            }
                        },
                        onCommentClick = {
                            showComments = true
                        },
                        onSocialCreditClick = {
                            showVoters = true
                            if (voters.isEmpty()) {
                                loadMoreVoters(reset = true)
                            }
                        },
                        onPollVote = { pollId, optionId ->
                            coroutineScope.launch {
                                pollVotingOptionId = optionId
                                pollErrorMessage = null
                                try {
                                    submitPinPollVote(paginationEnvironment, pollId, optionId)
                                    pinContent = pinContent?.withSelectedPinPollOption(pollId, optionId)
                                    val result = togglePinLike(paginationEnvironment, pin, false)
                                    isLiked = result.isLiked
                                    likeCount = result.likeCount
                                    pollVotingOptionId = null
                                } catch (e: Exception) {
                                    pollVotingOptionId = null
                                    pollErrorMessage = e.message ?: "投票失败"
                                }
                            }
                        },
                    )

                    CommentScreenComponent(
                        showComments = showComments,
                        onDismiss = { showComments = false },
                        content = pin,
                        isZhPlusAuthorContent = pinContent?.author?.id == DataHolder.ZH_PLUS_AUTHOR_USER_ID,
                    )

                    val shareText = getShareText(pin)
                    if (shareText != null) {
                        ShareDialog(
                            content = pin,
                            shareText = shareText,
                            showDialog = showShareDialog,
                            onDismissRequest = { showShareDialog = false },
                        )
                    }

                    VotersSheet(
                        show = showVoters,
                        title = "${formatCompactCount(likeCount)} 人赞同了该想法",
                        voters = voters,
                        isLoading = votersLoading,
                        errorMessage = votersError,
                        canLoadMore = votersNextUrl != null,
                        onDismissRequest = { showVoters = false },
                        onLoadMore = { loadMoreVoters() },
                        onRetry = { loadMoreVoters(reset = voters.isEmpty()) },
                        onNavigate = { person ->
                            showVoters = false
                            navigator.onNavigate(person)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PinContent(
    pin: DataHolder.Pin,
    contentPadding: PaddingValues,
    scrollState: ScrollState,
    pageTurnTarget: PageTurnTarget,
    environment: ZhihuApiEnvironment,
    isLiked: Boolean,
    likeCount: Int,
    pollVotingOptionId: String?,
    pollErrorMessage: String?,
    onLikeClick: () -> Unit,
    onCommentClick: () -> Unit,
    onSocialCreditClick: () -> Unit,
    onPollVote: (pollId: String, optionId: String) -> Unit,
) {
    val navigator = LocalNavigator.current
    val openFrom = LocalZhihuNavEntry.current?.openFrom ?: ContentOpenFrom.UNKNOWN
    val readingPlayerOverlayPadding = LocalReadingPlayerOverlayPadding.current
    val openExternalUrl = rememberExternalUrlOpener()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageTurnViewportWithGuide(pageTurnTarget, contentPadding)
            .verticalScroll(scrollState)
            .testTag(PIN_SCREEN_SCROLL_TAG)
            .padding(contentPadding)
            .padding(16.dp),
    ) {
        // 作者信息。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(PIN_SCREEN_AUTHOR_TAG)
                .clickable {
                    navigator.onNavigate(
                        Person(
                            id = pin.author.id,
                            urlToken = pin.author.urlToken,
                            name = pin.author.name,
                        ),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = pin.author.avatarUrl,
                    contentDescription = "头像",
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            pin.author.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        val authorBadge = pin.author.badgeV2.officialBadge()
                        if (authorBadge != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            AuthorBadge(authorBadge)
                        }
                    }
                    if (pin.author.headline.isNotEmpty()) {
                        Text(
                            pin.author.headline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (!pin.selfCreate) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (pin.author.isFollowing) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ) {
                    Text(
                        text = if (pin.author.isFollowing) "已关注" else "关注",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (pin.author.isFollowing) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            buildString {
                append("发布于")
                append(Instant.fromEpochSeconds(pin.created).toLocalDateTime(TimeZone.currentSystemDefault()).run { "$year-${(month.ordinal + 1).twoDigitString()}-${day.twoDigitString()} ${hour.twoDigitString()}:${minute.twoDigitString()}" })
                if (pin.updated > pin.created) {
                    append(" · 编辑于")
                    append(Instant.fromEpochSeconds(pin.updated).toLocalDateTime(TimeZone.currentSystemDefault()).run { "$year-${(month.ordinal + 1).twoDigitString()}-${day.twoDigitString()} ${hour.twoDigitString()}:${minute.twoDigitString()}" })
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (likeCount > 0) {
            // 社交证明。
            Spacer(modifier = Modifier.height(8.dp))
            val firstLiker = pin.likers.firstOrNull()
            Text(
                text = if (firstLiker != null) {
                    "${firstLiker.name} 等 ${formatCompactCount(likeCount)} 人赞同了该想法"
                } else {
                    "${formatCompactCount(likeCount)} 人赞同了该想法"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = onSocialCreditClick),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 想法正文。
        PinHtmlContent(pin.contentHtml)

        val votingPoll = pin.bottomPoll?.voting
        if (votingPoll != null) {
            Spacer(modifier = Modifier.height(16.dp))
            PinPollCard(
                poll = votingPoll,
                votingOptionId = pollVotingOptionId,
                errorMessage = pollErrorMessage,
                onPollVote = onPollVote,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        val linkCard = pin.content.firstOrNull {
            it is DataHolder.Pin.ContentLinkCard
        } as? DataHolder.Pin.ContentLinkCard
        if (linkCard != null) {
            var relatedTitle by remember(linkCard.dataContentType, linkCard.dataContentId, linkCard.url) {
                mutableStateOf<String?>(null)
            }
            var relatedPreview by remember(linkCard.dataContentType, linkCard.dataContentId, linkCard.url) {
                mutableStateOf<String?>(null)
            }
            var isRelatedLoading by remember(linkCard.dataContentType, linkCard.dataContentId, linkCard.url) {
                mutableStateOf(true)
            }

            LaunchedEffect(linkCard.dataContentType, linkCard.dataContentId, linkCard.url) {
                isRelatedLoading = true
                val preview = fetchPinLinkCardPreview(linkCard, environment)
                relatedTitle = preview?.title
                relatedPreview = preview?.preview
                isRelatedLoading = false
            }

            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(PIN_SCREEN_LINK_CARD_TAG)
                    .clickable {
                        val targetUrl = linkCard.url.takeIf { it.isNotBlank() }
                        val destination = targetUrl
                            ?.let(::resolveContent)
                            ?.withListPreview(title = relatedTitle, excerpt = relatedPreview)

                        if (destination != null) {
                            navigator.onNavigate(destination)
                        } else {
                            targetUrl?.let {
                                openExternalUrl(it)
                            }
                        }
                    },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                ) {
                    Text(
                        "关联内容",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (isRelatedLoading) {
                        Text(
                            text = "正在加载关联内容...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (!relatedTitle.isNullOrBlank()) {
                        Text(
                            text = relatedTitle!!,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!relatedPreview.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = relatedPreview!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(
                            text = "${linkCardTypeLabel(linkCard.dataContentType)} · ${linkCard.dataContentId}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (relatedTitle.isNullOrBlank() && linkCard.url.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = linkCard.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        // 统计与操作区。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            AppFilledTonalButton(
                onClick = onLikeClick,
                modifier = Modifier.testTag(PIN_SCREEN_LIKE_BUTTON_TAG),
            ) {
                Icon(
                    if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.OutlinedThumbUp,
                    contentDescription = "赞",
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "$likeCount",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            AppFilledTonalButton(
                onClick = onCommentClick,
                modifier = Modifier.testTag(PIN_SCREEN_COMMENT_BUTTON_TAG),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Comment,
                    contentDescription = "评论",
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "${pin.commentCount}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // 话题列表。
        val topics = pin.topics
        if (topics?.isNotEmpty() == true) {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                "话题",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            pin.topics.forEach { topic ->
                Text(
                    "# ${topic.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .clickable {
                            navigator.onNavigate(
                                com.github.zly2006.zhihu.navigation
                                    .Topic(topic.id, topic.name),
                            )
                        },
                )
            }
        }
        ContentEndMarker()
        Spacer(modifier = Modifier.height(readingPlayerOverlayPadding))
    }
}

@Composable
private fun PinPollCard(
    poll: DataHolder.Pin.Poll,
    votingOptionId: String?,
    errorMessage: String?,
    onPollVote: (pollId: String, optionId: String) -> Unit,
) {
    val acceptsVote = poll.acceptsVote()
    val showsResult = poll.isVoted || !acceptsVote
    val pollVoterCount = poll.memberCount.takeIf { it > 0 } ?: poll.votingCount
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(PIN_SCREEN_POLL_CARD_TAG),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
        ) {
            Text(
                text = poll.title.ifBlank { "想法投票" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = poll.statusText(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            poll.options.forEach { option ->
                if (showsResult) {
                    PinPollResultRow(
                        option = option,
                        totalVoterCount = pollVoterCount,
                    )
                } else {
                    AppFilledTonalButton(
                        onClick = { onPollVote(poll.id, option.id) },
                        enabled = votingOptionId == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(pinScreenPollOptionTag(option.id)),
                    ) {
                        Text(
                            text = option.title,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (votingOptionId == option.id) {
                            Text("提交中...")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (errorMessage != null) {
                Text(
                    text = "投票失败: $errorMessage",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun PinPollResultRow(
    option: DataHolder.Pin.PollOption,
    totalVoterCount: Int,
) {
    val voteFraction = if (totalVoterCount > 0) {
        (option.votingCount.toFloat() / totalVoterCount).coerceIn(0f, 1f)
    } else {
        0f
    }
    val rowShape = RoundedCornerShape(12.dp)
    val indicatorColor = if (option.isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(pinScreenPollOptionTag(option.id)),
        shape = rowShape,
        color = if (option.isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (voteFraction > 0f) {
                        drawRoundRect(
                            color = indicatorColor,
                            size = Size(
                                width = size.width * voteFraction,
                                height = size.height,
                            ),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        )
                    }
                }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = option.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (option.isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f),
            )
            if (option.isSelected) {
                Text(
                    text = "已选",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = "${option.votingCount} 票",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun linkCardTypeLabel(dataContentType: String): String = when (dataContentType.lowercase()) {
    "answer" -> "回答"
    "article" -> "文章"
    "question" -> "问题"
    "pin" -> "想法"
    "people" -> "用户"
    "video", "zvideo" -> "视频"
    else -> dataContentType
}

internal fun resolveLinkCardDestination(linkCard: DataHolder.Pin.ContentLinkCard): NavDestination? {
    val byUrl = linkCard.url
        .takeIf { it.isNotBlank() }
        ?.let(::resolveContent)
    if (byUrl != null) return byUrl

    val contentId = linkCard.dataContentId
    return when (linkCard.dataContentType.lowercase()) {
        "answer" -> contentId.toLongOrNull()?.let { Article(type = ArticleType.Answer, id = it) }
        "article" -> contentId.toLongOrNull()?.let { Article(type = ArticleType.Article, id = it) }
        "question" -> contentId.toLongOrNull()?.let { Question(questionId = it) }
        "pin" -> contentId.toLongOrNull()?.let { Pin(id = it) }
        else -> null
    }
}

internal fun compactPreview(raw: String, maxLength: Int = 120): String {
    val plainText = Ksoup
        .parse(raw)
        .text()
        .replace(Regex("\\s+"), " ")
        .trim()
    if (plainText.length <= maxLength) return plainText
    return plainText.take(maxLength).trimEnd() + "..."
}

internal fun compactTitle(raw: String, maxLength: Int = 56): String = compactPreview(raw, maxLength)

data class PinLinkCardPreview(
    val title: String,
    val preview: String,
)
