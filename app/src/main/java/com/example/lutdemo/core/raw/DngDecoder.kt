package com.example.lutdemo.core.raw

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * DNG 原生解码器（纯 Kotlin、无 Android 依赖，可在 JVM 单测中验证）。
 *
 * 不再只提取内嵌 JPEG 预览，而是直接读 DNG 里的拜耳/线性原始像素：
 *
 * 1. 解析 TIFF IFD（含 SubIFD）定位 CFA（Photometric=32803）或 LinearRaw（34892）子图，
 *    主图在 SubIFD 时继承 IFD0 上的 DNG 标签（色彩矩阵、白平衡、白平衡系数等）；
 * 2. 按 Strip / Tile 读取原始采样：未压缩（8 / 16bit）与无损 JPEG（SOF3，单分量 CFA
 *    或 3 分量 LinearRaw）；支持 LinearizationTable 线性化表；
 * 3. 黑电平 / 白电平归一化 → 白平衡（AsShotNeutral）→ 去马赛克（Malvar-He-Cutler，
 *    仅 CFA）→ 色彩矩阵到线性 sRGB（含 D50→D65 色适应）→ sRGB 编码；
 * 4. 输出与传感器有效画幅同分辨率的 ARGB 像素（预览时按偶数因子降采样以提速）。
 *
 * 仅支持常规 2×2 拜耳阵列的 CFA DNG 与 3 通道 LinearRaw DNG；遇到不支持的压缩 /
 * 其它 Photometric 等情况返回 null，由上层回退到内嵌 JPEG 预览。
 */
object DngDecoder {

    /** 原生解码结果；[width]×[height] 是已应用裁剪、尚未应用方向旋转的尺寸 */
    class Result(
        val width: Int,
        val height: Int,
        val argb: IntArray,
        /** TIFF 方向（1..8），与 EXIF Orientation 一致 */
        val orientation: Int,
        /** 传感器原始画幅（宽 / 高） */
        val rawWidth: Int,
        val rawHeight: Int
    )

    private const val MAX_RAW_PIXELS = 50_000_000L

    // TIFF / DNG 标签
    private const val TAG_IMAGE_WIDTH = 256
    private const val TAG_IMAGE_LENGTH = 257
    private const val TAG_BITS_PER_SAMPLE = 258
    private const val TAG_COMPRESSION = 259
    private const val TAG_PHOTOMETRIC = 262
    private const val TAG_STRIP_OFFSETS = 273
    private const val TAG_ORIENTATION = 274
    private const val TAG_SAMPLES_PER_PIXEL = 277
    private const val TAG_ROWS_PER_STRIP = 278
    private const val TAG_STRIP_BYTE_COUNTS = 279
    private const val TAG_PLANAR_CONFIG = 284
    private const val TAG_TILE_WIDTH = 322
    private const val TAG_TILE_LENGTH = 323
    private const val TAG_TILE_OFFSETS = 324
    private const val TAG_TILE_BYTE_COUNTS = 325
    private const val TAG_SUB_IFDS = 330
    private const val TAG_CFA_REPEAT_DIM = 33421
    private const val TAG_CFA_PATTERN = 33422
    private const val TAG_BLACK_LEVEL = 50714
    private const val TAG_WHITE_LEVEL = 50717
    private const val TAG_DEFAULT_CROP_ORIGIN = 50719
    private const val TAG_DEFAULT_CROP_SIZE = 50720
    private const val TAG_COLOR_MATRIX1 = 50721
    private const val TAG_AS_SHOT_NEUTRAL = 50728
    private const val TAG_BASELINE_EXPOSURE = 50730
    private const val TAG_CFA_PLANE_COLOR = 50710
    private const val TAG_CFA_LAYOUT = 50711
    private const val TAG_LINEARIZATION_TABLE = 50712
    private const val TAG_BLACK_LEVEL_REPEAT_DIM = 50713
    private const val TAG_COLOR_MATRIX2 = 50722
    private const val TAG_CAMERA_CALIBRATION1 = 50723
    private const val TAG_CAMERA_CALIBRATION2 = 50724
    private const val TAG_ANALOG_BALANCE = 50727
    private const val TAG_AS_SHOT_WHITE_XY = 50729
    private const val TAG_CALIBRATION_ILLUMINANT1 = 50778
    private const val TAG_CALIBRATION_ILLUMINANT2 = 50779
    private const val TAG_FORWARD_MATRIX1 = 50964
    private const val TAG_FORWARD_MATRIX2 = 50965

    private const val COMPRESSION_NONE = 1
    private const val COMPRESSION_LOSSLESS_JPEG = 7
    private const val PHOTOMETRIC_CFA = 32803
    private const val PHOTOMETRIC_LINEAR_RAW = 34892

    private val D50_XY = doubleArrayOf(0.3457, 0.3585)
    private val D65_XY = doubleArrayOf(0.3127, 0.3290)

    /** Bradford 色适应矩阵（线性） */
    private val BRADFORD = doubleArrayOf(
        0.8951, 0.2664, -0.1614,
        -0.7502, 1.7135, 0.0367,
        0.0389, -0.0685, 1.0296
    )

    /** XYZ D65 → 线性 sRGB */
    private val XYZ_TO_LINEAR_SRGB_D = doubleArrayOf(
        3.2406, -1.5372, -0.4986,
        -0.9689, 1.8758, 0.0415,
        0.0557, -0.2040, 1.0570
    )

    /** D50 → D65 色适应（Bradford） */
    private val D50_TO_D65_D = doubleArrayOf(
        0.9555766, -0.0230393, 0.0631636,
        -0.0282895, 1.0099416, 0.0210077,
        0.0122982, -0.0204830, 1.3299098
    )

    private val XYZ_D50_TO_LINEAR_SRGB_D: DoubleArray by lazy {
        matMulD(XYZ_TO_LINEAR_SRGB_D, D50_TO_D65_D)
    }

    /** sRGB 编码查找表（线性 0..1 → 0..255 浮点，线性插值） */
    private val SRGB_ENCODE_LUT: FloatArray by lazy {
        FloatArray(4097) { i ->
            val x = i / 4096f
            val s = if (x <= 0.0031308f) x * 12.92f else 1.055f * x.toDouble().pow(1.0 / 2.4).toFloat() - 0.055f
            s * 255f
        }
    }

    /** 8×8 有序抖动矩阵（0..63），用于最终 8bit 量化，避免天空渐变出现色带 */
    private val BAYER8 = intArrayOf(
        0, 32, 8, 40, 2, 34, 10, 42,
        48, 16, 56, 24, 50, 18, 58, 26,
        12, 44, 4, 36, 14, 46, 6, 38,
        60, 28, 52, 20, 62, 30, 54, 22,
        3, 35, 11, 43, 1, 33, 9, 41,
        51, 19, 59, 27, 49, 17, 57, 25,
        15, 47, 7, 39, 13, 45, 5, 37,
        63, 31, 55, 23, 61, 29, 53, 21
    )

