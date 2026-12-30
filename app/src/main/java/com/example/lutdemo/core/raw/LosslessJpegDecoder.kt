package com.example.lutdemo.core.raw

/**
 * 无损 JPEG（SOF3 / ITU T.81 Annex H）解码器，DNG 的压缩类型 7 用的就是它。
 *
 * 支持 1..4 个分量、2..16bit、Huffman 编码的差分脉冲（DPCM）扫描：
 * - 单分量用于 CFA 拜耳原始数据；
 * - 多分量（交织扫描，每像素各分量依次编码、各自独立的 DC Huffman 表与预测器）
 *   用于 Adobe Lightroom 等生成的 LinearRaw DNG（3 通道线性 RGB）。
 * 输出是每像素 16bit 无符号采样值（0..65535），多分量按像素交错排列。
 *
 * 纯 Kotlin、无 Android 依赖，可直接在 JVM 单测里验证。
 */
object LosslessJpegDecoder {

    class Decoded(
        val width: Int,
        val height: Int,
        val precision: Int,
        /** 交错采样：索引 = (y * width + x) * [components] + 分量序号 */
        val samples: ShortArray,
        /** 分量数（1 = 单通道 RAW，3 = LinearRaw RGB） */
        val components: Int = 1
    )

    private const val MAX_WIDTH = 20_000
    private const val MAX_HEIGHT = 20_000

    /** 解码一段完整的无损 JPEG 码流；不是 SOF3、多分量或数据损坏时返回 null */
    fun decode(data: ByteArray): Decoded? {
        if (data.size < 4) return null
        if ((data[0].toInt() and 0xFF) != 0xFF || (data[1].toInt() and 0xFF) != 0xD8) return null

        val dcTables = arrayOfNulls<HuffmanTable>(4)
        var width = 0
        var height = 0
        var precision = 0
        var components = 0
        var componentIds = IntArray(0)
        var predictor = -1
        var pointTransform = 0
        var restartInterval = 0
        var sawSof = false

        var pos = 2
        while (pos + 1 < data.size) {
            if ((data[pos].toInt() and 0xFF) != 0xFF) {
                pos++
                continue
            }
            while (pos < data.size && (data[pos].toInt() and 0xFF) == 0xFF) pos++
            if (pos >= data.size) break
            val marker = data[pos++].toInt() and 0xFF
            when {
                marker == 0xD9 -> return null
                marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7 -> Unit
                marker == 0xC3 -> {
                    val len = segmentLength(data, pos) ?: return null
                    val end = pos + len
                    if (len < 8 + 3 || end > data.size) return null
                    precision = data[pos + 2].toInt() and 0xFF
                    height = u16(data, pos + 3)
                    width = u16(data, pos + 5)
                    components = data[pos + 7].toInt() and 0xFF
                    if (precision !in 2..16 || width <= 0 || height <= 0 ||
                        width > MAX_WIDTH || height > MAX_HEIGHT
                    ) return null
                    // 单分量（CFA RAW）与多分量（LinearRaw，最多 4 通道）的基本无损 JPEG
                    if (components !in 1..4) return null
                    val compLen = pos + 8 + components * 3
                    if (compLen > end) return null
                    componentIds = IntArray(components) { data[pos + 8 + it * 3].toInt() and 0xFF }
                    sawSof = true
                    pos = end
                }
                marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC -> {
                    // 其它帧类型（基线 / 渐进 / 算术编码等）不是无损 RAW
                    return null
                }
                marker == 0xC4 -> {
                    val len = segmentLength(data, pos) ?: return null
                    val end = pos + len
                    if (end > data.size) return null
                    var p = pos + 2
                    while (p < end) {
                        val tcTh = data[p].toInt() and 0xFF
                        p++
                        if (p + 16 > end) return null
                        val counts = IntArray(17)
                        var total = 0
                        for (i in 1..16) {
                            counts[i] = data[p + i - 1].toInt() and 0xFF
                            total += counts[i]
                        }
                        p += 16
                        if (p + total > end || total > 256) return null
                        val tableClass = tcTh shr 4
                        val id = tcTh and 0x0F
                        if (tableClass == 0 && id < dcTables.size) {
                            val values = IntArray(total) { data[p + it].toInt() and 0xFF }
                            dcTables[id] = HuffmanTable(counts, values)
                        }
                        p += total
                    }
                    pos = end
                }
                marker == 0xDD -> {
                    val len = segmentLength(data, pos) ?: return null
                    if (len < 4 || pos + len > data.size) return null
                    restartInterval = u16(data, pos + 2)
                    pos += len
                }
                marker == 0xDA -> {
                    if (!sawSof) return null
                    val len = segmentLength(data, pos) ?: return null
                    val end = pos + len
                    if (end > data.size) return null
                    // SOS 段内容：Ns(1) + {Cs, TdTa}(2) + Ss(1) + Se(1) + AhAl(1)
                    val ns = data[pos + 2].toInt() and 0xFF
                    if (ns != components) return null
                    if (len < 6 + ns * 2) return null
                    val scanComponents = IntArray(ns)
                    val scanTables = arrayOfNulls<HuffmanTable>(ns)
                    for (i in 0 until ns) {
                        val cs = data[pos + 3 + i * 2].toInt() and 0xFF
                        // Td 在高半字节（无损模式只用 DC 表），Ta 低半字节忽略
                        val td = (data[pos + 4 + i * 2].toInt() and 0xFF) shr 4
                        val compIndex = componentIds.indexOf(cs)
                        if (compIndex < 0) return null
                        val table = dcTables.getOrNull(td) ?: return null
                        scanComponents[i] = compIndex
                        scanTables[i] = table
                    }
                    predictor = data[pos + 3 + ns * 2].toInt() and 0xFF
                    pointTransform = data[pos + 5 + ns * 2].toInt() and 0x0F
                    if (predictor !in 1..7 || pointTransform > 15) return null
                    return decodeScan(
                        data = data,
                        scanStart = end,
                        width = width,
                        height = height,
                        precision = precision,
                        components = components,
                        predictor = predictor,
                        pointTransform = pointTransform,
                        restartInterval = restartInterval,
                        scanComponents = scanComponents,
                        tables = scanTables.requireNoNulls()
                    )
                }
                else -> {
                    val len = segmentLength(data, pos) ?: return null
                    if (len < 2 || pos + len > data.size) return null
                    pos += len
                }
            }
        }
        return null
    }

