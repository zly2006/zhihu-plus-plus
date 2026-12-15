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

package com.github.zly2006.zhihu.data

import com.github.zly2006.zhihu.account.AccountSessionLock
import com.github.zly2006.zhihu.account.DEFAULT_ZHIHU_USER_AGENT
import com.github.zly2006.zhihu.account.ZhihuAccountProfileSnapshot
import com.github.zly2006.zhihu.account.ZhihuAccountSession
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.isHttpsUrlWithoutUserInfo
import com.github.zly2006.zhihu.navigation.withReadingQueueSource
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.contentnegotiation.ContentTypeMergeStrategy
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.HttpRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

const val ZHIHU_ME_URL = "https://www.zhihu.com/api/v4/me"

@Serializable
data class ZhihuAccountProfile(
    val id: String = "",
    val name: String = "",
    val urlToken: String? = null,
    val userType: String = "",
    val avatarUrl: String? = null,
)

fun <T : HttpClientEngineConfig> HttpClientConfig<T>.installZhihuCommonClientConfig(
    cookies: MutableMap<String, String>,
    userAgent: String,
    onCookieChanged: () -> Unit = {},
    enableHttpCache: Boolean = false,
    enableCookies: Boolean = true,
    loggedIn: () -> Boolean? = { null },
    onFailure: suspend (HttpFailureRecord, HttpRequest) -> Unit = { _, _ -> },
    cookieLock: AccountSessionLock = AccountSessionLock(),
) {
    installHttpFailureObserver(loggedIn, onFailure)
    if (enableHttpCache) {
        install(HttpCache)
    }
    if (enableCookies) {
        install(HttpCookies) {
            storage = ZhihuCookieStorage(cookies, onCookieChanged, cookieLock)
        }
    }
    install(ContentNegotiation) {
        json(ZhihuJson.json)
        acceptHeaderMergeStrategy = ContentTypeMergeStrategy.SkipIfPresent
    }
    install(UserAgent) {
        agent = userAgent
    }
}

/** 知乎的业务拒绝也可能随 HTTP 200 返回，不可作为账号资料或操作成功的依据。 */
val JsonObject.hasZhihuError: Boolean
    get() = (this["error"] != null && this["error"] != JsonNull) || this["success"] == JsonPrimitive(false)

suspend fun fetchVerifiedZhihuAccount(client: HttpClient): JsonObject? {
    val response = client.get(ZHIHU_ME_URL)
    if (response.status != HttpStatusCode.OK || response.request.url.toString() != ZHIHU_ME_URL) {
        return null
    }
    return response.body<JsonObject>().takeUnless { it.hasZhihuError }
}

suspend fun fetchVerifiedZhihuSession(
    client: HttpClient,
    cookies: Map<String, String>,
    userAgent: String = DEFAULT_ZHIHU_USER_AGENT,
): ZhihuAccountSession? {
    val account = fetchVerifiedZhihuAccount(client) ?: return null
    val profile = ZhihuJson.decodeJson<ZhihuAccountProfile>(account)
    // 显示名可能重复，不能只凭它选择或覆盖本机已有账号。
    if (profile.id.isBlank() && profile.urlToken.isNullOrBlank()) return null
    return ZhihuAccountSession(
        login = true,
        username = profile.name,
        cookies = cookies.toMap(),
        userAgent = userAgent,
        profile = ZhihuAccountProfileSnapshot(
            id = profile.id,
            name = profile.name,
            urlToken = profile.urlToken,
            userType = profile.userType,
            avatarUrl = profile.avatarUrl,
        ),
        self = account,
    )
}

private val feedNavigationJson = Json {
    ignoreUnknownKeys = true
}

val FeedDisplayItem.rawAuthor: DataHolder.Author?
    get() = when (val content = raw) {
        is DataHolder.Answer -> content.author
        is DataHolder.Article -> content.author
        else -> null
    }

/** 作者页只使用来源提供的身份，不从显示名称或头像推断。 */
val FeedDisplayItem.authorDestination: Person?
    get() {
        val feedAuthor = feed?.target?.author
        if (feedAuthor != null) {
            return authorProfile(feedAuthor.id, feedAuthor.urlToken, feed.plainSearchText(feedAuthor.name))
        }
        rawAuthor?.let { return authorProfile(it.id, it.urlToken, it.name) }
        val article = destination as? Article ?: return null
        return authorProfile(article.authorId, article.authorUrlToken, article.authorName)
    }

private fun authorProfile(id: String, token: String?, name: String): Person? {
    val userId = id.trim().ifEmpty { Person.EMPTY_ID }
    val urlToken = token.orEmpty().trim()
    if (userId == Person.EMPTY_ID && urlToken.isEmpty()) return null
    return Person(id = userId, urlToken = urlToken, name = name)
}

val FeedDisplayItem.navDestination: NavDestination?
    get() = destination ?: feed?.navDestination

internal val Feed.navDestination: NavDestination?
    get() = target?.toNavDestination { plainSearchText(it) }

/** 只把同一条内容已有的正文交给点击产生的路由，不在列表测量或构造朗读队列时准备预览。 */
fun FeedDisplayItem.prepareNavigation(readingQueueSourceId: String?): NavDestination? {
    val route = navDestination?.withReadingQueueSource(readingQueueSourceId)
    if (route !is Article || isFiltered) return route
    val html = when (val source = raw) {
        is DataHolder.Answer -> {
            source.content.takeIf { route.type == ArticleType.Answer && source.id == route.id }
        }

        is DataHolder.Article -> {
            source.content.takeIf { route.type == ArticleType.Article && source.id == route.id }
        }

        else -> {
            when (val target = feed?.target) {
                is Feed.AnswerTarget -> target.content.takeIf { route.type == ArticleType.Answer && target.id == route.id }
                is Feed.ArticleTarget -> target.content.takeIf { route.type == ArticleType.Article && target.id == route.id }
                else -> null
            }
        }
    }
    route.previewHtml = html?.takeIf(String::isNotBlank)
    return route
}

