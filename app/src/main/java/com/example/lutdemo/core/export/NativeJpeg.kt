package com.example.lutdemo.core.export

import android.graphics.Bitmap

/**
 * libjpeg-turbo（NDK 静态编译，jar 内置）的 JNI 封装：
 * 用 4:4:4 色度（不降采样）+ 可选质量编码 JPEG，比 Android `Bitmap.compress` 的
 * 固定 4:2:0 保留更多边缘 / 红色细节；不可用时调用方自动回退系统编码。
 */
object NativeJpeg {

    private val loaded: Boolean = runCatching { System.loadLibrary("lutraw") }.isSuccess

    private external fun nativeEncode(
        bitmap: Bitmap,
        quality: Int,
        subsample444: Boolean,
        outPath: String
    ): Int

    fun isAvailable(): Boolean = loaded

    /** 编码成功返回 true */
    fun encode(bitmap: Bitmap, quality: Int, subsample444: Boolean, outPath: String): Boolean {
        if (!loaded) return false
        return runCatching {
            nativeEncode(bitmap, quality.coerceIn(1, 100), subsample444, outPath) == 0
        }.getOrDefault(false)
    }
}