    private fun decodeScan(
        data: ByteArray,
        scanStart: Int,
        width: Int,
        height: Int,
        precision: Int,
        components: Int,
        predictor: Int,
        pointTransform: Int,
        restartInterval: Int,
        scanComponents: IntArray,
        tables: Array<HuffmanTable>
    ): Decoded? {
        if (width.toLong() * height * components > 120_000_000L) return null
        val reader = BitReader(data, scanStart)
        val out = ShortArray(width * height * components)
        val ns = scanComponents.size
        // 每个分量各自维护上一行 / 当前行预测值
        val prev = Array(components) { IntArray(width) }
        val cur = Array(components) { IntArray(width) }
        val mask = if (precision >= 16) 0xFFFF else (1 shl precision) - 1
        var x = 0
        var y = 0
        var mcu = 0
        var rstIndex = 0
        // 无损 JPEG 规定：每行第一列用「首像素预测值」递推（初值 2^(P-1)），其余像素按 predictor
        val vpred = IntArray(components) { 1 shl (precision - 1) }

        while (y < height) {
            if (restartInterval > 0 && mcu > 0 && mcu % restartInterval == 0) {
                if (!reader.consumeRestart(0xD0 + (rstIndex and 7))) {
                    // 缺少重启标记说明码流异常
                    return null
                }
                rstIndex++
                // 重启后预测器重置，但扫描位置（x / y）从当前 MCU 继续
                for (c in 0 until components) {
                    prev[c].fill(0)
                    cur[c].fill(0)
                    vpred[c] = 1 shl (precision - 1)
                }
            }

            for (s in 0 until ns) {
                val c = scanComponents[s]
                val curRow = cur[c]
                val prevRow = prev[c]
                val pred = if (x == 0) {
                    vpred[c]
                } else if (y == 0) {
                    // 第一行固定用左邻预测，与 predictor 无关（ITU T.81 / dcraw 行为一致）
                    curRow[x - 1]
                } else {
                    val ra = curRow[x - 1]
                    val rb = prevRow[x]
                    val rc = prevRow[x - 1]
                    when (predictor) {
                        1 -> ra
                        2 -> rb
                        3 -> rc
                        4 -> ra + rb - rc
                        5 -> ra + ((rb - rc) shr 1)
                        6 -> rb + ((ra - rc) shr 1)
                        else -> (ra + rb) shr 1
                    }
                }

                val category = tables[s].decode(reader) ?: return null
                val diff = when {
                    category == 0 -> 0
                    category == 16 -> -32768
                    category in 1..15 -> {
                        val bits = reader.readBits(category)
                        if (bits < (1 shl (category - 1))) bits - ((1 shl category) - 1) else bits
                    }
                    else -> return null
                }
                if (reader.overrun) return null
                val value = (pred + diff) and mask
                if (x == 0) vpred[c] = value
                curRow[x] = value
                val stored = ((value shl pointTransform) and 0xFFFF).toShort()
                if (components == 1) {
                    out[y * width + x] = stored
                } else {
                    out[(y * width + x) * components + c] = stored
                }
            }
            x++
            mcu++
            if (x == width) {
                for (c in 0 until components) {
                    System.arraycopy(cur[c], 0, prev[c], 0, width)
                    cur[c].fill(0)
                }
                x = 0
                y++
            }
        }
        return Decoded(width, height, precision, out, components)
    }