    /**
     * 尝试按 DNG 原始数据解码。
     *
     * @param maxSize 输出长边上限（预览用，传 null 表示全尺寸）
     * @return 不支持的 DNG / 数据损坏时返回 null（调用方回退到内嵌预览）
     */
    fun decode(buffer: ByteBuffer, maxSize: Int?): Result? {
        val order = detectOrder(buffer) ?: return null
        val buf = buffer.duplicate().order(order)
        val ifds = readIfds(buf) ?: return null

        // 找到包含原始像素数据的 IFD（CFA 优先，其次 LinearRaw；含 SubIFD）
        val rawIfd = ifds.asSequence()
            .filter { ifd ->
                val photo = ifd.int(buf, TAG_PHOTOMETRIC) ?: -1
                val w = ifd.int(buf, TAG_IMAGE_WIDTH) ?: 0
                val h = ifd.int(buf, TAG_IMAGE_LENGTH) ?: 0
                val compression = ifd.int(buf, TAG_COMPRESSION) ?: COMPRESSION_NONE
                (photo == PHOTOMETRIC_CFA || photo == PHOTOMETRIC_LINEAR_RAW) &&
                    (compression == COMPRESSION_NONE || compression == COMPRESSION_LOSSLESS_JPEG) &&
                    w > 0 && h > 0 &&
                    (ifd.entry(TAG_STRIP_OFFSETS) != null || ifd.entry(TAG_TILE_OFFSETS) != null)
            }
            .maxByOrNull { ifd ->
                val cfaBonus = if (ifd.int(buf, TAG_PHOTOMETRIC) == PHOTOMETRIC_CFA) 1 else 0
                (ifd.int(buf, TAG_IMAGE_WIDTH) ?: 0).toLong() *
                    (ifd.int(buf, TAG_IMAGE_LENGTH) ?: 0) * 10 + cfaBonus
            } ?: return null

        val width = rawIfd.int(buf, TAG_IMAGE_WIDTH) ?: return null
        val height = rawIfd.int(buf, TAG_IMAGE_LENGTH) ?: return null
        if (width <= 0 || height <= 0 || width.toLong() * height > MAX_RAW_PIXELS) return null

        val photometric = rawIfd.int(buf, TAG_PHOTOMETRIC) ?: return null
        val compression = rawIfd.int(buf, TAG_COMPRESSION) ?: COMPRESSION_NONE
        if (compression != COMPRESSION_NONE && compression != COMPRESSION_LOSSLESS_JPEG) return null
        val samplesPerPixel = rawIfd.int(buf, TAG_SAMPLES_PER_PIXEL) ?: 1
        val bits = rawIfd.int(buf, TAG_BITS_PER_SAMPLE) ?: 16
        // 无损 JPEG 帧头自带精度（2..16bit），DNG 的 BitsPerSample 常见 8/12/14/16；
        // 未压缩只支持标准 8bit / 16bit 容器
        if (bits !in 8..16) return null
        if (compression == COMPRESSION_NONE && bits != 8 && bits != 16) return null
        val planar = rawIfd.int(buf, TAG_PLANAR_CONFIG) ?: 1
        if (samplesPerPixel > 1 && planar != 1) return null

        val isCfa = photometric == PHOTOMETRIC_CFA
        var cfaPattern: IntArray? = null
        if (isCfa) {
            if (samplesPerPixel != 1) return null
            val dims = numbersDeep(buf, rawIfd, TAG_CFA_REPEAT_DIM, 4)
                ?.takeIf { it.size >= 2 }?.let { it[0].toInt() to it[1].toInt() } ?: (2 to 2)
            if (dims != 2 to 2) return null
            val cfaBytes = bytesDeep(buf, rawIfd, TAG_CFA_PATTERN) ?: return null
            if (cfaBytes.size < 4) return null
            val layout = intDeep(buf, rawIfd, TAG_CFA_LAYOUT) ?: 1
            if (layout != 1) return null
            // CFAPlaneColor 规定每个平面索引对应哪个颜色（默认 0,1,2 = R,G,B）
            val planeColorBytes = bytesDeep(buf, rawIfd, TAG_CFA_PLANE_COLOR)
            val planeColor = if (planeColorBytes != null && planeColorBytes.size >= 3) {
                IntArray(3) { planeColorBytes[it].toInt() and 0xFF }
            } else {
                intArrayOf(0, 1, 2)
            }
            if (planeColor.any { it !in 0..2 } || planeColor.toSet().size != 3) return null
            val pattern = IntArray(4) { i ->
                val plane = cfaBytes[i].toInt() and 0xFF
                if (plane in 0..2) planeColor[plane] else return null
            }
            if (pattern.count { it == 0 } != 1 || pattern.count { it == 1 } != 2 ||
                pattern.count { it == 2 } != 1
            ) return null
            cfaPattern = pattern
        } else if (photometric == PHOTOMETRIC_LINEAR_RAW) {
            if (samplesPerPixel != 3) return null
        } else {
            return null
        }

        val samples = readSamples(buf, rawIfd, width, height, samplesPerPixel, bits, compression)
            ?: return null

        // LinearizationTable：把存储的采样值（如 8bit 索引）映射到真正的线性值
        val linearization = numbersDeep(buf, rawIfd, TAG_LINEARIZATION_TABLE, 65_536)
            ?.takeIf { it.isNotEmpty() }
            ?.let { arr -> IntArray(arr.size) { arr[it].toInt().coerceIn(0, 0xFFFF) } }
        if (linearization != null) {
            val last = linearization.size - 1
            for (i in samples.indices) {
                val v = samples[i].toInt() and 0xFFFF
                samples[i] = linearization[if (v <= last) v else last].toShort()
            }
        }
        val effectiveBits = if (linearization != null) 16 else bits

        // 裁剪（DefaultCropOrigin / DefaultCropSize），越界时夹回原始尺寸
        val origin = numbersDeep(buf, rawIfd, TAG_DEFAULT_CROP_ORIGIN, 4)?.takeIf { it.size >= 2 }
        val cropSize = numbersDeep(buf, rawIfd, TAG_DEFAULT_CROP_SIZE, 4)?.takeIf { it.size >= 2 }
        val cropLeft = (origin?.get(0) ?: 0.0).roundToInt().coerceIn(0, width - 1)
        val cropTop = (origin?.get(1) ?: 0.0).roundToInt().coerceIn(0, height - 1)
        val cropWidth = (cropSize?.get(0) ?: (width - cropLeft).toDouble())
            .roundToInt().coerceIn(1, width - cropLeft)
        val cropHeight = (cropSize?.get(1) ?: (height - cropTop).toDouble())
            .roundToInt().coerceIn(1, height - cropTop)

        // 黑电平 / 白电平（每通道）
        val blackLevel = parseBlackLevel(buf, rawIfd, samplesPerPixel, cfaPattern)
        val whiteLevel = parseWhiteLevel(buf, rawIfd, samplesPerPixel, effectiveBits)
        for (c in 0 until 3) {
            if (whiteLevel[c] <= blackLevel[c]) return null
        }

        // 色彩解算按 DNG 规范（Mapping Camera Color Space to CIE XYZ Space）：
        // 双光源插值 → AsShotNeutral 迭代求白点 → Bradford 适配到 D50 → ForwardMatrix 或
        // ColorMatrix 求相机到 XYZ D50 → 白平衡与曝光一并折进最终矩阵，直接作用于原始 RGB。
        val baselineEv = (numbersDeep(buf, rawIfd, TAG_BASELINE_EXPOSURE, 2)?.firstOrNull() ?: 0.0)
            .coerceIn(-5.0, 5.0)
        val matrix = solveCameraMatrix(buf, rawIfd, baselineEv) ?: return null
        val wbGain = floatArrayOf(1f, 1f, 1f)
        // 基线曝光已按 DNG 规范归一化进矩阵，渲染阶段不再重复增益
        val exposureGain = 1f

        val orientation = (intDeep(buf, rawIfd, TAG_ORIENTATION) ?: 1)
            .let { if (it in 1..8) it else 1 }

        // 预览时按偶数因子做盒式降采样（CFA 保持 2×2 周期；LinearRaw 整块平均）
        var factor = 1
        if (maxSize != null && maxSize > 0) {
            val longSide = max(cropWidth, cropHeight)
            if (longSide > maxSize) {
                var candidate = 2
                while (longSide / (candidate * 2) >= maxSize) candidate *= 2
                factor = candidate
            }
        }
        val rw = width / factor
        val rh = height / factor
        if (rw <= 0 || rh <= 0) return null
        val outLeft = (cropLeft / factor).coerceIn(0, rw - 1)
        val outTop = (cropTop / factor).coerceIn(0, rh - 1)
        val outW = (cropWidth / factor).coerceIn(1, rw - outLeft)
        val outH = (cropHeight / factor).coerceIn(1, rh - outTop)

        val argb: IntArray? = if (isCfa && factor > 1) {
            // 预览降采样：直接对每个 f×f 块内的各 CFA 颜色分别求平均，得到低分辨率 RGB
            renderBayerDownsampled(
                samples = samples,
                width = width,
                cfaPattern = cfaPattern!!,
                factor = factor,
                outLeft = outLeft,
                outTop = outTop,
                outW = outW,
                outH = outH,
                black = blackLevel,
                white = whiteLevel,
                wbGain = wbGain,
                matrix = matrix,
                exposureGain = exposureGain
            )
        } else if (isCfa) {
            renderBayer(
                samples = samples,
                width = width,
                height = height,
                cfaPattern = cfaPattern!!,
                factor = factor,
                rw = rw,
                rh = rh,
                outLeft = outLeft,
                outTop = outTop,
                outW = outW,
                outH = outH,
                black = blackLevel,
                white = whiteLevel,
                wbGain = wbGain,
                matrix = matrix,
                exposureGain = exposureGain
            )
        } else if (factor > 1) {
            renderLinearRgbDownsampled(
                samples = samples,
                width = width,
                factor = factor,
                outLeft = outLeft,
                outTop = outTop,
                outW = outW,
                outH = outH,
                black = blackLevel,
                white = whiteLevel,
                wbGain = wbGain,
                matrix = matrix,
                exposureGain = exposureGain
            )
        } else {
            renderLinearRgb(
                samples = samples,
                width = width,
                height = height,
                outLeft = cropLeft,
                outTop = cropTop,
                outW = cropWidth,
                outH = cropHeight,
                black = blackLevel,
                white = whiteLevel,
                wbGain = wbGain,
                matrix = matrix,
                exposureGain = exposureGain
            )
        } ?: return null

        return Result(
            width = outW,
            height = outH,
            argb = argb ?: return null,
            orientation = orientation,
            rawWidth = width,
            rawHeight = height
        )
    }

