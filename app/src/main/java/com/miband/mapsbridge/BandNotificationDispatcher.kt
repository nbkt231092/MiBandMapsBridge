package com.miband.mapsbridge

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BandNotificationDispatcher {

    private const val CHANNEL_ID = "miband_nav_alerts"
    private const val NOTIFICATION_ID = 9001

    private val logLines = ArrayDeque<String>()
    private val listeners = mutableSetOf<() -> Unit>()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Chỉ đường Mi Band 9 Active",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Đẩy thông báo rẽ từ Google Maps sang Mi Fitness"
                // Tắt âm thanh trên điện thoại để đỡ ồn (vẫn giữ IMPORTANCE_HIGH để Mi Fitness đẩy lên vòng đeo)
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun sendToBand(context: Context, title: String, body: String) {
        ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Hủy thông báo cũ trước khi gửi mới để Mi Fitness luôn coi là sự kiện mới và rung đồng hồ
        manager.cancel(NOTIFICATION_ID)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_arrow)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setOnlyAlertOnce(false)
            .setOngoing(false)
            .setAutoCancel(true)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
        addLog("ĐẨY LÊN BAND: [$title] ${body.replace("\n", " | ")}")
    }

    fun clearBandNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
    }

    @Synchronized
    fun addLog(message: String) {
        val ts = timeFmt.format(Date())
        logLines.addFirst("[$ts] $message")
        while (logLines.size > 40) {
            logLines.removeLast()
        }
        listeners.forEach { it.invoke() }
    }

    @Synchronized
    fun getLogsText(): String {
        if (logLines.isEmpty()) return "Đang chờ chỉ đường từ Google Maps..."
        return logLines.joinToString("\n")
    }

    @Synchronized
    fun clearLogs() {
        logLines.clear()
        listeners.forEach { it.invoke() }
    }

    @Synchronized
    fun registerLogListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    @Synchronized
    fun unregisterLogListener(listener: () -> Unit) {
        listeners.remove(listener)
    }
}
