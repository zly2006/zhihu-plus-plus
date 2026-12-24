package com.github.zly2006.zhihu.account

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

/**
 * 纯 Kotlin 二维码生成器（Byte 模式、ECC-L、Version 1–10，最多支持 271 字节 UTF-8），
 * 离线直接渲染为 Skia [ImageBitmap]，用于 HarmonyOS 扫码登录二维码展示。
 */
actual fun generateQrLoginBitmap(content: String): ImageBitmap {
    val modules = encodeQrByteModeEccL(content.encodeToByteArray())
    val quietZone = 4
    val totalModules = modules.size + quietZone * 2
    val scale = (360 / totalModules).coerceAtLeast(4)
    val pixelSize = totalModules * scale

    val pixels = ByteArray(pixelSize * pixelSize * 4)
    for (y in 0 until pixelSize) {
        val my = y / scale - quietZone
        for (x in 0 until pixelSize) {
            val mx = x / scale - quietZone
            val dark = my in modules.indices && mx in modules.indices && modules[my][mx]
            val v = if (dark) 0x00.toByte() else 0xFF.toByte()
            val idx = (y * pixelSize + x) * 4
            pixels[idx] = v
            pixels[idx + 1] = v
            pixels[idx + 2] = v
            pixels[idx + 3] = 0xFF.toByte()
        }
    }

    val bitmap = Bitmap()
    val info = ImageInfo(pixelSize, pixelSize, ColorType.RGBA_8888, ColorAlphaType.OPAQUE)
    bitmap.allocPixels(info)
    bitmap.installPixels(info, pixels, pixelSize * 4)
    return org.jetbrains.skia.Image.makeFromBitmap(bitmap).toComposeImageBitmap()
}

private data class QrVersionSpec(
    val version: Int,
    val dataCodewords: Int,
    val ecCodewordsPerBlock: Int,
    val blocksGroup1: Int,
    val dataPerBlock1: Int,
    val blocksGroup2: Int = 0,
    val dataPerBlock2: Int = 0,
    val alignments: IntArray = intArrayOf(),
)

private val QR_SPECS_ECC_L = listOf(
    QrVersionSpec(1, 19, 7, 1, 19, alignments = intArrayOf()),
    QrVersionSpec(2, 34, 10, 1, 34, alignments = intArrayOf(6, 18)),
    QrVersionSpec(3, 55, 15, 1, 55, alignments = intArrayOf(6, 22)),
    QrVersionSpec(4, 80, 20, 1, 80, alignments = intArrayOf(6, 26)),
    QrVersionSpec(5, 108, 26, 1, 108, alignments = intArrayOf(6, 30)),
    QrVersionSpec(6, 136, 18, 2, 68, alignments = intArrayOf(6, 34)),
    QrVersionSpec(7, 156, 20, 2, 78, alignments = intArrayOf(6, 22, 38)),
    QrVersionSpec(8, 194, 24, 2, 97, alignments = intArrayOf(6, 24, 42)),
    QrVersionSpec(9, 232, 30, 2, 116, alignments = intArrayOf(6, 26, 46)),
    QrVersionSpec(10, 274, 18, 2, 68, 2, 69, alignments = intArrayOf(6, 28, 50)),
)

