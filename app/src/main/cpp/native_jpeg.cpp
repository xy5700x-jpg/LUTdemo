// libjpeg-turbo 的 JNI 封装：把 Android Bitmap（ARGB_8888）直接编码成 JPEG 文件。
//
// 与系统 Bitmap.compress 的区别：可以指定 4:4:4 色度采样（系统固定 4:2:0），
// 红色 / 彩色边缘不会被降采样糊掉，质量 100 时画质明显更好。

#include <jni.h>
#include <android/bitmap.h>
#include <cstdio>
#include <csetjmp>
#include <cstring>
#include <cstdlib>

extern "C" {
#include "jpeglib.h"
}

namespace {

struct ErrorManager {
    jpeg_error_mgr pub;
    jmp_buf setjmp_buffer;
    char message[JMSG_LENGTH_MAX];
};

void onError(j_common_ptr cinfo) {
    auto *err = reinterpret_cast<ErrorManager *>(cinfo->err);
    (*cinfo->err->format_message)(cinfo, err->message);
    longjmp(err->setjmp_buffer, 1);
}

}  // namespace

extern "C" {

/**
 * 编码 Bitmap 到 outPath。
 *
 * @param quality      1..100
 * @param subsample444 true 时 4:4:4（不降采样色度），false 时 4:2:0
 * @return 0 成功；负数为错误码
 */
JNIEXPORT jint JNICALL
Java_com_example_lutdemo_core_export_NativeJpeg_nativeEncode(
        JNIEnv *env, jobject, jobject bitmap, jint quality, jboolean subsample444, jstring outPath) {
    if (bitmap == nullptr || outPath == nullptr) return -1;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return -2;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return -3;
    const int width = static_cast<int>(info.width);
    const int height = static_cast<int>(info.height);
    if (width <= 0 || height <= 0) return -4;

    void *pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return -5;
    if (pixels == nullptr) {
        AndroidBitmap_unlockPixels(env, bitmap);
        return -6;
    }

    const char *path = env->GetStringUTFChars(outPath, nullptr);
    if (path == nullptr) {
        AndroidBitmap_unlockPixels(env, bitmap);
        return -7;
    }

    FILE *fp = nullptr;
    jpeg_compress_struct cinfo;
    ErrorManager jerr;
    // 行缓冲：RGBA -> RGB
    unsigned char *rowBuffer = nullptr;
    JSAMPROW rowPointer = nullptr;
    int result = 0;

    std::memset(&cinfo, 0, sizeof(cinfo));
    cinfo.err = jpeg_std_error(&jerr.pub);
    jerr.pub.error_exit = onError;
    if (setjmp(jerr.setjmp_buffer)) {
        // libjpeg 报错跳回这里
        result = -8;
        jpeg_destroy_compress(&cinfo);
        if (fp != nullptr) fclose(fp);
        if (rowBuffer != nullptr) free(rowBuffer);
        env->ReleaseStringUTFChars(outPath, path);
        AndroidBitmap_unlockPixels(env, bitmap);
        return result;
    }

    fp = fopen(path, "wb");
    if (fp == nullptr) {
        env->ReleaseStringUTFChars(outPath, path);
        AndroidBitmap_unlockPixels(env, bitmap);
        return -9;
    }
    jpeg_create_compress(&cinfo);
    jpeg_stdio_dest(&cinfo, fp);

    cinfo.image_width = static_cast<JDIMENSION>(width);
    cinfo.image_height = static_cast<JDIMENSION>(height);
    cinfo.input_components = 3;
    cinfo.in_color_space = JCS_RGB;
    jpeg_set_defaults(&cinfo);
    jpeg_set_colorspace(&cinfo, JCS_YCbCr);
    int q = static_cast<int>(quality);
    if (q < 1) q = 1;
    if (q > 100) q = 100;
    jpeg_set_quality(&cinfo, q, TRUE);

    // 采样因子：必须在 jpeg_start_compress 之前设置
    if (subsample444) {
        for (int c = 0; c < cinfo.num_components; c++) {
            cinfo.comp_info[c].h_samp_factor = 1;
            cinfo.comp_info[c].v_samp_factor = 1;
        }
    }
    cinfo.dct_method = JDCT_ISLOW;
    cinfo.optimize_coding = TRUE;

    rowBuffer = static_cast<unsigned char *>(malloc(static_cast<size_t>(width) * 3));
    if (rowBuffer == nullptr) {
        jpeg_destroy_compress(&cinfo);
        fclose(fp);
        env->ReleaseStringUTFChars(outPath, path);
        AndroidBitmap_unlockPixels(env, bitmap);
        return -10;
    }
    rowPointer = rowBuffer;

    jpeg_start_compress(&cinfo, TRUE);
    for (int y = 0; y < height; y++) {
        const uint8_t *src = static_cast<const uint8_t *>(pixels) + y * info.stride;
        unsigned char *dst = rowBuffer;
        for (int x = 0; x < width; x++) {
            // AndroidBitmap 的 ANDROID_BITMAP_FORMAT_RGBA_8888 实际对应 Skia kN32
            // （小端内存字节序 B,G,R,A，等价于 Java 的 0xAARRGGBB 整数），
            // 与 native_raw.cpp 写入位图时的打包方式一致；这里取 R,G,B 需反序读。
            dst[0] = src[2];
            dst[1] = src[1];
            dst[2] = src[0];
            src += 4;
            dst += 3;
        }
        jpeg_write_scanlines(&cinfo, &rowPointer, 1);
    }
    jpeg_finish_compress(&cinfo);
    jpeg_destroy_compress(&cinfo);
    fclose(fp);
    free(rowBuffer);
    env->ReleaseStringUTFChars(outPath, path);
    AndroidBitmap_unlockPixels(env, bitmap);
    return 0;
}

}  // extern "C"