    // ------------------------------------------------------------------ 渲染

    private fun renderBayer(
        samples: ShortArray,
        width: Int,
        height: Int,
        cfaPattern: IntArray,
        factor: Int,
        rw: Int,
        rh: Int,
        outLeft: Int,
        outTop: Int,
        outW: Int,
        outH: Int,
        black: FloatArray,
        white: FloatArray,
        wbGain: FloatArray,
        matrix: FloatArray,
        exposureGain: Float
    ): IntArray? {
        // 找到使 CFA 阵列平移后成为标准 RGGB 的偏移
        var ox = -1
        var oy = -1
        for (yy in 0..1) {
            for (xx in 0..1) {
                if (cfaPattern[(yy and 1) * 2 + (xx and 1)] == 0 &&
                    cfaPattern[(yy and 1) * 2 + ((xx + 1) and 1)] == 1 &&
                    cfaPattern[((yy + 1) and 1) * 2 + (xx and 1)] == 1 &&
                    cfaPattern[((yy + 1) and 1) * 2 + ((xx + 1) and 1)] == 2
                ) {
                    ox = xx
                    oy = yy
                }
            }
        }
        if (ox < 0 || oy < 0) return null

        val norm = normalizeBayer(
            samples, width, height, cfaPattern, factor, rw, rh, black, white, wbGain
        )

        val lut = SRGB_ENCODE_LUT
        val out = IntArray(outW * outH)
        val pw = rw + 4
        val rowM2 = FloatArray(pw)
        val rowM1 = FloatArray(pw)
        val row0 = FloatArray(pw)
        val rowP1 = FloatArray(pw)
        val rowP2 = FloatArray(pw)

        for (y in 0 until outH) {
            val gy = outTop + y
            loadPaddedRow(norm, rw, rh, gy - 2, rowM2)
            loadPaddedRow(norm, rw, rh, gy - 1, rowM1)
            loadPaddedRow(norm, rw, rh, gy, row0)
            loadPaddedRow(norm, rw, rh, gy + 1, rowP1)
            loadPaddedRow(norm, rw, rh, gy + 2, rowP2)

            val sy = (gy - oy) and 1
            val outRow = y * outW
            for (x in 0 until outW) {
                val gx = outLeft + x
                val i = gx + 2
                val sx = (gx - ox) and 1

                val c = row0[i]
                val n = rowM1[i]
                val s = rowP1[i]
                val w = row0[i - 1]
                val e = row0[i + 1]
                val nn = rowM2[i]
                val ss = rowP2[i]
                val ww = row0[i - 2]
                val ee = row0[i + 2]
                val nw = rowM1[i - 1]
                val ne = rowM1[i + 1]
                val sw = rowP1[i - 1]
                val se = rowP1[i + 1]

                // 四象限（标准 RGGB）：0 = R 位置，1 = G 在 R 行，2 = G 在 B 行，3 = B 位置
                val r: Float
                val g: Float
                val b: Float
                when {
                    sx == 0 && sy == 0 -> {
                        r = c
                        g = (4f * c + 2f * (n + s + w + e) - (nn + ss + ww + ee)) * 0.125f
                        b = (6f * c + 2f * (ne + nw + se + sw) - 1.5f * (nn + ss + ww + ee)) * 0.125f
                    }
                    sx == 1 && sy == 1 -> {
                        b = c
                        g = (4f * c + 2f * (n + s + w + e) - (nn + ss + ww + ee)) * 0.125f
                        r = (6f * c + 2f * (ne + nw + se + sw) - 1.5f * (nn + ss + ww + ee)) * 0.125f
                    }
                    sx == 1 && sy == 0 -> {
                        g = c
                        r = (5f * c + 4f * (w + e) - (ww + ee) + 0.5f * (nn + ss) - (nw + ne + sw + se)) * 0.125f
                        b = (5f * c + 4f * (n + s) - (nn + ss) + 0.5f * (ww + ee) - (nw + ne + sw + se)) * 0.125f
                    }
                    else -> {
                        g = c
                        r = (5f * c + 4f * (n + s) - (nn + ss) + 0.5f * (ww + ee) - (nw + ne + sw + se)) * 0.125f
                        b = (5f * c + 4f * (w + e) - (ww + ee) + 0.5f * (nn + ss) - (nw + ne + sw + se)) * 0.125f
                    }
                }
                out[outRow + x] = packColor(
                    r, g, b, matrix, exposureGain, lut,
                    BAYER8[((y and 7) shl 3) or (x and 7)]
                )
            }
        }
        return out
    }

