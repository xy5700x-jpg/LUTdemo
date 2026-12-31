package com.example.lutdemo.core.export

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.lutdemo.MainActivity
import com.example.lutdemo.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 批量导出前台服务：让批量 / AI 批量 / 规则自动化脱离页面继续运行。
 *
 * 通知栏显示 `x/y`、当前张、导出文件数与失败数，并提供「取消」动作；
 * 进度源是 [BatchRunner.progress]，页面状态栏与通知栏读同一份数据，不会打架。
 */
class ExportService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastDone = -1
    private var lastMessage: String? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        scope.launch {
            BatchRunner.progress.collect { p ->
                if (p.done != lastDone || p.running != isShowing) {
                    lastDone = p.done
                    isShowing = p.running
                    startForeground(NOTIFICATION_ID, buildNotification(p))
                }
                if (p.message != null && p.message != lastMessage) {
                    lastMessage = p.message
                    startForeground(NOTIFICATION_ID, buildNotification(p, done = true))
                    BatchRunner.consumeMessage()
                    stopForeground(STOP_FOREGROUND_DETACH)
                    stopSelf()
                }
            }
        }
    }

    private var isShowing = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                BatchRunner.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_START -> {
                val request = BatchRunner.takePending()
                if (request != null) {
                    startForeground(NOTIFICATION_ID, buildNotification(BatchRunner.progress.value))
                    BatchRunner.start(this, request)
                } else stopSelf()
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    private fun buildNotification(p: BatchProgress, done: Boolean = false) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (done) "批量任务完成" else if (p.kind == BatchKind.AI) "AI 批量修图中" else "批量导出中")
            .setContentText(
                if (done) p.message.orEmpty()
                else "${p.done}/${p.total} · ${p.current} · 导出 ${p.exported}" +
                    if (p.failed > 0) " · 失败 ${p.failed}" else ""
            )
            .setProgress(p.total.coerceAtLeast(1), p.done.coerceAtMost(p.total), false)
            .setOngoing(!done)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .apply {
                if (!done) {
                    addAction(
                        R.drawable.ic_launcher_foreground, "取消",
                        PendingIntent.getService(
                            this@ExportService, 1,
                            Intent(this@ExportService, ExportService::class.java).setAction(ACTION_CANCEL),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        )
                    )
                }
            }
            .build()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW
            ).apply { description = "批量导出 / AI 批量修图进度" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "lutdemo_export"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.example.lutdemo.EXPORT_START"
        const val ACTION_CANCEL = "com.example.lutdemo.EXPORT_CANCEL"

        /** 提交任务并拉起前台服务（进程内传 request，避免 Parcelable 复杂度） */
        fun start(context: Context, request: BatchRequest) {
            BatchRunner.enqueue(request)
            val intent = Intent(context, ExportService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