    private fun segmentLength(data: ByteArray, pos: Int): Int? {
        if (pos + 2 > data.size) return null
        val len = u16(data, pos)
        if (len < 2) return null
        return len
    }

    private fun u16(data: ByteArray, pos: Int): Int {
        if (pos + 2 > data.size) return 0
        return ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
    }

    /** 规范 Huffman 表（按 16 位码长表建表，逐位解码） */
    private class HuffmanTable(counts: IntArray, values: IntArray) {
        private val minCode = IntArray(17)
        private val maxCode = IntArray(17)
        private val valPtr = IntArray(17)
        private val symbols = values
        private val valid: Boolean

        init {
            var code = 0
            var k = 0
            var ok = values.isNotEmpty()
            for (len in 1..16) {
                val count = counts[len]
                valPtr[len] = k
                minCode[len] = code
                if (count > 0) {
                    code += count
                    k += count
                    maxCode[len] = code - 1
                } else {
                    maxCode[len] = -1
                }
                if (k > symbols.size) ok = false
                code = code shl 1
            }
            valid = ok && k == symbols.size
        }

        fun decode(reader: BitReader): Int? {
            if (!valid) return null
            var code = 0
            for (len in 1..16) {
                val bit = reader.readBit()
                if (reader.overrun) return null
                code = (code shl 1) or bit
                if (maxCode[len] >= 0 && code <= maxCode[len]) {
                    val index = valPtr[len] + code - minCode[len]
                    return if (index in symbols.indices) symbols[index] else null
                }
            }
            return null
        }
    }

    /** 带 FF00 去填充的位读取器；遇到非 RST 标记时标记 overrun，避免越界读取 */
    private class BitReader(private val data: ByteArray, start: Int) {
        private var pos = start
        private var bitBuffer = 0
        private var bitCount = 0
        var overrun = false
            private set

        fun readBit(): Int {
            if (bitCount == 0) {
                val byte = nextByte()
                if (byte < 0) {
                    overrun = true
                    return 0
                }
                bitBuffer = byte
                bitCount = 8
            }
            bitCount--
            return (bitBuffer ushr bitCount) and 1
        }

        fun readBits(count: Int): Int {
            var value = 0
            var remaining = count
            while (remaining > 0) {
                if (bitCount == 0) {
                    val byte = nextByte()
                    if (byte < 0) {
                        overrun = true
                        return value shl remaining
                    }
                    bitBuffer = byte
                    bitCount = 8
                }
                val take = minOf(remaining, bitCount)
                val shift = bitCount - take
                val part = (bitBuffer ushr shift) and ((1 shl take) - 1)
                value = (value shl take) or part
                bitCount -= take
                remaining -= take
            }
            return value
        }

        /** 跳过字节对齐的填充位，然后寻找下一个 RST 标记 */
        fun consumeRestart(expected: Int): Boolean {
            bitCount = 0
            var i = pos
            while (i + 1 < data.size) {
                if ((data[i].toInt() and 0xFF) != 0xFF) {
                    i++
                    continue
                }
                val next = data[i + 1].toInt() and 0xFF
                if (next == 0xFF) {
                    i++
                    continue
                }
                if (next in 0xD0..0xD7) {
                    pos = i + 2
                    overrun = false
                    return next == expected
                }
                // 不是 RST：说明已经到 EOI 或其它段
                pos = i
                return false
            }
            return false
        }

        /** 读取一个数据字节并做 FF00 去填充；遇到标记返回 -1 */
        private fun nextByte(): Int {
            if (pos >= data.size) return -1
            val b = data[pos++].toInt() and 0xFF
            if (b != 0xFF) return b
            // FF 填充：跳过连续的 FF
            while (pos < data.size && (data[pos].toInt() and 0xFF) == 0xFF) pos++
            if (pos >= data.size) return -1
            val next = data[pos].toInt() and 0xFF
            if (next == 0x00) {
                pos++
                return 0xFF
            }
            // 真正的标记（RST / EOI / 下一个段）：不消费
            return -1
        }
    }
}
