package com.miband.mapsbridge

import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MapsNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        private const val MIN_ALERT_COOLDOWN_MS = 3000L
        private const val PERIODIC_LOCATION_INTERVAL_MS = 10 * 60 * 1000L // 10 phút
    }

    private lateinit var prefs: BridgePrefs
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isNavigating: Boolean = false
    private var lastNav: NavInstruction? = null
    private var lastTurnKey: String? = null
    private var lastThresholdTriggered: Int = Int.MAX_VALUE
    private var lastAlertTimeMs: Long = 0L

    private val periodicLocationRunnable = object : Runnable {
        override fun run() {
            if (!isNavigating) return

            if (prefs.isEnabled && prefs.periodicLocationEnabled) {
                sendPeriodicLocationUpdate()
            }

            // Lên lịch cho lần tiếp theo sau 10 phút
            mainHandler.postDelayed(this, PERIODIC_LOCATION_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = BridgePrefs(applicationContext)
        BandNotificationDispatcher.ensureChannel(applicationContext)
    }

    override fun onDestroy() {
        stopPeriodicLocationTimer()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        BandNotificationDispatcher.addLog("Service đã kết nối, sẵn sàng đọc Google Maps.")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName != GOOGLE_MAPS_PACKAGE) return
        if (!prefs.isEnabled) return

        val notification = sbn.notification ?: return
        val nav = NavigationParser.parse(applicationContext, notification, prefs.useArrows) ?: return

        lastNav = nav
        if (!isNavigating) {
            isNavigating = true
            startPeriodicLocationTimer()
        }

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
            isNavigating = false
            lastNav = null
            lastTurnKey = null
            lastThresholdTriggered = Int.MAX_VALUE
            stopPeriodicLocationTimer()
            BandNotificationDispatcher.clearBandNotification(applicationContext)
            BandNotificationDispatcher.addLog("Google Maps đã dừng dẫn đường.")
        }
    }

    private fun startPeriodicLocationTimer() {
        mainHandler.removeCallbacks(periodicLocationRunnable)
        mainHandler.postDelayed(periodicLocationRunnable, PERIODIC_LOCATION_INTERVAL_MS)
        if (prefs.periodicLocationEnabled) {
            BandNotificationDispatcher.addLog("Bắt đầu hẹn giờ gửi vị trí + chỉ dẫn mỗi 10 phút.")
        }
    }

    private fun stopPeriodicLocationTimer() {
        mainHandler.removeCallbacks(periodicLocationRunnable)
    }

    private fun sendPeriodicLocationUpdate() {
        val currentNav = lastNav
        LocationHelper.fetchCurrentAddressAsync(applicationContext) { address ->
            if (!isNavigating) return@fetchCurrentAddressAsync

            val rawTitle = if (prefs.useArrows) "◎ Vị trí hiện tại" else "[VI TRI HIEN TAI]"
            val rawBody = buildString {
                append("Đang ở: ")
                append(address)
                if (currentNav != null) {
                    append("\nTiếp: ")
                    if (currentNav.directionTag.isNotEmpty()) {
                        append(currentNav.directionTag).append(" ")
                    }
                    if (currentNav.distanceText.isNotEmpty()) {
                        append(currentNav.distanceText).append(" · ")
                    }
                    append(currentNav.instruction)
                    if (currentNav.etaText.isNotEmpty()) {
                        append("\n").append(currentNav.etaText)
                    }
                }
            }.trim()

            val title = if (prefs.stripAccents) NavigationParser.removeVietnameseAccents(rawTitle) else rawTitle
            val body = if (prefs.stripAccents) NavigationParser.removeVietnameseAccents(rawBody) else rawBody

            BandNotificationDispatcher.addLog("Định kỳ 10 phút: $address")
            BandNotificationDispatcher.sendToBand(applicationContext, title, body)
        }
    }
}
