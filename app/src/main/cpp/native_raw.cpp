// LibRaw 的 Android JNI 桥接层。
//
// 只做三件事：打开 RAW、调用 LibRaw 的完整解马赛克 / 色彩处理流程、把 8bit RGB
// 直接写进 Android Bitmap（避免再经过一次 Java 堆拷贝）。所有索尼 ARW（未压缩 /
// ARW2 12bit 有损压缩 / ARQ 无损压缩）、DNG、CR2/CR3、NEF、ORF、RW2、RAF、PEF、SRW
// 等格式的容器解析与解码都交给 LibRaw，保证与 dcraw / Lightroom 同一套算法。

#include <jni.h>
#include <android/bitmap.h>

#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <new>

#include "libraw/libraw.h"

namespace {

struct Session {
    LibRaw *raw = nullptr;
    libraw_processed_image_t *image = nullptr;
    int rawWidth = 0;
    int rawHeight = 0;
    int flip = 0;
    int colors = 0;
    // 相机白平衡增益（cam_mul[4]），用于给界面换算「机内白平衡 ≈ xxxxK」
    float camMul[4] = {0, 0, 0, 0};
    bool hasCamMul = false;
};

inline Session *sessionOf(jlong handle) {
    return reinterpret_cast<Session *>(static_cast<intptr_t>(handle));
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_lutdemo_core_raw_NativeRaw_nativeVersion(JNIEnv *env, jobject) {
    return env->NewStringUTF(LIBRAW_VERSION_STR);
}

/**
 * 打开 RAW 文件并配置解码参数。
 *
 * @param halfSize 非 0 时按半尺寸解码（预览用，速度约为全尺寸的 1/4，内存 1/4）
 * @return 会话句柄；失败返回 0
 */
JNIEXPORT jlong JNICALL
Java_com_example_lutdemo_core_raw_NativeRaw_nativeOpen(
        JNIEnv *env, jobject, jstring path, jboolean halfSize) {
    if (path == nullptr) return 0;
    const char *cpath = env->GetStringUTFChars(path, nullptr);
    if (cpath == nullptr) return 0;

    Session *s = new (std::nothrow) Session();
    LibRaw *raw = new (std::nothrow) LibRaw();
    if (s == nullptr || raw == nullptr) {
        delete s;
        delete raw;
        env->ReleaseStringUTFChars(path, cpath);
        return 0;
    }
    s->raw = raw;

    int ret;
    try {
        ret = raw->open_file(cpath);
    } catch (...) {
        ret = -1;
    }
    env->ReleaseStringUTFChars(path, cpath);
    if (ret != LIBRAW_SUCCESS) {
        delete raw;
        delete s;
        return 0;
    }

    // 与相机直出一致的色彩链路：相机白平衡 + sRGB + 16bit 输出（写位图时再做抖动降位，
    // 避免 16bit 精度在 8bit 量化处直接截断出色带）；方向交给 LibRaw 自动翻正
    raw->imgdata.params.use_camera_wb = 1;
    raw->imgdata.params.output_color = 1;   // sRGB
    raw->imgdata.params.output_bps = 16;
    raw->imgdata.params.user_flip = -1;     // 按 sizes.flip 自动旋正
    raw->imgdata.params.user_qual = 3;      // AHD 去马赛克
    raw->imgdata.params.half_size = halfSize ? 1 : 0;

    return static_cast<jlong>(reinterpret_cast<intptr_t>(s));
}

/**
 * 执行 unpack（解码原始像素）+ dcraw_process（去马赛克 / 白平衡 / 色彩矩阵 / gamma）
 * + dcraw_make_mem_image。完成后立即释放 LibRaw 内部缓冲，只保留最终 RGB 图像，
 * 降低随后分配 Bitmap 时的峰值内存。
 *
 * @return 0 成功；否则为 LibRaw 错误码（负值）
 */
JNIEXPORT jint JNICALL
Java_com_example_lutdemo_core_raw_NativeRaw_nativePrepare(JNIEnv *, jobject, jlong handle) {
    Session *s = sessionOf(handle);
    if (s == nullptr || s->raw == nullptr) return -1;
    if (s->image != nullptr) return 0;

    try {
        int ret = s->raw->unpack();
        if (ret != LIBRAW_SUCCESS) return ret <= 0 ? ret : -ret;

        ret = s->raw->dcraw_process();
        if (ret != LIBRAW_SUCCESS) return ret <= 0 ? ret : -ret;

        int err = 0;
        libraw_processed_image_t *img = s->raw->dcraw_make_mem_image(&err);
        if (img == nullptr) return err != 0 ? err : -2;

        s->image = img;
        s->rawWidth = static_cast<int>(s->raw->imgdata.sizes.width);
        s->rawHeight = static_cast<int>(s->raw->imgdata.sizes.height);
        s->flip = static_cast<int>(s->raw->imgdata.sizes.flip);
        s->colors = static_cast<int>(s->raw->imgdata.idata.colors);
        // 记录相机白平衡增益（正常情况在 identify 阶段已经填好，这里兜底再取一次）
        if (s->raw->imgdata.color.cam_mul[0] > 0.f && s->raw->imgdata.color.cam_mul[1] > 0.f &&
            s->raw->imgdata.color.cam_mul[2] > 0.f) {
            for (int i = 0; i < 4; i++) s->camMul[i] = s->raw->imgdata.color.cam_mul[i];
            s->hasCamMul = true;
        }
    } catch (const std::bad_alloc &) {
        return -3;
    } catch (...) {
        return -4;
    }

    // 及时释放 raw_image / 中间缓冲
    try {
        s->raw->recycle();
    } catch (...) {
        // 忽略
    }
    delete s->raw;
    s->raw = nullptr;
    return 0;
}

/**
 * 读取已生成图像的尺寸信息：
 * [0]=宽 [1]=高 [2]=位深 [3]=传感器画幅宽（旋转前） [4]=传感器画幅高 [5]=flip [6]=颜色数
 */
JNIEXPORT jintArray JNICALL
Java_com_example_lutdemo_core_raw_NativeRaw_nativeInfo(JNIEnv *env, jobject, jlong handle) {
    Session *s = sessionOf(handle);
    if (s == nullptr || s->image == nullptr) return nullptr;
    jint values[7];
    values[0] = static_cast<jint>(s->image->width);
    values[1] = static_cast<jint>(s->image->height);
    values[2] = static_cast<jint>(s->image->bits);
    values[3] = static_cast<jint>(s->rawWidth);
    values[4] = static_cast<jint>(s->rawHeight);
    values[5] = static_cast<jint>(s->flip);
    values[6] = static_cast<jint>(s->colors);

    jintArray out = env->NewIntArray(7);
    if (out == nullptr) return nullptr;
    env->SetIntArrayRegion(out, 0, 7, values);
    return out;
}

/** 8x8 Bayer 有序抖动矩阵（16bit → 8bit 时打散量化台阶，避免渐变色带） */
static const int BAYER8[64] = {
    0, 32, 8, 40, 2, 34, 10, 42,
    48, 16, 56, 24, 50, 18, 58, 26,
    12, 44, 4, 36, 14, 46, 6, 38,
    60, 28, 52, 20, 62, 30, 54, 22,
    3, 35, 11, 43, 1, 33, 9, 41,
    51, 19, 59, 27, 49, 17, 57, 25,
    15, 47, 7, 39, 13, 45, 5, 37,
    63, 31, 55, 23, 61, 29, 53, 21
};

/**
 * 把 LibRaw 的 RGB 写入 ARGB_8888 Bitmap（调用方保证尺寸一致）。
 *
 * LibRaw 按 16bit 输出（[0..65535]）；这里支持 8bit 与 16bit 两种输入，
 * 16bit 转 8bit 时叠加 8×8 Bayer 抖动。
 *
 * @return 0 成功；否则为负的错误码
 */
JNIEXPORT jint JNICALL
Java_com_example_lutdemo_core_raw_NativeRaw_nativeRenderToBitmap(
        JNIEnv *env, jobject, jlong handle, jobject bitmap) {
    Session *s = sessionOf(handle);
    if (s == nullptr || s->image == nullptr || bitmap == nullptr) return -1;
    if (s->image->type != LIBRAW_IMAGE_BITMAP || s->image->colors != 3) {
        return -2;
    }
    const int bits = static_cast<int>(s->image->bits);
    if (bits != 8 && bits != 16) return -2;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return -3;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return -4;
    if (static_cast<int>(info.width) != static_cast<int>(s->image->width) ||
        static_cast<int>(info.height) != static_cast<int>(s->image->height)) {
        return -5;
    }

    void *pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return -6;
    }
    if (pixels == nullptr) {
        AndroidBitmap_unlockPixels(env, bitmap);
        return -7;
    }

    const int width = static_cast<int>(s->image->width);
    const int height = static_cast<int>(s->image->height);
    if (bits == 8) {
        const uint8_t *src = s->image->data;
        for (int y = 0; y < height; y++) {
            uint32_t *row = reinterpret_cast<uint32_t *>(
                    static_cast<uint8_t *>(pixels) + y * info.stride);
            for (int x = 0; x < width; x++) {
                const uint32_t r = src[0];
                const uint32_t g = src[1];
                const uint32_t b = src[2];
                row[x] = 0xFF000000u | (r << 16) | (g << 8) | b;
                src += 3;
            }
        }
    } else {
        const uint16_t *src = reinterpret_cast<const uint16_t *>(s->image->data);
        for (int y = 0; y < height; y++) {
            uint32_t *row = reinterpret_cast<uint32_t *>(
                    static_cast<uint8_t *>(pixels) + y * info.stride);
            const int by = (y & 7) << 3;
            for (int x = 0; x < width; x++) {
                const int dither = BAYER8[by | (x & 7)] - 32;  // -32..31
                uint32_t out[3];
                for (int c = 0; c < 3; c++) {
                    // v/65535*255 + dither/64 (以 8bit LSB 为单位)，按 16bit 整数算：
                    // (v*255 + dither*257/64) / 65535 ≈ (v*255 + dither*4 + 32767) / 65535
                    long v = static_cast<long>(src[c]) * 255L + static_cast<long>(dither) * 4L + 32767L;
                    long q = v / 65535L;
                    if (q < 0) q = 0;
                    if (q > 255) q = 255;
                    out[c] = static_cast<uint32_t>(q);
                }
                row[x] = 0xFF000000u | (out[0] << 16) | (out[1] << 8) | out[2];
                src += 3;
            }
        }
    }

    AndroidBitmap_unlockPixels(env, bitmap);
    return 0;
}

/**
 * 相机白平衡增益 cam_mul[4]（R / G / B / G2），换算 Kelvin 在 Kotlin 层做。
 * 没有记录时返回 null。
 */
JNIEXPORT jfloatArray JNICALL
Java_com_example_lutdemo_core_raw_NativeRaw_nativeWhiteBalance(JNIEnv *env, jobject, jlong handle) {
    Session *s = sessionOf(handle);
    if (s == nullptr || !s->hasCamMul) return nullptr;
    jfloatArray out = env->NewFloatArray(4);
    if (out == nullptr) return nullptr;
    env->SetFloatArrayRegion(out, 0, 4, s->camMul);
    return out;
}

JNIEXPORT void JNICALL
Java_com_example_lutdemo_core_raw_NativeRaw_nativeClose(JNIEnv *, jobject, jlong handle) {
    Session *s = sessionOf(handle);
    if (s == nullptr) return;
    if (s->image != nullptr) {
        LibRaw::dcraw_clear_mem(s->image);
        s->image = nullptr;
    }
    if (s->raw != nullptr) {
        delete s->raw;
        s->raw = nullptr;
    }
    delete s;
}

}  // extern "C"
