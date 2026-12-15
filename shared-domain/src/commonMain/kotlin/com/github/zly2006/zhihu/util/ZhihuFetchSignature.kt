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

@file:Suppress("ktlint:standard:argument-list-wrapping")

package com.github.zly2006.zhihu.util

import com.github.zly2006.zhihu.account.requestCookiesKey
import com.github.zly2006.zhihu.data.ZhihuJson
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.URLBuilder
import io.ktor.http.contentType
import kotlinx.serialization.serializer
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

const val ZHIHU_WEB_ZSE93 = "101_3_3.0"
internal const val ZHIHU_API_ZSE93 = "101_1_1.0"

internal val URLBuilder.isZhihuApiHost: Boolean
    get() = host.equals("api.zhihu.com", ignoreCase = true)

fun HttpRequestBuilder.signZhihuFetchRequest(
    zse93: String = if (url.isZhihuApiHost) ZHIHU_API_ZSE93 else ZHIHU_WEB_ZSE93,
    dc0: String?,
    body: String? = null,
) {
    val requestUrl = url.buildString()
    headers["x-zse-93"] = zse93
    headers["x-zse-96"] = ZhihuFetchSignature.createZse96Header(zse93, requestUrl, dc0, body)
    headers["x-requested-with"] = "fetch"
}

fun HttpRequestBuilder.signZhihuFetchRequest(
    cookies: Map<String, String>,
    body: String? = null,
) {
    val snapshot = cookies.toMap()
    attributes.put(requestCookiesKey, snapshot)
    val dc0 = snapshot["d_c0"]?.takeIf { it.isNotBlank() }
    // String 已是出站正文，表单也必须签名；只有 JSON 对象需要在这里序列化。
    val requestBody = body ?: this.body as? String ?: if (contentType() == ContentType.Application.Json) {
        bodyType?.kotlinType?.let { type ->
            ZhihuJson.json.encodeToString(serializer(type), this.body)
        }
    } else {
        null
    }
    signZhihuFetchRequest(dc0 = dc0, body = requestBody)
}

/** 移动端 API 使用独立的 zse93 签名变体。 */
fun HttpRequestBuilder.signZhihuMobileRequest(
    url: String,
    cookies: Map<String, String>,
    zse93: String = ZHIHU_API_ZSE93,
    body: String? = null,
) {
    val dc0 = cookies["d_c0"]?.takeIf { it.isNotBlank() } ?: return
    headers["x-zse-93"] = zse93
    header("x-zse-96", ZhihuFetchSignature.createZse96Header(zse93, url, dc0, body))
}

object ZhihuFetchSignature {
    fun createZse96Header(
        zse93: String,
        url: String,
        dc0: String?,
        body: String? = null,
        seed: Int = Random.nextInt(127),
    ): String {
        val pathname = "/" + url.substringAfter("//").substringAfter('/')
        val signSource = listOfNotNull(
            zse93,
            pathname,
            // /udid 首次没有设备 Cookie；空 Cookie／零字节 body 不加入摘要，也不留下分隔符。
            dc0?.takeIf { it.isNotBlank() },
            body?.takeIf { it.isNotEmpty() },
        ).joinToString("+")
        return "2.0_${ZseSigner.encryptZseV4(md5Hex(signSource), seed)}"
    }

    internal fun md5Hex(input: String): String = md5Hex(input.encodeToByteArray())

    fun md5Hex(message: ByteArray): String {
        val bitLength = message.size.toLong() * 8
        // 图片和语音可能很大，直接读取完整分组，仅复制需要填充的末尾一到两个分组。
        val fullBlocks = message.size / 64
        val remainder = message.size % 64
        val tail = ByteArray(if (remainder < 56) 64 else 128)
        message.copyInto(tail, startIndex = fullBlocks * 64)
        tail[remainder] = 0x80.toByte()
        for (i in 0 until 8) {
            tail[tail.size - 8 + i] = (bitLength ushr (8 * i)).toByte()
        }

        var a0 = 0x67452301
        var b0 = 0xefcdab89.toInt()
        var c0 = 0x98badcfe.toInt()
        var d0 = 0x10325476

        val words = IntArray(16)
        for (block in 0 until fullBlocks + tail.size / 64) {
            val complete = block < fullBlocks
            val bytes = if (complete) message else tail
            val chunkOffset = (if (complete) block else block - fullBlocks) * 64
            for (i in 0 until 16) {
                val offset = chunkOffset + i * 4
                words[i] = (bytes[offset].toInt() and 0xff) or
                    ((bytes[offset + 1].toInt() and 0xff) shl 8) or
                    ((bytes[offset + 2].toInt() and 0xff) shl 16) or
                    ((bytes[offset + 3].toInt() and 0xff) shl 24)
            }

            var a = a0
            var b = b0
            var c = c0
            var d = d0

            for (i in 0 until 64) {
                val f: Int
                val g: Int
                when (i) {
                    in 0..15 -> {
                        f = (b and c) or (b.inv() and d)
                        g = i
                    }

                    in 16..31 -> {
                        f = (d and b) or (d.inv() and c)
                        g = (5 * i + 1) % 16
                    }

                    in 32..47 -> {
                        f = b xor c xor d
                        g = (3 * i + 5) % 16
                    }

                    else -> {
                        f = c xor (b or d.inv())
                        g = (7 * i) % 16
                    }
                }

                val nextD = c
                c = b
                b += (a + f + MD5_K[i] + words[g]).rotateLeft(MD5_S[i])
                a = d
                d = nextD
            }

            a0 += a
            b0 += b
            c0 += c
            d0 += d
        }

        return buildString(32) {
            appendLittleEndianHex(a0)
            appendLittleEndianHex(b0)
            appendLittleEndianHex(c0)
            appendLittleEndianHex(d0)
        }
    }

    private fun StringBuilder.appendLittleEndianHex(value: Int) {
        for (i in 0 until 4) {
            val byte = (value ushr (8 * i)) and 0xff
            append(HEX[byte ushr 4])
            append(HEX[byte and 0x0f])
        }
    }

    private val HEX = "0123456789abcdef".toCharArray()

    private val MD5_S = intArrayOf(
        7,
        12,
        17,
        22,
        7,
        12,
        17,
        22,
        7,
        12,
        17,
        22,
        7,
        12,
        17,
        22,
        5,
        9,
        14,
        20,
        5,
        9,
        14,
        20,
        5,
        9,
        14,
        20,
        5,
        9,
        14,
        20,
        4,
        11,
        16,
        23,
        4,
        11,
        16,
        23,
        4,
        11,
        16,
        23,
        4,
        11,
        16,
        23,
        6,
        10,
        15,
        21,
        6,
        10,
        15,
        21,
        6,
        10,
        15,
        21,
        6,
        10,
        15,
        21,
    )

    private val MD5_K = IntArray(64) { index ->
        floor(abs(sin((index + 1).toDouble())) * 4_294_967_296.0).toLong().toInt()
    }
}
