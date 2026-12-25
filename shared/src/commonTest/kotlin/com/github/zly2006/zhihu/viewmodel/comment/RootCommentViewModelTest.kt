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

package com.github.zly2006.zhihu.viewmodel.comment

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.editor.UploadedZhihuImage
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.RootCommentViewModel.Companion.commentEditorConfigUrl
import com.github.zly2006.zhihu.viewmodel.comment.RootCommentViewModel.Companion.submitCommentUrl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RootCommentViewModelTest {
    @Test
    fun segmentCommentUsesBodyTargetInsteadOfQueryParameter() {
        val target = SegmentCommentHolder(
            contentId = "123",
            contentType = "answer",
            segmentId = "segment-id",
            segmentContent = "都不能称为 Rust 的杀手级项目",
            paragraphId = "KFR9BNtv",
            startOffset = 22,
            endOffset = 39,
        )

        assertEquals(
            "https://www.zhihu.com/api/v4/comment_v5/answers/123/segment/comment",
            target.submitCommentUrl,
        )

        val body = target.buildSubmitCommentBody("，", replyToCommentId = null, syncToPin = true)
        val segment = body["segment"]!!.jsonObject
        val position = segment["position"]!!.jsonObject

        assertEquals("<p>，</p>", body["content"]!!.jsonPrimitive.content)
        assertFalse("unfriendly_check" in body)
        assertFalse("selected_settings" in body)
        assertEquals("都不能称为 Rust 的杀手级项目", segment["content"]!!.jsonPrimitive.content)
        assertEquals("22", position["start"]!!.jsonObject["offset"]!!.jsonPrimitive.content)
        assertEquals("KFR9BNtv", position["start"]!!.jsonObject["paragraph_id"]!!.jsonPrimitive.content)
        assertEquals("39", position["end"]!!.jsonObject["offset"]!!.jsonPrimitive.content)
        assertEquals("KFR9BNtv", position["end"]!!.jsonObject["paragraph_id"]!!.jsonPrimitive.content)
        assertFalse("segment_id" in body)
        assertFalse("selected_settings" in body)
    }

    @Test
    fun normalCommentIncludesPublishSyncPinSettingOnlyWhenEnabled() {
        val article = Article(type = ArticleType.Answer, id = 9001L)

        val defaultBody = article.buildSubmitCommentBody("普通评论", replyToCommentId = null)
        assertEquals("<p>普通评论</p>", defaultBody["content"]!!.jsonPrimitive.content)
        assertFalse("reply_comment_id" in defaultBody)
        assertFalse("selected_settings" in defaultBody)

        val syncedRootBody = article.buildSubmitCommentBody(
            commentText = "转发到想法的评论",
            replyToCommentId = null,
            syncToPin = true,
        )
        assertEquals("<p>转发到想法的评论</p>", syncedRootBody["content"]!!.jsonPrimitive.content)
        assertEquals(
            listOf("publish_sync_pin"),
            syncedRootBody["selected_settings"]!!.jsonArray.map { it.jsonPrimitive.content },
        )

        val childHolder = CommentHolder(commentId = "root-comment-1", article = article)
        val syncedChildBody = childHolder.buildSubmitCommentBody(
            commentText = "子评论同步想法",
            replyToCommentId = null,
            syncToPin = true,
        )
        assertEquals("<p>子评论同步想法</p>", syncedChildBody["content"]!!.jsonPrimitive.content)
        assertEquals("root-comment-1", syncedChildBody["reply_comment_id"]!!.jsonPrimitive.content)
        assertEquals(
            listOf("publish_sync_pin"),
            syncedChildBody["selected_settings"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun commentWithImagesBuildsOfficialHtmlAndHasImgFlag() {
        val article = Article(type = ArticleType.Answer, id = 9001L)
        val staticImg = UploadedZhihuImage(
            url = "https://picx.zhimg.com/v2-abc.jpg",
            originalUrl = "https://picx.zhimg.com/v2-abc.jpg",
            rawWidth = 1080,
            rawHeight = 1440,
            imageId = "img-1",
            isGif = false,
        )
        val gifImg = UploadedZhihuImage(
            url = "https://picx.zhimg.com/v2-def.gif",
            originalUrl = "https://picx.zhimg.com/v2-def.gif",
            rawWidth = 480,
            rawHeight = 270,
            imageId = "img-2",
            isGif = true,
        )

        val textAndImageBody = article.buildSubmitCommentBody(
            commentText = "带图评论",
            replyToCommentId = null,
            images = listOf(staticImg),
        )
        assertEquals(
            """<p>带图评论</p><a href="https://picx.zhimg.com/v2-abc.jpg" class="comment_img" data-width="1080" data-height="1440">查看图片</a>""",
            textAndImageBody["content"]!!.jsonPrimitive.content,
        )
        assertTrue(textAndImageBody["has_img"]!!.jsonPrimitive.boolean)

        val gifOnlyBody = article.buildSubmitCommentBody(
            commentText = "   ",
            replyToCommentId = "12345",
            images = listOf(gifImg),
        )
        assertEquals(
            """<a href="https://picx.zhimg.com/v2-def.gif" class="comment_gif" data-width="480" data-height="270">查看动图</a>""",
            gifOnlyBody["content"]!!.jsonPrimitive.content,
        )
        assertEquals("12345", gifOnlyBody["reply_comment_id"]!!.jsonPrimitive.content)
        assertTrue(gifOnlyBody["has_img"]!!.jsonPrimitive.boolean)

        val multiImageBody = article.buildSubmitCommentBody(
            commentText = "多图",
            replyToCommentId = null,
            images = listOf(staticImg, gifImg),
        )
        assertEquals(
            """<p>多图</p><a href="https://picx.zhimg.com/v2-abc.jpg" class="comment_img" data-width="1080" data-height="1440">查看图片</a>""" +
                """<a href="https://picx.zhimg.com/v2-def.gif" class="comment_gif" data-width="480" data-height="270">查看动图</a>""",
            multiImageBody["content"]!!.jsonPrimitive.content,
        )
        assertTrue(multiImageBody["has_img"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun commentEditorConfigUrlAndParsingRespectLimitsAndPermissions() = runTest {
        val answer = Article(type = ArticleType.Answer, id = 9001L)
        assertEquals("https://www.zhihu.com/api/v4/comment_v5/answers/9001/config", answer.commentEditorConfigUrl)
        assertEquals(
            "https://www.zhihu.com/api/v4/comment_v5/articles/77/config",
            Article(type = ArticleType.Article, id = 77L).commentEditorConfigUrl,
        )
        assertEquals("https://www.zhihu.com/api/v4/comment_v5/pins/88/config", Pin(id = 88L).commentEditorConfigUrl)
        assertEquals("https://www.zhihu.com/api/v4/comment_v5/questions/99/config", Question(questionId = 99L).commentEditorConfigUrl)
        assertEquals(
            "https://www.zhihu.com/api/v4/comment_v5/answers/9001/config?reply_comment_id=555",
            CommentHolder(commentId = "555", article = answer).commentEditorConfigUrl,
        )

        val viewModel = RootCommentViewModel(answer)
        val env = object : ZhihuApiEnvironment {
            override val accountClient: ZhihuAccountClient? = null
            private val client = HttpClient(
                MockEngine {
                    respond(
                        content = """{"picture_max_count":3,"permission":{"picture":{"have":false,"toast":"仅会员可发图"}}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                },
            )

            override fun httpClient(profile: ZhihuRequestProfile): HttpClient = client

            override fun authenticatedCookies(): Map<String, String> = emptyMap()

            override suspend fun handleFetchFailure(tag: String?, error: Exception) = Unit
        }

        viewModel.loadEditorImageConfig(env)
        assertEquals(3, viewModel.editorImageConfig.pictureMaxCount)
        assertFalse(viewModel.editorImageConfig.canUploadPicture)
        assertEquals("仅会员可发图", viewModel.editorImageConfig.picturePermissionToast)

        val fallbackVm = RootCommentViewModel(answer)
        val errorEnv = object : ZhihuApiEnvironment {
            override val accountClient: ZhihuAccountClient? = null
            private val client = HttpClient(
                MockEngine {
                    respond(content = "error", status = HttpStatusCode.InternalServerError)
                },
            )

            override fun httpClient(profile: ZhihuRequestProfile): HttpClient = client

            override fun authenticatedCookies(): Map<String, String> = emptyMap()

            override suspend fun handleFetchFailure(tag: String?, error: Exception) = Unit
        }
        fallbackVm.loadEditorImageConfig(errorEnv)
        assertEquals(1, fallbackVm.editorImageConfig.pictureMaxCount)
        assertTrue(fallbackVm.editorImageConfig.canUploadPicture)
        assertNull(fallbackVm.editorImageConfig.picturePermissionToast)
    }
}
