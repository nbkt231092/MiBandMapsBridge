package com.miband.mapsbridge

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MapsNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        private const val MIN_ALERT_COOLDOWN_MS = 3000L
    }

    private lateinit var prefs: BridgePrefs

    private var lastTurnKey: String? = null
    private var lastThresholdTriggered: Int = Int.MAX_VALUE
    private var lastAlertTimeMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        prefs = BridgePrefs(applicationContext)
        BandNotificationDispatcher.ensureChannel(applicationContext)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        BandNotificationDispatcher.addLog("Service đã kết nối, sẵn sàng đọc Google Maps.")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName != GOOGLE_MAPS_PACKAGE) return
        if (!prefs.isEnabled) return

        // Chỉ xử lý thông báo dẫn đường (thường là ongoing hoặc có thông tin hướng rẽ)
        val notification = sbn.notification ?: return
        val nav = NavigationParser.parse(applicationContext, notification, prefs.useArrows) ?: return

        val now = System.currentTimeMillis()
        val isNewTurn = nav.turnKey != lastTurnKey

        var shouldNotify = false
        var reason = ""

        if (isNewTurn) {
            shouldNotify = true
            reason = "Ngã rẽ mới"
            lastTurnKey = nav.turnKey
            lastThresholdTriggered = Int.MAX_VALUE
        } else if (nav.distanceMeters != null) {
            // Kiểm tra xem đã đi qua mốc khoảng cách nào chưa (ví dụ 500m -> 200m -> 50m)
            val thresholds = prefs.getThresholds()
            val hitThreshold = thresholds.firstOrNull { threshold ->
                nav.distanceMeters <= threshold && threshold < lastThresholdTriggered
            }
            if (hitThreshold != null && (now - lastAlertTimeMs) >= MIN_ALERT_COOLDOWN_MS) {
                shouldNotify = true
                reason = "Mốc <= ${hitThreshold}m"
                lastThresholdTriggered = hitThreshold
            }
        }

        if (shouldNotify) {
            lastAlertTimeMs = now
            val (title, body) = NavigationParser.formatForBand(nav, prefs.stripAccents)
            BandNotificationDispatcher.addLog("Maps ($reason): ${nav.distanceText} | ${nav.instruction}")
            BandNotificationDispatcher.sendToBand(applicationContext, title, body)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName == GOOGLE_MAPS_PACKAGE) {
            lastTurnKey = null
            lastThresholdTriggered = Int.MAX_VALUE
            BandNotificationDispatcher.clearBandNotification(applicationContext)
            BandNotificationDispatcher.addLog("Google Maps đã dừng dẫn đường.")
        }
    }
}
