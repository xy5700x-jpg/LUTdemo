package com.example.lutdemo.core.raw

import android.graphics.Bitmap

/**
 * LibRaw 的 JNI 桥接（原生实现见 `app/src/main/cpp/native_raw.cpp`）。
 *
 * 索尼 ARW 的压缩格式非常多样：未压缩、ARW2（12bit 有损压缩）、ARQ（A7S3 / A1 /
 * A7M4 起的无损压缩）以及各家厂商的私有压缩，只有 LibRaw 这类成熟的开源实现
 * 才能全部正确解出。这里把解码工作交给 LibRaw，拿到的是**传感器全分辨率**的
 * 去马赛克结果，而不是机身内嵌的 1616×1080 预览。
 *
 * 除 DNG 外，佳能 CR2 / CR3、尼康 NEF、富士 RAF、奥林巴斯 ORF 等也会先尝试
 * LibRaw 原生解码；LibRaw 打不开或解码失败时才回退到内嵌 JPEG 预览。
 */
object NativeRaw {

    /** native 库是否加载成功（宿主 JVM 单测环境没有 .so，自动降级为不启用） */
    private val loaded: Boolean by lazy {
        runCatching { System.loadLibrary("lutraw") }.isSuccess
    }

    private external fun nativeVersion(): String
    private external fun nativeOpen(path: String, halfSize: Boolean): Long
    private external fun nativePrepare(handle: Long): Int
    private external fun nativeInfo(handle: Long): IntArray?
    private external fun nativeRenderToBitmap(handle: Long, bitmap: Bitmap): Int
    private external fun nativeWhiteBalance(handle: Long): FloatArray?
    private external fun nativeClose(handle: Long)

    fun isAvailable(): Boolean = loaded

    fun version(): String? =
        if (loaded) runCatching { nativeVersion() }.getOrNull() else null

    /** 原生解码结果 */
    data class Decoded(
        val bitmap: Bitmap,
        val width: Int,
        val height: Int,
        /** 传感器有效画幅（旋转前） */
        val rawWidth: Int,
        val rawHeight: Int,
        /** 是否按半尺寸解码（预览加速 / 全尺寸内存不足时的兜底） */
        val halfSize: Boolean,
        /** 相机白平衡增益 cam_mul[4]（R / G / B / G2），用于换算机内白平衡色温 */
        val camMul: FloatArray? = null
    )

    /**
     * 原生解码一个 RAW 文件。
     *
     * @param path     临时文件路径（由 [RawLoader] 复制出来）
     * @param halfSize true 时半尺寸解码（预览用）；false 时按传感器全分辨率解码
     * @return 解码失败 / 内存不足 / native 库不可用时返回 null
     */
    @Synchronized
    fun decode(path: String, halfSize: Boolean): Decoded? {
        if (!loaded) return null
        val handle = try {
            nativeOpen(path, halfSize)
        } catch (t: Throwable) {
            return null
        }
        if (handle == 0L) return null
        try {
            val ret = try {
                nativePrepare(handle)
            } catch (t: Throwable) {
                return null
            }
            if (ret != 0) return null

            val info = nativeInfo(handle) ?: return null
            if (info.size < 7) return null
            val width = info[0]
            val height = info[1]
            if (width <= 0 || height <= 0) return null

            val bitmap = try {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            } catch (oom: OutOfMemoryError) {
                return null
            }
            val rendered = try {
                nativeRenderToBitmap(handle, bitmap)
            } catch (t: Throwable) {
                -1
            }
            if (rendered != 0) {
                bitmap.recycle()
                return null
            }
            val camMul = try {
                nativeWhiteBalance(handle)
            } catch (t: Throwable) {
                null
            }
            return Decoded(
                bitmap = bitmap,
                width = width,
                height = height,
                rawWidth = if (info[3] > 0) info[3] else width,
                rawHeight = if (info[4] > 0) info[4] else height,
                halfSize = halfSize,
                camMul = camMul
            )
        } finally {
            runCatching { nativeClose(handle) }
        }
    }
}
