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

package com.github.zly2006.zhihu.export

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.awt.image.BufferedImage
import java.io.DataOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.math.roundToInt

/** PNG 扫描行连续编码为一个文件；内存只保留一个 WebView 分片和 64 KiB 压缩块。 */
internal class DesktopPngWriter(
    output: OutputStream,
    private val width: Int,
    private val height: Int,
    dpi: Double,
) : AutoCloseable {
    private val stream = DataOutputStream(output)
    private val deflater = Deflater()
    private val chunkBuffer = ByteArray(64 * 1024)
    private var chunkSize = 0
    private var rows = 0
    private val compressed = DeflaterOutputStream(
        object : OutputStream() {
            override fun write(value: Int) = write(byteArrayOf(value.toByte()), 0, 1)

            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                var position = offset
                var remaining = length
                while (remaining > 0) {
                    val count = minOf(remaining, chunkBuffer.size - chunkSize)
                    bytes.copyInto(chunkBuffer, chunkSize, position, position + count)
                    chunkSize += count
                    position += count
                    remaining -= count
                    if (chunkSize == chunkBuffer.size) flushChunk()
                }
            }
        },
        deflater,
        64 * 1024,
    )

    init {
        try {
            require(width > 0 && height > 0)
            stream.write(byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10))
            val header = ByteBuffer
                .allocate(13)
                .putInt(width)
                .putInt(height)
                .put(8.toByte())
                .put(2.toByte())
                .put(0.toByte())
                .put(0.toByte())
                .put(0.toByte())
                .array()
            chunk("IHDR", header, header.size)
            val pixelsPerMetre = (dpi / 0.0254).roundToInt()
            val density = ByteBuffer
                .allocate(9)
                .putInt(pixelsPerMetre)
                .putInt(pixelsPerMetre)
                .put(1.toByte())
                .array()
            chunk("pHYs", density, density.size)
        } catch (error: Throwable) {
            deflater.end()
            throw error
        }
    }

    suspend fun writeStrip(image: BufferedImage, ensureOpen: () -> Unit) {
        require(image.width == width && image.height <= height - rows)
        val pixels = IntArray(width)
        val row = ByteArray(width * 3 + 1)
        row[0] = 1 // Sub 过滤保持文字区域的压缩效率，无需缓存上一条扫描行。
        repeat(image.height) { y ->
            currentCoroutineContext().ensureActive()
            ensureOpen()
            image.getRGB(0, y, width, 1, pixels, 0, width)
            var previous = 0
            for (x in 0 until width) {
                val pixel = pixels[x]
                row[1 + x * 3] = ((pixel ushr 16 and 255) - (previous ushr 16 and 255)).toByte()
                row[2 + x * 3] = ((pixel ushr 8 and 255) - (previous ushr 8 and 255)).toByte()
                row[3 + x * 3] = ((pixel and 255) - (previous and 255)).toByte()
                previous = pixel
            }
            compressed.write(row)
            rows++
        }
    }

    fun finish() {
        check(rows == height)
        compressed.finish()
        flushChunk()
        chunk("IEND", ByteArray(0), 0)
        stream.flush()
    }

    private fun flushChunk() {
        if (chunkSize > 0) {
            chunk("IDAT", chunkBuffer, chunkSize)
            chunkSize = 0
        }
    }

    private fun chunk(type: String, bytes: ByteArray, length: Int) {
        val name = type.toByteArray(Charsets.US_ASCII)
        val crc = CRC32().apply {
            update(name)
            update(bytes, 0, length)
        }
        stream.writeInt(length)
        stream.write(name)
        stream.write(bytes, 0, length)
        stream.writeInt(crc.value.toInt())
    }

    override fun close() = deflater.end()
}