    /**
     * 预览用的 CFA 降采样渲染：f（2 的幂，偶数）像素块内按颜色分别求平均，
     * 得到 target 分辨率的完整 RGB 再套色彩矩阵。
     */
    private fun renderBayerDownsampled(
        samples: ShortArray,
        width: Int,
        cfaPattern: IntArray,
        factor: Int,
        outLeft: Int,
        outTop: Int,
        outW: Int,
        outH: Int,
        black: FloatArray,
        white: FloatArray,
        wbGain: FloatArray,
        matrix: FloatArray,
        exposureGain: Float
    ): IntArray {
        // 每个 f×f 块（f 为偶数）里各颜色出现次数：R/B 各 f²/4，G 为 f²/2
        val quarter = factor * factor / 4
        val invR = 1f / quarter
        val invG = 1f / (quarter * 2)
        val lut = SRGB_ENCODE_LUT
        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            val blockTop = (outTop + y) * factor
            val outRow = y * outW
            for (x in 0 until outW) {
                val blockLeft = (outLeft + x) * factor
                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                for (dy in 0 until factor) {
                    val srcRow = (blockTop + dy) * width
                    val cfaRow = (dy and 1) * 2
                    for (dx in 0 until factor) {
                        val color = cfaPattern[cfaRow + (dx and 1)]
                        val v = normalizeSample(
                            samples[srcRow + blockLeft + dx],
                            black[color], white[color], wbGain[color]
                        )
                        when (color) {
                            0 -> sumR += v
                            1 -> sumG += v
                            else -> sumB += v
                        }
                    }
                }
                out[outRow + x] = packColor(
                    sumR * invR, sumG * invG, sumB * invR,
                    matrix, exposureGain, lut,
                    BAYER8[((y and 7) shl 3) or (x and 7)]
                )
            }
        }
        return out
    }

    private fun renderLinearRgb(
        samples: ShortArray,
        width: Int,
        height: Int,
        outLeft: Int,
        outTop: Int,
        outW: Int,
        outH: Int,
        black: FloatArray,
        white: FloatArray,
        wbGain: FloatArray,
        matrix: FloatArray,
        exposureGain: Float
    ): IntArray? {
        val lut = SRGB_ENCODE_LUT
        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            val sy = outTop + y
            val srcRow = sy * width
            val outRow = y * outW
            for (x in 0 until outW) {
                val sx = outLeft + x
                val base = (srcRow + sx) * 3
                val r = normalizeSample(samples[base], black[0], white[0], wbGain[0])
                val g = normalizeSample(samples[base + 1], black[1], white[1], wbGain[1])
                val b = normalizeSample(samples[base + 2], black[2], white[2], wbGain[2])
                out[outRow + x] = packColor(
                    r, g, b, matrix, exposureGain, lut,
                    BAYER8[((y and 7) shl 3) or (x and 7)]
                )
            }
        }
        return out
    }

    /** 线性 RGB 预览降采样：factor×factor 块内逐通道求平均 */
    private fun renderLinearRgbDownsampled(
        samples: ShortArray,
        width: Int,
        factor: Int,
        outLeft: Int,
        outTop: Int,
        outW: Int,
        outH: Int,
        black: FloatArray,
        white: FloatArray,
        wbGain: FloatArray,
        matrix: FloatArray,
        exposureGain: Float
    ): IntArray {
        val lut = SRGB_ENCODE_LUT
        val inv = 1f / (factor * factor)
        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            val blockTop = (outTop + y) * factor
            val outRow = y * outW
            for (x in 0 until outW) {
                val blockLeft = (outLeft + x) * factor
                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                for (dy in 0 until factor) {
                    val srcRow = (blockTop + dy) * width
                    for (dx in 0 until factor) {
                        val base = (srcRow + blockLeft + dx) * 3
                        sumR += normalizeSample(samples[base], black[0], white[0], wbGain[0])
                        sumG += normalizeSample(samples[base + 1], black[1], white[1], wbGain[1])
                        sumB += normalizeSample(samples[base + 2], black[2], white[2], wbGain[2])
                    }
                }
                out[outRow + x] = packColor(
                    sumR * inv, sumG * inv, sumB * inv,
                    matrix, exposureGain, lut,
                    BAYER8[((y and 7) shl 3) or (x and 7)]
                )
            }
        }
        return out
    }

    private fun normalizeBayer(
        samples: ShortArray,
        width: Int,
        height: Int,
        cfaPattern: IntArray,
        factor: Int,
        rw: Int,
        rh: Int,
        black: FloatArray,
        white: FloatArray,
        wbGain: FloatArray
    ): FloatArray {
        val out = FloatArray(rw * rh)
        for (y in 0 until rh) {
            val srcRow = y * width
            val dstRow = y * rw
            val cfaRow = (y and 1) * 2
            for (x in 0 until rw) {
                val color = cfaPattern[cfaRow + (x and 1)]
                out[dstRow + x] = normalizeSample(
                    samples[srcRow + x], black[color], white[color], wbGain[color]
                )
            }
        }
        return out
    }

    private fun normalizeSample(
        raw: Short,
        black: Float,
        white: Float,
        gain: Float
    ): Float {
        val value = (raw.toInt() and 0xFFFF).toFloat()
        val normalized = (value - black) / (white - black)
        val clamped = if (normalized < 0f) 0f else if (normalized > 1.5f) 1.5f else normalized
        return clamped * gain
    }

    private fun loadPaddedRow(src: FloatArray, rw: Int, rh: Int, y: Int, dst: FloatArray) {
        val sy = y.coerceIn(0, rh - 1)
        val base = sy * rw
        dst[0] = src[base]
        dst[1] = src[base]
        System.arraycopy(src, base, dst, 2, rw)
        dst[rw + 2] = src[base + rw - 1]
        dst[rw + 3] = src[base + rw - 1]
    }

    private fun packColor(
        r: Float,
        g: Float,
        b: Float,
        matrix: FloatArray,
        exposureGain: Float,
        lut: FloatArray,
        dither: Int
    ): Int {
        val lr = (matrix[0] * r + matrix[1] * g + matrix[2] * b) * exposureGain
        val lg = (matrix[3] * r + matrix[4] * g + matrix[5] * b) * exposureGain
        val lb = (matrix[6] * r + matrix[7] * g + matrix[8] * b) * exposureGain
        val offset = dither / 64f - 0.5f
        val r8 = encode(lr, lut, offset)
        val g8 = encode(lg, lut, offset)
        val b8 = encode(lb, lut, offset)
        return (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
    }

    private fun encode(value: Float, lut: FloatArray, dither: Float): Int {
        if (value <= 0f) return 0
        if (value >= 1f) return 255
        val pos = value * 4096f
        val i = pos.toInt().coerceAtMost(4095)
        val frac = pos - i
        val encoded = lut[i] + (lut[i + 1] - lut[i]) * frac
        val v = encoded + dither
        return if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt().coerceIn(0, 255)
    }

    // ------------------------------------------------------------------ 样点读取

    private fun readSamples(
        buf: ByteBuffer,
        ifd: Ifd,
        width: Int,
        height: Int,
        samplesPerPixel: Int,
        bits: Int,
        compression: Int
    ): ShortArray? {
        val total = width.toLong() * height * samplesPerPixel
        if (total <= 0 || total > Int.MAX_VALUE) return null
        val out = ShortArray(total.toInt())

        val stripOffsets = numbers(buf, ifd, TAG_STRIP_OFFSETS, 200_000)
        val stripCounts = numbers(buf, ifd, TAG_STRIP_BYTE_COUNTS, 200_000)
        if (stripOffsets != null && stripCounts != null &&
            stripOffsets.isNotEmpty() && stripOffsets.size == stripCounts.size
        ) {
            val rowsPerStrip = (ifd.int(buf, TAG_ROWS_PER_STRIP) ?: height).coerceAtLeast(1)
            var row = 0
            for (i in stripOffsets.indices) {
                if (row >= height) break
                val rows = min(rowsPerStrip, height - row)
                val offset = stripOffsets[i].toLong()
                val length = stripCounts[i].toLong()
                if (offset < 0 || length <= 0 || offset + length > buf.limit()) return null
                if (compression == COMPRESSION_NONE) {
                    if (!readUncompressedRows(
                            buf = buf, offset = offset, length = length, out = out,
                            imageWidth = width, startRow = row, rows = rows,
                            startCol = 0, validCols = width, rowWidth = width,
                            samplesPerPixel = samplesPerPixel, bits = bits
                        )
                    ) return null
                } else {
                    val bytes = copyBytes(buf, offset.toInt(), length.toInt())
                    val decoded = LosslessJpegDecoder.decode(bytes) ?: return null
                    if (decoded.width != width || decoded.height != rows ||
                        decoded.components != samplesPerPixel
                    ) return null
                    System.arraycopy(
                        decoded.samples, 0, out,
                        row * width * samplesPerPixel,
                        width * rows * samplesPerPixel
                    )
                }
                row += rows
            }
            return if (row >= height) out else null
        }

        val tileOffsets = numbers(buf, ifd, TAG_TILE_OFFSETS, 200_000)
        val tileCounts = numbers(buf, ifd, TAG_TILE_BYTE_COUNTS, 200_000)
        val tileW = ifd.int(buf, TAG_TILE_WIDTH) ?: 0
        val tileH = ifd.int(buf, TAG_TILE_LENGTH) ?: 0
        if (tileOffsets != null && tileCounts != null && tileW > 0 && tileH > 0 &&
            tileOffsets.isNotEmpty() && tileOffsets.size == tileCounts.size
        ) {
            val across = (width + tileW - 1) / tileW
            val down = (height + tileH - 1) / tileH
            if (across * down != tileOffsets.size) return null
            for (ty in 0 until down) {
                for (tx in 0 until across) {
                    val index = ty * across + tx
                    val offset = tileOffsets[index].toLong()
                    val length = tileCounts[index].toLong()
                    if (offset < 0 || length <= 0 || offset + length > buf.limit()) return null
                    val validW = min(tileW, width - tx * tileW)
                    val validH = min(tileH, height - ty * tileH)
                    if (compression == COMPRESSION_NONE) {
                        if (!readUncompressedRows(
                                buf = buf, offset = offset, length = length, out = out,
                                imageWidth = width, startRow = ty * tileH, rows = validH,
                                startCol = tx * tileW, validCols = validW, rowWidth = tileW,
                                samplesPerPixel = samplesPerPixel, bits = bits
                            )
                        ) return null
                    } else {
                        val bytes = copyBytes(buf, offset.toInt(), length.toInt())
                        val decoded = LosslessJpegDecoder.decode(bytes) ?: return null
                        if (decoded.width != tileW || decoded.height != tileH ||
                            decoded.components != samplesPerPixel
                        ) return null
                        for (r in 0 until validH) {
                            System.arraycopy(
                                decoded.samples, r * tileW * samplesPerPixel,
                                out, ((ty * tileH + r) * width + tx * tileW) * samplesPerPixel,
                                validW * samplesPerPixel
                            )
                        }
                    }
                }
            }
            return out
        }
        return null
    }

    /**
     * 读取未压缩的一段样本。
     *
     * @param buf          文件缓冲
     * @param offset       本段（strip / tile）起始偏移
     * @param length       本段字节数
     * @param out          输出样本数组
     * @param imageWidth   整幅图宽（输出行跨度）
     * @param startRow     本段第一行在整图中的行号
     * @param rows         本段行数
     * @param tileColStart 列起点（整图坐标；strip 为 0）
     * @param tileRowWidth 本段每行的像素跨度（strip 为 imageWidth，tile 为 tileW）
     */
    /**
     * 读取未压缩的一段样本。
     *
     * @param offset      本段（strip / tile）起始偏移
     * @param length      本段字节数
     * @param out         输出样本数组（交错排列，索引 = 像素序号 * samplesPerPixel + 通道）
     * @param imageWidth  整幅图宽
     * @param startRow    本段第一行在整图中的行号
     * @param rows        本段行数
     * @param startCol    本段第一列在整图中的列号（strip 为 0）
     * @param validCols   本段有效列数（tile 右边缘可能不足一个 tile 宽）
     * @param rowWidth    本段每行在文件里占的像素跨度（tile 为 tileWidth，strip 为图宽）
     */
    private fun readUncompressedRows(
        buf: ByteBuffer,
        offset: Long,
        length: Long,
        out: ShortArray,
        imageWidth: Int,
        startRow: Int,
        rows: Int,
        startCol: Int,
        validCols: Int,
        rowWidth: Int,
        samplesPerPixel: Int,
        bits: Int
    ): Boolean {
        val bytesPerSample = if (bits == 8) 1 else 2
        val rowBytes = rowWidth.toLong() * samplesPerPixel * bytesPerSample
        if (rowBytes * rows > length) return false
        val start = offset.toInt()
        val end = (offset + length).toInt()
        if (start < 0 || end > buf.limit()) return false
        val sampleCount = validCols * samplesPerPixel
        for (r in 0 until rows) {
            val rowStart = start + (r.toLong() * rowBytes).toInt()
            if (rowStart < start || rowStart + rowBytes > end) return false
            val outBase = ((startRow + r) * imageWidth + startCol) * samplesPerPixel
            if (outBase + sampleCount > out.size) return false
            var src = rowStart
            for (x in 0 until rowWidth) {
                if (x < validCols) {
                    val dst = outBase + x * samplesPerPixel
                    if (bits == 8) {
                        for (c in 0 until samplesPerPixel) {
                            out[dst + c] = (buf.get(src).toInt() and 0xFF).toShort()
                            src++
                        }
                    } else {
                        for (c in 0 until samplesPerPixel) {
                            out[dst + c] = u16(buf, src).toShort()
                            src += 2
                        }
                    }
                } else {
                    src += samplesPerPixel * bytesPerSample
                }
            }
        }
        return true
    }

    // ------------------------------------------------------------------ 电平 / 矩阵

    private fun parseBlackLevel(
        buf: ByteBuffer,
        rawIfd: Ifd,
        samplesPerPixel: Int,
        cfaPattern: IntArray?
    ): FloatArray {
        val values = numbersDeep(buf, rawIfd, TAG_BLACK_LEVEL, 128)
        val black = FloatArray(3)
        if (values == null || values.isEmpty()) return black
        if (values.size == 1) {
            black.fill(values[0].toFloat())
            return black
        }
        if (samplesPerPixel == 3 && values.size == 3) {
            for (c in 0 until 3) black[c] = values[c].toFloat()
            return black
        }
        if (cfaPattern != null && values.size >= 4 && values.size % 4 == 0) {
            // BlackLevelRepeatDim 为 2×2：按 CFA 图案把每个位置映射到对应颜色
            val repeat = numbersDeep(buf, rawIfd, TAG_BLACK_LEVEL_REPEAT_DIM, 4)
                ?.takeIf { it.size >= 2 } ?: doubleArrayOf(2.0, 2.0)
            val cols = repeat[0].toInt().coerceAtLeast(1)
            val rows = repeat[1].toInt().coerceAtLeast(1)
            val sums = FloatArray(3)
            val counts = IntArray(3)
            for (row in 0 until min(rows, values.size / cols)) {
                for (col in 0 until cols) {
                    val idx = row * cols + col
                    if (idx >= values.size) break
                    val color = cfaPattern[(row and 1) * 2 + (col and 1)]
                    sums[color] += values[idx].toFloat()
                    counts[color]++
                }
            }
            for (c in 0 until 3) {
                black[c] = if (counts[c] > 0) sums[c] / counts[c] else values[0].toFloat()
            }
            return black
        }
        black.fill(values[0].toFloat())
        return black
    }

    private fun parseWhiteLevel(
        buf: ByteBuffer,
        rawIfd: Ifd,
        samplesPerPixel: Int,
        bits: Int
    ): FloatArray {
        val values = numbersDeep(buf, rawIfd, TAG_WHITE_LEVEL, 8)
        val fallback = if (bits >= 16) 65535f else ((1 shl bits) - 1).toFloat()
        val white = FloatArray(3) { fallback }
        if (values == null || values.isEmpty()) return white
        if (values.size == 1) {
            white.fill(values[0].toFloat())
        } else if (samplesPerPixel == 3 && values.size == 3) {
            for (c in 0 until 3) white[c] = values[c].toFloat()
        } else {
            white.fill(values[0].toFloat())
        }
        return white
    }

    // ------------------------------------------------------------------ 色彩解算（DNG 规范）

    /**
     * 按 DNG 规范求「原始 RGB（0..1 归一化）→ 线性 sRGB」矩阵（已含白平衡与基线曝光）：
     * 1. ColorMatrix / CameraCalibration / ForwardMatrix 在 CalibrationIlluminant 1、2 间按
     *    相关色温倒数线性混合；
     * 2. 由 AsShotNeutral 迭代求白点 xy（或直接取 AsShotWhiteXY，缺省 D65）；
     * 3. 无 ForwardMatrix 时：CameraToXYZ_D50 = Bradford(白点→D50) · (AB·CC·CM)⁻¹；
     *    有 ForwardMatrix 时：CameraToXYZ_D50 = FM · diag(1/((AB·CC)⁻¹·neutral)) · (AB·CC)⁻¹；
     * 4. 曝光按 BaselineExposure 归一化到白点 Y=1。
     */
    private fun solveCameraMatrix(
        buf: ByteBuffer,
        ifd: Ifd,
        baselineEv: Double
    ): FloatArray? {
        val cm1 = matrix9(buf, ifd, TAG_COLOR_MATRIX1)
        val cm2 = matrix9(buf, ifd, TAG_COLOR_MATRIX2)
        if (cm1 == null && cm2 == null) return null
        val fm1 = matrix9(buf, ifd, TAG_FORWARD_MATRIX1)
        val fm2 = matrix9(buf, ifd, TAG_FORWARD_MATRIX2)
        val cc1 = matrix9(buf, ifd, TAG_CAMERA_CALIBRATION1)
        val cc2 = matrix9(buf, ifd, TAG_CAMERA_CALIBRATION2)

        val k1 = intDeep(buf, ifd, TAG_CALIBRATION_ILLUMINANT1)?.let { illuminantKelvin(it) }
        val k2 = intDeep(buf, ifd, TAG_CALIBRATION_ILLUMINANT2)?.let { illuminantKelvin(it) }
        val dual = cm1 != null && cm2 != null && k1 != null && k2 != null

        val ab = numbersDeep(buf, ifd, TAG_ANALOG_BALANCE, 4)
            ?.takeIf { it.size >= 3 && it[0] > 0 && it[1] > 0 && it[2] > 0 }
            ?.let { doubleArrayOf(it[0], it[1], it[2]) }
            ?: doubleArrayOf(1.0, 1.0, 1.0)
        val asNeutral = numbersDeep(buf, ifd, TAG_AS_SHOT_NEUTRAL, 4)
            ?.takeIf { it.size >= 3 && it[0] > 0 && it[1] > 0 && it[2] > 0 }
            ?.let { doubleArrayOf(it[0], it[1], it[2]) }
        val asWhite = numbersDeep(buf, ifd, TAG_AS_SHOT_WHITE_XY, 4)
            ?.takeIf { it.size >= 2 && it[0] > 0 && it[1] > 0 }
            ?.let { doubleArrayOf(it[0], it[1]) }

        fun weight(t: Double): Double {
            if (!dual) return 1.0
            val kk1 = k1 ?: return 1.0
            val kk2 = k2 ?: return 1.0
            if (abs(kk1 - kk2) < 1.0) return 1.0
            val lo = min(kk1, kk2)
            val hi = max(kk1, kk2)
            val wLo = when {
                t <= lo -> 1.0
                t >= hi -> 0.0
                else -> (1.0 / t - 1.0 / hi) / (1.0 / lo - 1.0 / hi)
            }
            return if (kk1 < kk2) wLo else 1.0 - wLo
        }

        fun pick(a: DoubleArray?, b: DoubleArray?, w: Double): DoubleArray? = when {
            a != null && b != null -> DoubleArray(9) { w * a[it] + (1.0 - w) * b[it] }
            a != null -> a
            else -> b
        }

        fun xyzToCamAt(w: Double): DoubleArray? {
            val cm = pick(cm1, cm2, w) ?: return null
            val cc = pick(cc1, cc2, w) ?: doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
            return matMulD(diagD(ab), matMulD(cc, cm))
        }

        val whiteXy: DoubleArray
        val neutral: DoubleArray
        if (asNeutral != null) {
            neutral = asNeutral
            var xy = D50_XY.copyOf()
            for (iter in 0 until 50) {
                val w = weight(cct(xy))
                val xyzToCam = xyzToCamAt(w) ?: return null
                val toXyz = invert3x3D(xyzToCam) ?: return null
                val next = xyzToXy(matVecD(toXyz, neutral)) ?: return null
                val done = abs(next[0] - xy[0]) + abs(next[1] - xy[1]) < 1e-9
                xy = next
                if (done) break
            }
            whiteXy = xy
        } else {
            whiteXy = asWhite ?: D65_XY.copyOf()
            val w = weight(cct(whiteXy))
            val xyzToCam = xyzToCamAt(w) ?: return null
            neutral = matVecD(xyzToCam, xyToXyz(whiteXy))
        }
        if (neutral.any { !it.isFinite() || it <= 1e-9 }) return null

        val w = weight(cct(whiteXy))
        val fm = pick(fm1, fm2, w)
        val cameraToXyz: DoubleArray
        if (fm != null) {
            val cc = pick(cc1, cc2, w) ?: doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
            val abcc = matMulD(diagD(ab), cc)
            val invAbCc = invert3x3D(abcc) ?: return null
            val reference = matVecD(invAbCc, neutral)
            if (reference.any { abs(it) < 1e-12 }) return null
            val d = doubleArrayOf(1.0 / reference[0], 1.0 / reference[1], 1.0 / reference[2])
            cameraToXyz = matMulD(fm, matMulD(diagD(d), invAbCc))
        } else {
            val xyzToCam = xyzToCamAt(w) ?: return null
            val toXyz = invert3x3D(xyzToCam) ?: return null
            val ca = bradfordD(xyToXyz(whiteXy), xyToXyz(D50_XY)) ?: return null
            cameraToXyz = matMulD(ca, toXyz)
        }

        // 归一化：白平衡后的白点 (1,1,1) 映射到 Y = 2^BaselineExposure
        val y = matVecD(cameraToXyz, neutral)[1]
        if (!y.isFinite() || y <= 1e-9) return null
        val scale = 2.0.pow(baselineEv) / y
        val out = matMulD(XYZ_D50_TO_LINEAR_SRGB_D, cameraToXyz)
        return FloatArray(9) { (out[it] * scale).toFloat() }
    }

    private fun matrix9(buf: ByteBuffer, ifd: Ifd, tag: Int): DoubleArray? =
        numbersDeep(buf, ifd, tag, 16)?.takeIf { it.size == 9 }

    /** EXIF LightSource 代码 → 色温（DNG CalibrationIlluminant 通用） */
    private fun illuminantKelvin(code: Int): Double? = when (code) {
        1, 4, 9 -> 5500.0
        2, 14 -> 4150.0
        3 -> 2850.0
        10 -> 6500.0
        11 -> 7500.0
        12 -> 6430.0
        13 -> 5050.0
        15 -> 3525.0
        16 -> 2925.0
        17 -> 2856.0
        18 -> 4874.0
        19 -> 6774.0
        20 -> 5503.0
        21 -> 6504.0
        22 -> 7504.0
        23 -> 5003.0
        24 -> 3200.0
        else -> null
    }

    /** McCamy 三次近似求相关色温（限制在 1000..50000K） */
    private fun cct(xy: DoubleArray): Double {
        val d = 0.1858 - xy[1]
        if (abs(d) < 1e-9) return 50_000.0
        val n = (xy[0] - 0.3320) / d
        val t = 449.0 * n * n * n + 3525.0 * n * n + 6823.3 * n + 5520.33
        return if (!t.isFinite()) 50_000.0 else t.coerceIn(1_000.0, 50_000.0)
    }

    private fun xyToXyz(xy: DoubleArray): DoubleArray {
        val y = max(xy[1], 1e-6)
        return doubleArrayOf(xy[0] / y, 1.0, (1.0 - xy[0] - xy[1]) / y)
    }

    private fun xyzToXy(v: DoubleArray): DoubleArray? {
        val s = v[0] + v[1] + v[2]
        if (!s.isFinite() || s <= 1e-12) return null
        return doubleArrayOf(v[0] / s, v[1] / s)
    }

    private fun bradfordD(srcXyz: DoubleArray, dstXyz: DoubleArray): DoubleArray? {
        val src = matVecD(BRADFORD, srcXyz)
        val dst = matVecD(BRADFORD, dstXyz)
        if (src.any { abs(it) < 1e-12 }) return null
        val g = doubleArrayOf(dst[0] / src[0], dst[1] / src[1], dst[2] / src[2])
        val invBradford = invert3x3D(BRADFORD) ?: return null
        return matMulD(invBradford, matMulD(diagD(g), BRADFORD))
    }

    private fun diagD(v: DoubleArray): DoubleArray = doubleArrayOf(
        v[0], 0.0, 0.0,
        0.0, v[1], 0.0,
        0.0, 0.0, v[2]
    )

    private fun matMulD(a: DoubleArray, b: DoubleArray): DoubleArray {
        val out = DoubleArray(9)
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                out[r * 3 + c] =
                    a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
            }
        }
        return out
    }

    private fun matVecD(m: DoubleArray, v: DoubleArray): DoubleArray = doubleArrayOf(
        m[0] * v[0] + m[1] * v[1] + m[2] * v[2],
        m[3] * v[0] + m[4] * v[1] + m[5] * v[2],
        m[6] * v[0] + m[7] * v[1] + m[8] * v[2]
    )

    private fun invert3x3D(m: DoubleArray): DoubleArray? {
        val a = m[0]; val b = m[1]; val c = m[2]
        val d = m[3]; val e = m[4]; val f = m[5]
        val g = m[6]; val h = m[7]; val i = m[8]
        val c00 = e * i - f * h
        val c01 = -(d * i - f * g)
        val c02 = d * h - e * g
        val det = a * c00 + b * c01 + c * c02
        val norm = maxOf(abs(a), abs(b), abs(c), abs(d), abs(e), abs(f), abs(g), abs(h), abs(i))
        if (!det.isFinite() || abs(det) <= 1e-12 * norm * norm * norm) return null
        val inv = 1.0 / det
        return doubleArrayOf(
            c00 * inv, (c * h - b * i) * inv, (b * f - c * e) * inv,
            c01 * inv, (a * i - c * g) * inv, (c * d - a * f) * inv,
            c02 * inv, (b * g - a * h) * inv, (a * e - b * d) * inv
        )
    }

    // ------------------------------------------------------------------ TIFF IFD

    private class Entry(val tag: Int, val type: Int, val count: Int, val valuePos: Int)

    private class Ifd(val entries: Map<Int, Entry>, val parent: Ifd? = null) {
        fun entry(tag: Int): Entry? = entries[tag]

        /** 自身没有该标签时沿 SubIFD → 父 IFD（IFD0）继承 DNG 公共标签 */
        fun entryDeep(tag: Int): Entry? {
            var cur: Ifd? = this
            while (cur != null) {
                cur.entries[tag]?.let { return it }
                cur = cur.parent
            }
            return null
        }

        fun int(buf: ByteBuffer, tag: Int): Int? =
            entries[tag]?.let { numberAt(buf, it, 0) }?.toInt()
    }

    private fun detectOrder(buffer: ByteBuffer): ByteOrder? {
        if (buffer.limit() < 8) return null
        val b0 = buffer.get(0)
        val b1 = buffer.get(1)
        return when {
            b0 == 'I'.code.toByte() && b1 == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
            b0 == 'M'.code.toByte() && b1 == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
            else -> null
        }
    }

    private fun readIfds(buf: ByteBuffer): List<Ifd>? {
        if (buf.limit() < 8) return null
        val magic = u16(buf, 2)
        if (magic != 42) return null
        var offset = u32(buf, 4)
        val visited = HashSet<Long>()
        val top = ArrayList<Ifd>()
        while (offset > 0 && top.size < 16) {
            val parsed = readIfdAt(buf, offset, null, visited) ?: break
            top.add(parsed.first)
            offset = parsed.second
        }
        if (top.isEmpty()) return null

        // 展开所有 SubIFD（DNG 主图常位于 SubIFD，如 LinearRaw；DNG 公共标签在 IFD0）
        val result = ArrayList<Ifd>(top)
        for (ifd in top) {
            val subs = readSubIfdOffsets(buf, ifd) ?: continue
            for (subOffset in subs) {
                if (result.size >= 64) break
                val parsed = readIfdAt(buf, subOffset, ifd, visited) ?: continue
                result.add(parsed.first)
            }
        }
        return result
    }

    private fun readSubIfdOffsets(buf: ByteBuffer, ifd: Ifd): LongArray? {
        val e = ifd.entry(TAG_SUB_IFDS) ?: return null
        if (e.count <= 0 || e.count > 32) return null
        val out = LongArray(e.count)
        for (i in 0 until e.count) {
            out[i] = when (e.type) {
                3 -> u16(buf, e.valuePos + i * 2).toLong()
                4, 13 -> u32(buf, e.valuePos + i * 4)
                else -> return null
            }
        }
        return out
    }

    private fun readIfdAt(
        buf: ByteBuffer,
        offset: Long,
        parent: Ifd?,
        visited: MutableSet<Long>
    ): Pair<Ifd, Long>? {
        if (offset <= 0 || offset > Int.MAX_VALUE || offset + 2 > buf.limit()) return null
        if (!visited.add(offset)) return null
        val start = offset.toInt()
        val count = u16(buf, start)
        if (count <= 0 || count > 4096) return null
        val entries = HashMap<Int, Entry>()
        for (i in 0 until count) {
            val p = start + 2 + i * 12
            if (p + 12 > buf.limit()) break
            val tag = u16(buf, p)
            val type = u16(buf, p + 2)
            val n = u32(buf, p + 4)
            val size = typeSize(type)
            if (size == 0 || n <= 0 || n > 100_000_000L) continue
            val total = n * size
            if (total > buf.limit()) continue
            val valuePos = if (total <= 4) p + 8 else u32(buf, p + 8).toInt()
            if (valuePos < 0 || valuePos + total > buf.limit()) continue
            entries[tag] = Entry(tag, type, n.toInt(), valuePos)
        }
        val nextPos = start + 2 + count * 12
        val next = if (nextPos + 4 <= buf.limit()) u32(buf, nextPos) else 0
        return Ifd(entries, parent) to next
    }

    private fun typeSize(type: Int): Int = when (type) {
        1, 2, 6, 7 -> 1
        3, 8 -> 2
        4, 9, 11, 13 -> 4
        5, 10, 12 -> 8
        else -> 0
    }

    private fun numbers(buf: ByteBuffer, ifd: Ifd, tag: Int, max: Int): DoubleArray? =
        numbersFrom(buf, ifd.entry(tag), max)

    /** 沿 SubIFD → 父 IFD 继承链查找并读取数值型标签 */
    private fun numbersDeep(buf: ByteBuffer, ifd: Ifd, tag: Int, max: Int): DoubleArray? =
        numbersFrom(buf, ifd.entryDeep(tag), max)

    private fun numbersFrom(buf: ByteBuffer, e: Entry?, max: Int): DoubleArray? {
        if (e == null || e.count <= 0 || e.count > max) return null
        val out = DoubleArray(e.count)
        for (i in 0 until e.count) out[i] = numberAt(buf, e, i) ?: return null
        return out
    }

    private fun bytes(buf: ByteBuffer, ifd: Ifd, tag: Int): ByteArray? {
        val e = ifd.entry(tag) ?: return null
        if (e.count <= 0 || e.count > 1024) return null
        val out = ByteArray(e.count)
        for (i in 0 until e.count) out[i] = buf.get(e.valuePos + i)
        return out
    }

    private fun bytesDeep(buf: ByteBuffer, ifd: Ifd, tag: Int): ByteArray? {
        val e = ifd.entryDeep(tag) ?: return null
        if (e.count <= 0 || e.count > 1024) return null
        val out = ByteArray(e.count)
        for (i in 0 until e.count) out[i] = buf.get(e.valuePos + i)
        return out
    }

    private fun intDeep(buf: ByteBuffer, ifd: Ifd, tag: Int): Int? =
        ifd.entryDeep(tag)?.let { numberAt(buf, it, 0) }?.toInt()

    private fun numberAt(buf: ByteBuffer, e: Entry, index: Int): Double? {
        if (index < 0 || index >= e.count) return null
        val p = e.valuePos
        return when (e.type) {
            1 -> (buf.get(p + index).toInt() and 0xFF).toDouble()
            3 -> u16(buf, p + index * 2).toDouble()
            4 -> u32(buf, p + index * 4).toDouble()
            6 -> buf.get(p + index).toDouble()
            8 -> buf.getShort(p + index * 2).toDouble()
            9 -> buf.getInt(p + index * 4).toDouble()
            5 -> {
                val num = u32(buf, p + index * 8).toDouble()
                val den = u32(buf, p + index * 8 + 4).toDouble()
                if (den == 0.0) null else num / den
            }
            10 -> {
                val num = buf.getInt(p + index * 8).toDouble()
                val den = buf.getInt(p + index * 8 + 4).toDouble()
                if (den == 0.0) null else num / den
            }
            11 -> buf.getFloat(p + index * 4).toDouble()
            12 -> buf.getDouble(p + index * 8)
            else -> null
        }
    }

    private fun u16(buf: ByteBuffer, pos: Int): Int = buf.getShort(pos).toInt() and 0xFFFF

    private fun u32(buf: ByteBuffer, pos: Int): Long = buf.getInt(pos).toLong() and 0xFFFFFFFFL

    private fun copyBytes(buf: ByteBuffer, offset: Int, length: Int): ByteArray {
        val out = ByteArray(length)
        val dup = buf.duplicate()
        dup.position(offset)
        dup.get(out, 0, length)
        return out
    }
}