/** 保存导航到历史或可恢复 UI 状态时才编码；运行时卡片直接持有导航值。 */
fun NavDestination.encodeStoredNavDestination(): String = feedNavigationJson.encodeToString<NavDestination>(this)

/** 旧版持久化路由可能已改名或变更字段，解码失败时按不可打开处理。 */
fun decodeFeedNavDestinationOrNull(json: String): NavDestination? =
    runCatching { feedNavigationJson.decodeFromString<NavDestination>(json) }.getOrNull()

val Feed.Target.navDestination: NavDestination?
    get() = toNavDestination { it }

private inline fun Feed.Target.toNavDestination(plainText: (String) -> String): NavDestination? = when (this) {
    is Feed.AnswerTarget -> {
        Article(
            title = plainText(question.title),
            type = ArticleType.Answer,
            id = id,
            authorName = author?.name?.let(plainText) ?: "loading...",
            authorBio = author?.headline ?: "",
            avatarSrc = author?.avatarUrl,
            excerpt = excerpt?.let(plainText),
            authorId = author?.id.orEmpty(),
            authorUrlToken = author?.urlToken.orEmpty(),
            questionId = question.id,
        )
    }

    is Feed.ArticleTarget -> {
        Article(
            title = plainText(title),
            type = ArticleType.Article,
            id = id,
            authorName = plainText(author.name),
            authorBio = author.headline,
            avatarSrc = author.avatarUrl,
            excerpt = plainText(excerpt),
            authorId = author.id,
            authorUrlToken = author.urlToken.orEmpty(),
        )
    }

    is Feed.PinTarget -> {
        Pin(id = id, authorName = plainText(author.name))
    }

    is Feed.QuestionTarget -> {
        Question(questionId = id, title = plainText(title))
    }

    is Feed.VideoTarget -> {
        null
    }
}

suspend fun fetchHighestQualityZhihuVideoUrl(
    httpClient: HttpClient,
    videoId: String,
    contentId: String,
    contentType: String = "answer",
    xsrfToken: String? = null,
    configureRequest: HttpRequestBuilder.() -> Unit = {},
): String? {
    val response = httpClient.post("https://www.zhihu.com/api/v4/video/play_info?r=$videoId") {
        contentType(ContentType.Application.Json)
        xsrfToken?.let { header("x-xsrftoken", it) }
        header("x-app-za", "OS=webplayer")
        header("x-referer", "")
        setBody(
            """{"content_id":"$contentId","content_type_str":"$contentType","video_id":"$videoId","scene_code":"answer_detail_web","is_only_video":true}""",
        )
        configureRequest()
    }

    if (response.status != HttpStatusCode.OK) return null
    val body = ZhihuJson.json.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: return null
    return selectHighestQualityZhihuVideoUrl(body)
}

fun selectHighestQualityZhihuVideoUrl(jsonResponse: JsonObject): String? {
    if (jsonResponse.hasZhihuError) return null
    val video = jsonResponse["video_play"] as? JsonObject ?: return null
    val playlist = video["playlist"] as? JsonObject ?: return null
    val mp4List = playlist["mp4"] as? JsonArray ?: return null

    var bestUrl: String? = null
    var maxBitrate = -1
    for (item in mp4List) {
        val stream = item as? JsonObject ?: continue
        val bitrate = (stream["bitrate"] as? JsonPrimitive)?.intOrNull ?: 0
        if (bitrate <= maxBitrate) continue
        // 先找到这一档可用的地址，避免空地址或坏条目遮住其他清晰度。
        val urls = stream["url"] as? JsonArray ?: continue
        val url = urls.firstNotNullOfOrNull { value ->
            (value as? JsonPrimitive)?.content?.takeIf(::isHttpsUrlWithoutUserInfo)
        } ?: continue
        bestUrl = url
        maxBitrate = bitrate
    }
    return bestUrl
}

object ZhihuJson {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    fun snakeCaseToCamelCase(snakeCase: String): String {
        if (snakeCase.isEmpty() || (snakeCase[0] in 'a'..'z' && '_' !in snakeCase)) return snakeCase
        return buildString(snakeCase.length) {
            var capitalize = true
            for (char in snakeCase) {
                if (char == '_') {
                    capitalize = true
                } else {
                    if (capitalize) append(char.uppercase()) else append(char)
                    capitalize = false
                }
            }
        }.replaceFirstChar { it.lowercase() }
    }

    fun snakeCaseToCamelCase(json: JsonElement): JsonElement = when (json) {
        is JsonObject -> {
            buildJsonObject {
                for ((key, value) in json) {
                    // cookie/cookies 的子键是服务端签发的动态凭据名，不是模型字段，必须逐字保留。
                    put(
                        snakeCaseToCamelCase(key),
                        if (key == "cookie" || key == "cookies") value else snakeCaseToCamelCase(value),
                    )
                }
            }
        }

        is JsonArray -> {
            buildJsonArray {
                for (item in json) {
                    add(snakeCaseToCamelCase(item))
                }
            }
        }

        else -> {
            json
        }
    }

    inline fun <reified T> decodeJson(json: JsonElement): T =
        this.json.decodeFromJsonElement(snakeCaseToCamelCase(json))

    fun <T> decodeJson(serializer: KSerializer<T>, json: JsonElement): T =
        this.json.decodeFromJsonElement(serializer, snakeCaseToCamelCase(json))
}
