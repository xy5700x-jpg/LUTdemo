package com.example.lutdemo.core.gpu

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.EditParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * 可选 GPU 预览路径：OpenGL ES 2.0 离屏 FBO + 片元着色器完成基础调色。
 *
 * 只在「参数仅含基础全局项」且设备支持 ES2 时启用；任何一步失败都返回 null，
 * 由 [com.example.lutdemo.core.ImageProcessManager] 回退到原有 CPU 浮点管线，
 * 因此画质与近无损链路不会因 GPU 路径而改变。
 *
 * 覆盖范围：曝光 / 亮度 / 对比 / 饱和 / 色温；LUT、曲线、混色、分级、
 * 局部蒙版、空间效果等仍走 CPU 高精管线（需要 3D LUT / 逐像素分支，GPU 化会牺牲精度）。
 */
object GpuColorProcessor {

    private const val VERTEX = """
        attribute vec2 aPos;
        varying vec2 vUv;
        void main() { vUv = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }
    """

    private const val FRAGMENT = """
        precision mediump float;
        varying vec2 vUv;
        uniform sampler2D uTex;
        uniform float uExposure, uBrightness, uContrast, uSaturation, uTemperature;
        void main() {
            vec4 c = texture2D(uTex, vUv);
            vec3 rgb = c.rgb * pow(2.0, uExposure) + uBrightness;
            rgb = (rgb - 0.5) * uContrast + 0.5;
            float lum = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            rgb = lum + (rgb - lum) * uSaturation;
            rgb.r += uTemperature * 0.08;
            rgb.b -= uTemperature * 0.08;
            gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), c.a);
        }
    """

    /** 是否只有 GPU 支持的基础全局项（其余一律走 CPU 高精管线） */
    fun isBasic(params: EditParams): Boolean {
        val a = params.adjustments
        return params.lutPath == null &&
            params.toneCurve.isIdentity &&
            params.hsl.isNeutral && params.colorGrading.isNeutral &&
            params.detail.isNeutral && params.film.isNeutral &&
            params.localMasks.isEmpty() && params.healSpots.isEmpty() &&
            params.geometry.isIdentity &&
            params.watermark.mode == com.example.lutdemo.core.watermark.WatermarkMode.NONE &&
            params.watermark.imagePath == null && !params.frame.enabled &&
            params.overlay.isNeutral && params.lens.isNeutral &&
            a.highlights == 0f && a.shadows == 0f && a.whites == 0f && a.blacks == 0f &&
            a.tint == 0f && a.vibrance == 0f && a.vignette == 0f && a.grain == 0f
    }

    /** 返回处理后的新位图；不支持 / 失败时返回 null 由调用方回退 */
    fun process(source: Bitmap, a: Adjustments): Bitmap? {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return null
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val attribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, count, 0) || count[0] == 0) {
            EGL14.eglTerminate(display); return null
        }
        val surface = EGL14.eglCreatePbufferSurface(
            display, configs[0],
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0
        )
        val context = EGL14.eglCreateContext(
            display, configs[0], EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
        )
        if (surface == EGL14.EGL_NO_SURFACE || context == EGL14.EGL_NO_CONTEXT) {
            EGL14.eglTerminate(display); return null
        }
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
            EGL14.eglTerminate(display); return null
        }
        try {
            return render(source, a)
        } catch (t: Throwable) {
            return null
        } finally {
            EGL14.eglMakeCurrent(
                display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT
            )
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
    }

    private fun render(source: Bitmap, a: Adjustments): Bitmap? {
        val w = source.width
        val h = source.height
        val maxSize = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxSize, 0)
        if (w > maxSize[0] || h > maxSize[0]) return null

        val program = createProgram() ?: return null
        val textures = IntArray(2)
        GLES20.glGenTextures(2, textures, 0)
        val fbo = IntArray(1)
        GLES20.glGenFramebuffers(1, fbo, 0)
        try {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, source, 0)

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[1])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D, textures[1], 0
            )
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) return null

            GLES20.glViewport(0, 0, w, h)
            GLES20.glUseProgram(program)
            val pos = GLES20.glGetAttribLocation(program, "aPos")
            val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
            val buffer = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder())
                .asFloatBuffer().apply { put(quad); position(0) } as FloatBuffer
            GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 0, buffer)
            GLES20.glEnableVertexAttribArray(pos)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0)
            setUniform(program, "uExposure", a.exposure / 50f)
            setUniform(program, "uBrightness", a.brightness / 200f)
            setUniform(program, "uContrast", 1f + a.contrast / 100f)
            setUniform(program, "uSaturation", 1f + a.saturation / 100f)
            setUniform(program, "uTemperature", a.temperature / 100f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            if (GLES20.glGetError() != GLES20.GL_NO_ERROR) return null

            val pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            val ints = IntArray(w * h)
            pixels.rewind()
            for (y in 0 until h) {
                val srcRow = (h - 1 - y) * w * 4
                for (x in 0 until w) {
                    val i = srcRow + x * 4
                    val r = pixels.get(i).toInt() and 0xFF
                    val g = pixels.get(i + 1).toInt() and 0xFF
                    val b = pixels.get(i + 2).toInt() and 0xFF
                    val alpha = pixels.get(i + 3).toInt() and 0xFF
                    ints[y * w + x] = (alpha shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return Bitmap.createBitmap(ints, w, h, Bitmap.Config.ARGB_8888)
        } finally {
            GLES20.glDeleteFramebuffers(1, fbo, 0)
            GLES20.glDeleteTextures(2, textures, 0)
            GLES20.glDeleteProgram(program)
        }
    }

    private fun setUniform(program: Int, name: String, value: Float) =
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, name), value)

    private fun createProgram(): Int? {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX) ?: return null
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT) ?: return null
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return if (status[0] == GLES20.GL_TRUE) program else null
    }

    private fun compile(type: Int, source: String): Int? {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        return if (status[0] == GLES20.GL_TRUE) shader else {
            GLES20.glDeleteShader(shader); null
        }
    }
}
