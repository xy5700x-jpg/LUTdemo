package com.example.lutdemo.core.segment

import android.content.Context
import android.graphics.Bitmap
import com.example.lutdemo.core.params.SegmentClass
import java.io.File

/**
 * 一键智能蒙版的端侧入口：把照片变成一张灰度权重 PNG，再交给范围蒙版管线。
 *
 * 人物优先用 TFLite 模型（NNAPI），其余类别 / 模型不可用时走纯 Kotlin 启发式分割；
 * 两者都完全离线，产物只是权重文件，不改动原图像素。
 */
object OnDeviceSegmenter {

    data class Outcome(
        val path: String,
        val confidence: Float,
        val method: String,
        val target: SegmentClass,
        val size: Int = SegmentStore.MASK_SIZE
    ) {
        val valid: Boolean get() = path.isNotBlank() && confidence > 0.01f
    }

    fun generate(
        context: Context,
        bitmap: Bitmap,
        target: SegmentClass,
        tflite: TfliteSegmenter? = null
    ): Outcome {
        val size = SegmentStore.MASK_SIZE
        val small = Bitmap.createScaledBitmap(bitmap, size, size, true)
        val pixels = IntArray(size * size)
        small.getPixels(pixels, 0, size, 0, 0, size, size)
        if (small !== bitmap) small.recycle()

        var method = "heuristic"
        var confidence: Float
        val weights: FloatArray = if (target == SegmentClass.PERSON) {
            val model = tflite?.personMask(bitmap, size)
            if (model != null) {
                method = tflite?.backend ?: "TFLite"
                model
            } else {
                val r = HeuristicSegmenter.segment(pixels, size, size, target)
                confidence = r.confidence
                method = "heuristic"
                r.weights
            }
        } else {
            val r = HeuristicSegmenter.segment(pixels, size, size, target)
            confidence = r.confidence
            r.weights
        }
        if (target != SegmentClass.PERSON || method == "heuristic") {
            confidence = weights.fold(0f) { a, b -> a + b } / (size * size)
        } else {
            confidence = weights.fold(0f) { a, b -> a + b } / (size * size)
        }

        val name = "seg_${target.name.lowercase()}_${System.currentTimeMillis()}.png"
        val path = SegmentStore.save(File(context.filesDir, "segment"), name, weights, size, size)
        return Outcome(path, confidence.coerceIn(0f, 1f), method, target, size)
    }

    /** 背景类别复用人物掩码取反，避免给同一张图生成两份文件 */
    fun invert(path: String, context: Context): String {
        val mask = SegmentStore.load(path) ?: return path
        val inv = FloatArray(mask.weights.size) { i -> 1f - mask.weights[i] }
        return SegmentStore.save(
            File(context.filesDir, "segment"),
            "seg_background_${System.currentTimeMillis()}.png",
            inv, mask.width, mask.height
        )
    }
}
