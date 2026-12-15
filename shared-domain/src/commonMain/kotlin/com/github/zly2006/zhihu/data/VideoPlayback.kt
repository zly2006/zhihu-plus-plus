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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.data

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.util.signZhihuFetchRequest

/** 视频请求和签名使用同一份账号快照，切号时由原客户端取消。 */
suspend fun ZhihuAccountClient.resolveVideoPlaybackUrl(video: Video, contentId: String, contentType: String): String? =
    withAuthenticatedClient { client, cookies ->
        fetchHighestQualityZhihuVideoUrl(client, video.id.toString(), contentId, contentType, cookies["_xsrf"]) {
            signZhihuFetchRequest(cookies)
        }
    }
