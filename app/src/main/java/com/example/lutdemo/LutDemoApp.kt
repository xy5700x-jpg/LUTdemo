package com.example.lutdemo

import android.app.Application
import android.content.Context
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Application 入口：安装一个未捕获异常监听，把崩溃堆栈写到本地。
 *
 * 目的：设备上闪退时系统弹窗看不到堆栈，写到文件后下次启动可以弹窗展示，
 * 方便远程定位问题（也方便用户直接复制给开发者）。
 */
class LutDemoApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            CrashReporter.record(this, thread, error)
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
            }
        }
    }
}

/** 崩溃记录的读写 */
object CrashReporter {

    private const val FILE_NAME = "crash_last.txt"

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    /** 记录一次崩溃（只保留最后一次，避免占空间） */
    fun record(context: Context, thread: Thread, error: Throwable) {
        runCatching {
            val stack = StringWriter().also { writer ->
                PrintWriter(writer).use { error.printStackTrace(it) }
            }.toString()
            val text = buildString {
                appendLine("时间: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
                appendLine("线程: " + thread.name)
                appendLine("机型: android " + android.os.Build.VERSION.SDK_INT + " / " + android.os.Build.MODEL)
                appendLine(stack)
            }
            file(context).writeText(text)
        }
    }

    /** 读取上次崩溃日志；没有则返回 null */
    fun last(context: Context): String? = runCatching {
        file(context).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    /** 用户看过之后清掉 */
    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