private fun encodeQrByteModeEccL(payload: ByteArray): Array<BooleanArray> {
    val spec = QR_SPECS_ECC_L.firstOrNull { s ->
        val countBits = if (s.version <= 9) 8 else 16
        (4 + countBits + payload.size * 8) <= s.dataCodewords * 8
    } ?: error("QR payload too long (${payload.size} bytes, max 271 bytes)")

    val bits = mutableListOf<Int>()
    fun appendBits(value: Int, count: Int) {
        for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
    }

    appendBits(0b0100, 4)
    appendBits(payload.size, if (spec.version <= 9) 8 else 16)
    for (b in payload) appendBits(b.toInt() and 0xFF, 8)

    val maxBits = spec.dataCodewords * 8
    appendBits(0, minOf(4, maxBits - bits.size))
    while (bits.size % 8 != 0) bits.add(0)
    val padBytes = intArrayOf(0xEC, 0x11)
    var padIndex = 0
    while (bits.size < maxBits) {
        appendBits(padBytes[padIndex++ % 2], 8)
    }

    val dataBytes = IntArray(spec.dataCodewords) { i ->
        var v = 0
        for (b in 0 until 8) v = (v shl 1) or bits[i * 8 + b]
        v
    }

    val dataBlocks = mutableListOf<IntArray>()
    val ecBlocks = mutableListOf<IntArray>()
    val gen = rsGeneratorPoly(spec.ecCodewordsPerBlock)
    var offset = 0
    repeat(spec.blocksGroup1) {
        val block = dataBytes.copyOfRange(offset, offset + spec.dataPerBlock1)
        offset += spec.dataPerBlock1
        dataBlocks.add(block)
        ecBlocks.add(rsRemainder(block, gen))
    }
    repeat(spec.blocksGroup2) {
        val block = dataBytes.copyOfRange(offset, offset + spec.dataPerBlock2)
        offset += spec.dataPerBlock2
        dataBlocks.add(block)
        ecBlocks.add(rsRemainder(block, gen))
    }

    val finalBits = mutableListOf<Int>()
    val maxDataLen = maxOf(spec.dataPerBlock1, spec.dataPerBlock2)
    for (i in 0 until maxDataLen) {
        for (block in dataBlocks) {
            if (i < block.size) {
                for (b in 7 downTo 0) finalBits.add((block[i] ushr b) and 1)
            }
        }
    }
    for (i in 0 until spec.ecCodewordsPerBlock) {
        for (block in ecBlocks) {
            for (b in 7 downTo 0) finalBits.add((block[i] ushr b) and 1)
        }
    }

    val size = spec.version * 4 + 17
    val modules = Array(size) { BooleanArray(size) }
    val isFunction = Array(size) { BooleanArray(size) }

    fun setFunction(x: Int, y: Int, dark: Boolean) {
        modules[y][x] = dark
        isFunction[y][x] = true
    }

    fun placeFinder(cx: Int, cy: Int) {
        for (dy in -4..4) {
            for (dx in -4..4) {
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until size && y in 0 until size) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFunction(x, y, dist != 2 && dist != 4)
                }
            }
        }
    }

    placeFinder(3, 3)
    placeFinder(size - 4, 3)
    placeFinder(3, size - 4)

    for (i in 0 until size) {
        if (!isFunction[6][i]) setFunction(i, 6, i % 2 == 0)
        if (!isFunction[i][6]) setFunction(6, i, i % 2 == 0)
    }

    val aligns = spec.alignments
    for (ay in aligns) {
        for (ax in aligns) {
            val onFinder = (ax <= 8 && ay <= 8) || (ax >= size - 9 && ay <= 8) || (ax <= 8 && ay >= size - 9)
            if (onFinder) continue
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFunction(ax + dx, ay + dy, dist != 1)
                }
            }
        }
    }

    // Reserve format & dark module areas
    for (i in 0..8) {
        if (i != 6) {
            setFunction(8, i, false)
            setFunction(i, 8, false)
        }
    }
    for (i in 0..7) {
        setFunction(size - 1 - i, 8, false)
        setFunction(8, size - 1 - i, false)
    }
    setFunction(8, size - 8, true)

    if (spec.version >= 7) {
        val verBits = encodeVersionInfo(spec.version)
        for (i in 0 until 18) {
            val bit = ((verBits ushr i) and 1) != 0
            val a = size - 11 + (i % 3)
            val b = i / 3
            setFunction(a, b, bit)
            setFunction(b, a, bit)
        }
    }

    var bitIdx = 0
    var upward = true
    var x = size - 1
    while (x >= 1) {
        if (x == 6) x--
        for (step in 0 until size) {
            val y = if (upward) size - 1 - step else step
            for (dx in 0..1) {
                val col = x - dx
                if (!isFunction[y][col]) {
                    modules[y][col] = if (bitIdx < finalBits.size) finalBits[bitIdx++] != 0 else false
                }
            }
        }
        upward = !upward
        x -= 2
    }

    // Apply mask 0 ((row + col) % 2 == 0) and write ECC-L format bits
    val mask = 0
    for (r in 0 until size) {
        for (c in 0 until size) {
            if (!isFunction[r][c] && (r + c) % 2 == 0) {
                modules[r][c] = !modules[r][c]
            }
        }
    }
    val fmt = encodeFormatBits(eccLevelBits = 0b01, mask = mask)
    for (i in 0..5) modules[8][i] = ((fmt ushr (14 - i)) and 1) != 0
    modules[8][7] = ((fmt ushr 8) and 1) != 0
    modules[8][8] = ((fmt ushr 7) and 1) != 0
    modules[7][8] = ((fmt ushr 6) and 1) != 0
    for (i in 0..5) modules[5 - i][8] = ((fmt ushr (5 - i)) and 1) != 0

    for (i in 0..7) modules[8][size - 1 - i] = ((fmt ushr i) and 1) != 0
    for (i in 0..6) modules[size - 7 + i][8] = ((fmt ushr (14 - i)) and 1) != 0
    modules[size - 8][8] = true

    return modules
}

private fun encodeFormatBits(eccLevelBits: Int, mask: Int): Int {
    val data = (eccLevelBits shl 3) or mask
    var rem = data
    repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
    return ((data shl 10) or rem) xor 0x5412
}

private fun encodeVersionInfo(version: Int): Int {
    var rem = version
    repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
    return (version shl 12) or rem
}

private fun gfMul(a: Int, b: Int): Int {
    var x = a
    var y = b
    var res = 0
    repeat(8) {
        if ((y and 1) != 0) res = res xor x
        val hi = (x and 0x80) != 0
        x = (x shl 1) and 0xFF
        if (hi) x = x xor 0x1D
        y = y ushr 1
    }
    return res
}

private fun rsGeneratorPoly(degree: Int): IntArray {
    var poly = IntArray(degree)
    poly[degree - 1] = 1
    var root = 1
    repeat(degree) {
        for (j in 0 until degree) {
            poly[j] = gfMul(poly[j], root)
            if (j + 1 < degree) poly[j] = poly[j] xor poly[j + 1]
        }
        root = gfMul(root, 2)
    }
    return poly
}

private fun rsRemainder(data: IntArray, generator: IntArray): IntArray {
    val result = IntArray(generator.size)
    for (b in data) {
        val factor = b xor result[0]
        for (i in 0 until result.size - 1) result[i] = result[i + 1]
        result[result.size - 1] = 0
        for (i in generator.indices) {
            result[i] = result[i] xor gfMul(generator[i], factor)
        }
    }
    return result
}
