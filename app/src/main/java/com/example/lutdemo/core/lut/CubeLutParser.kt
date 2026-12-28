package com.example.lutdemo.core.lut

import java.io.BufferedReader
import java.io.File
import java.io.Reader
import java.util.Locale

/**
 * 标准 `.cube` 3D LUT 解析器（纯 Kotlin，无第三方依赖）。
 *
 * 支持的指令：
 * - `TITLE "名称"`（可选）
 * - `LUT_3D_SIZE 33`（必需）
 * - `LUT_1D_SIZE n`（可选，若存在则跳过前面的 1D 数据段）
 * - `DOMAIN_MIN` / `DOMAIN_MAX`（可选，默认 0..1）
 * - `#` 注释、空行
 *
 * 不支持的指令（例如 `LUT_3D_INPUT_RANGE`）会被忽略；数据行格式错误直接抛异常，
 * 方便定位文件问题。
 */
object CubeLutParser {

    private val WHITESPACE = Regex("\\s+")

    /** 从文件解析（调用方负责线程） */
    fun parse(file: File): CubeLut {
        require(file.exists()) { "LUT 文件不存在：${file.absolutePath}" }
        return file.bufferedReader().use { parse(it) }
    }

    /** 从任意 Reader 解析 */
    fun parse(reader: Reader): CubeLut {
        val buffered = if (reader is BufferedReader) reader else reader.buffered()
        var title: String? = null
        var size3d = 0
        var pending1dRows = 0
        val domainMin = floatArrayOf(0f, 0f, 0f)
        val domainMax = floatArrayOf(1f, 1f, 1f)

        // 可增长的浮点缓冲区，避免 ArrayList<Float> 装箱
        var buffer = FloatArray(1 shl 14)
        var length = 0

        fun append(value: Float) {
            if (length == buffer.size) buffer = buffer.copyOf(buffer.size * 2)
            buffer[length++] = value
        }

        var firstLine = true
        buffered.forEachLine { rawLine ->
            var line = rawLine
            if (firstLine) {
                // 处理 UTF-8 BOM
                line = line.removePrefix("\uFEFF")
                firstLine = false
            }
            line = line.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachLine

            val head = line[0]
            if (!head.isLetter()) {
                // 数据行：可能是要跳过的 1D 表，也可能是 3D 表
                if (pending1dRows > 0) {
                    pending1dRows--
                    return@forEachLine
                }
                val tokens = line.split(WHITESPACE)
                if (tokens.size < 3) return@forEachLine
                append(tokens[0].toFloat())
                append(tokens[1].toFloat())
                append(tokens[2].toFloat())
                return@forEachLine
            }

            // 关键字行
            val tokens = line.split(WHITESPACE)
            when (tokens[0].uppercase(Locale.US)) {
                "TITLE" -> title = line.substring("TITLE".length).trim().trim('"').takeIf { it.isNotEmpty() }
                "LUT_3D_SIZE" -> size3d = tokens.getOrNull(1)?.toIntOrNull()
                    ?: throw IllegalArgumentException("LUT_3D_SIZE 数值非法：$line")
                "LUT_1D_SIZE" -> pending1dRows = tokens.getOrNull(1)?.toIntOrNull() ?: 0
                "DOMAIN_MIN" -> readTriple(tokens, domainMin)
                "DOMAIN_MAX" -> readTriple(tokens, domainMax)
                else -> Unit // 其他指令忽略
            }
        }

        require(size3d >= 2) { "缺少或非法的 LUT_3D_SIZE，无法解析 3D LUT" }
        val expected = size3d * size3d * size3d * 3
        require(length == expected) {
            "LUT 数据不完整：期望 $expected 个浮点数（${size3d}³×3），实际 $length 个"
        }
        return CubeLut(
            title = title,
            size = size3d,
            domainMin = domainMin,
            domainMax = domainMax,
            data = buffer.copyOf(length)
        )
    }

    /** 从字符串解析（便于单元测试） */
    fun parse(text: String): CubeLut = parse(text.reader())

    /** 读取 "DOMAIN_MIN 0.0 0.0 0.0" 这类三值指令 */
    private fun readTriple(tokens: List<String>, target: FloatArray) {
        if (tokens.size < 4) return
        for (i in 0..2) {
            target[i] = tokens[i + 1].toFloatOrNull() ?: target[i]
        }
    }
}
