package com.example.lutdemo.core.segment

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.nnapi.NnApiDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * 端侧语义分割：内置 MediaPipe selfie_segmenter（TFLite，244KB）跑人物 / 背景掩码。
 *
 * - 全程在本机推理，NNAPI delegate 优先（有 NPU/DSP 时自动加速），失败回退 CPU 多线程；
 * - 不上传任何图片，不需要联网，不需要 API Key；
 * - 输入 / 输出 shape 与 dtype 运行时读取，模型升级后无需改代码。
 */
class TfliteSegmenter(context: Context) {

    private var nnApi: NnApiDelegate? = null
    private val interpreter: Interpreter? = runCatching {
        val options = Interpreter.Options().apply {
            setNumThreads(4)
            runCatching {
                NnApiDelegate().also { delegate ->
                    addDelegate(delegate)
                    nnApi = delegate
                }
            }
        }
        Interpreter(loadModel(context), options)
    }.getOrNull()

    val available: Boolean get() = interpreter != null
    val backend: String get() = if (nnApi != null) "TFLite · NNAPI" else "TFLite · CPU"

    /** 返回长度为 size*size 的人物权重（0..1），失败返回 null 由启发式接管 */
    fun personMask(bitmap: Bitmap, size: Int = SegmentStore.MASK_SIZE): FloatArray? {
        val engine = interpreter ?: return null
        return runCatching {
            val inShape = engine.getInputTensor(0).shape()
            val inH = inShape.getOrNull(1) ?: size
            val inW = inShape.getOrNull(2) ?: size
            val channelsIn = inShape.getOrNull(3) ?: 3
            if (channelsIn < 3) return null
            val scaled = Bitmap.createScaledBitmap(bitmap, inW, inH, true)
            val pixels = IntArray(inW * inH)
            scaled.getPixels(pixels, 0, inW, 0, 0, inW, inH)
            if (scaled !== bitmap) scaled.recycle()

            val input = ByteBuffer.allocateDirect(1 * inH * inW * channelsIn * 4)
                .order(ByteOrder.nativeOrder())
            for (c in pixels) {
                input.putFloat(((c shr 16) and 0xFF) / 255f)
                input.putFloat(((c shr 8) and 0xFF) / 255f)
                input.putFloat((c and 0xFF) / 255f)
                for (extra in 3 until channelsIn) input.putFloat(0f)
            }
            input.rewind()

            val outTensor = engine.getOutputTensor(0)
            val outShape = outTensor.shape()
            val outH = outShape.getOrNull(1) ?: inH
            val outW = outShape.getOrNull(2) ?: inW
            val outChannels = outShape.getOrNull(3) ?: 1
            val outBytes = product(outShape) * bytesOf(outTensor.dataType())
            val output = ByteBuffer.allocateDirect(outBytes).order(ByteOrder.nativeOrder())
            engine.run(input, output)
            output.rewind()

            // 多通道时取「人物」通道（MediaPipe selfie: [background, person]）
            val personChannel = if (outChannels >= 2) 1 else 0
            val raw = FloatArray(outW * outH)
            for (i in 0 until outW * outH) {
                val base = (i * outChannels + personChannel) * bytesOf(outTensor.dataType())
                raw[i] = readAt(output, base, outTensor.dataType())
            }
            // 输出尺寸与统一掩码尺寸不同时做最近邻缩放
            if (outW == size && outH == size) raw else resize(raw, outW, outH, size)
        }.getOrNull()
    }

    fun close() {
        interpreter?.close()
        nnApi?.close()
    }

    private fun loadModel(context: Context): ByteBuffer =
        context.assets.openFd(MODEL).use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use { channel ->
                channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            }
        }

    private fun product(shape: IntArray): Int = shape.fold(1) { a, b -> a * b.coerceAtLeast(1) }

    /** 用名字判断，避免不同 TFLite 版本的 DataType 枚举差异 */
    private fun bytesOf(type: DataType): Int = when (type.name) {
        "FLOAT16" -> 2
        "UINT8", "INT8" -> 1
        "INT32", "INT64" -> 4
        else -> 4 // FLOAT32 及其它
    }

    private fun readAt(buffer: ByteBuffer, offset: Int, type: DataType): Float = when (type.name) {
        "FLOAT16" -> halfToFloat(buffer.getShort(offset))
        "UINT8" -> (buffer.get(offset).toInt() and 0xFF) / 255f
        "INT8" -> ((buffer.get(offset).toInt() and 0xFF) - 128) / 128f
        "INT32" -> buffer.getInt(offset).toFloat()
        else -> buffer.getFloat(offset).coerceIn(0f, 1f)
    }

    /** IEEE 754 half → float，纯位运算，不依赖高版本 JDK API */
    private fun halfToFloat(bits: Short): Float {
        val h = bits.toInt() and 0xFFFF
        val sign = if (h and 0x8000 != 0) -1f else 1f
        val exp = (h shr 10) and 0x1F
        val mant = h and 0x3FF
        val value = when (exp) {
            0 -> mant * 5.9604645e-8f // 2^-24
            31 -> if (mant == 0) Float.POSITIVE_INFINITY else Float.NaN
            else -> {
                val e = exp - 15
                (1f + mant / 1024f) * (1 shl kotlin.math.abs(e)).let {
                    if (e >= 0) it.toFloat() else 1f / it.toFloat()
                }
            }
        }
        return if (value.isNaN()) 0f else (sign * value).coerceIn(0f, 1f)
    }

    private fun resize(src: FloatArray, w: Int, h: Int, size: Int): FloatArray {
        val out = FloatArray(size * size)
        for (y in 0 until size) {
            val sy = (y.toLong() * h / size).toInt().coerceIn(0, h - 1)
            for (x in 0 until size) {
                val sx = (x.toLong() * w / size).toInt().coerceIn(0, w - 1)
                out[y * size + x] = src[sy * w + sx]
            }
        }
        return out
    }

    companion object { const val MODEL = "selfie_segmenter.tflite" }
}
