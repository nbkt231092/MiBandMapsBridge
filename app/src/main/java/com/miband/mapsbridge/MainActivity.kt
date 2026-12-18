package com.miband.mapsbridge

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: BridgePrefs
    private lateinit var tvListenerStatus: TextView
    private lateinit var tvLog: TextView
    private lateinit var btnPostNotifPerm: MaterialButton

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        Toast.makeText(
            this,
            if (granted) "Đã cấp quyền gửi thông báo" else "Chưa cấp quyền gửi thông báo",
            Toast.LENGTH_SHORT
        ).show()
        refreshPermissionStatus()
    }

    private val requestLocationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        Toast.makeText(
            this,
            if (granted) "Đã cấp quyền vị trí! (Nên chọn 'Luôn cho phép' trong cài đặt nếu khóa màn hình)" else "Chưa cấp quyền vị trí",
            Toast.LENGTH_LONG
        ).show()
        refreshPermissionStatus()
    }

    private val logListener: () -> Unit = {
        runOnUiThread {
            tvLog.text = BandNotificationDispatcher.getLogsText()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = BridgePrefs(this)
        BandNotificationDispatcher.ensureChannel(this)

        tvListenerStatus = findViewById(R.id.tvListenerStatus)
        tvLog = findViewById(R.id.tvLog)
        btnPostNotifPerm = findViewById(R.id.btnPostNotifPerm)

        findViewById<MaterialButton>(R.id.btnNotificationAccess).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        btnPostNotifPerm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                Toast.makeText(this, "Android dưới 13 không cần xin quyền này", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<MaterialButton>(R.id.btnLocationPerm).setOnClickListener {
            requestLocationPermission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        findViewById<MaterialButton>(R.id.btnBatteryOpt).setOnClickListener {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } else {
                Toast.makeText(this, "Đã tắt tối ưu pin cho ứng dụng này", Toast.LENGTH_SHORT).show()
            }
        }

        val swEnabled = findViewById<SwitchMaterial>(R.id.swEnabled)
        val swUseArrows = findViewById<SwitchMaterial>(R.id.swUseArrows)
        val swStripAccents = findViewById<SwitchMaterial>(R.id.swStripAccents)
        val swPeriodicLocation = findViewById<SwitchMaterial>(R.id.swPeriodicLocation)
        val cb500m = findViewById<CheckBox>(R.id.cb500m)
        val cb200m = findViewById<CheckBox>(R.id.cb200m)
        val cb50m = findViewById<CheckBox>(R.id.cb50m)

        swEnabled.isChecked = prefs.isEnabled
        swUseArrows.isChecked = prefs.useArrows
        swStripAccents.isChecked = prefs.stripAccents
        swPeriodicLocation.isChecked = prefs.periodicLocationEnabled
        cb500m.isChecked = prefs.alert500m
        cb200m.isChecked = prefs.alert200m
        cb50m.isChecked = prefs.alert50m

        swEnabled.setOnCheckedChangeListener { _, isChecked -> prefs.isEnabled = isChecked }
        swUseArrows.setOnCheckedChangeListener { _, isChecked -> prefs.useArrows = isChecked }
        swStripAccents.setOnCheckedChangeListener { _, isChecked -> prefs.stripAccents = isChecked }
        swPeriodicLocation.setOnCheckedChangeListener { _, isChecked -> prefs.periodicLocationEnabled = isChecked }
        cb500m.setOnCheckedChangeListener { _, isChecked -> prefs.alert500m = isChecked }
        cb200m.setOnCheckedChangeListener { _, isChecked -> prefs.alert200m = isChecked }
        cb50m.setOnCheckedChangeListener { _, isChecked -> prefs.alert50m = isChecked }

        findViewById<MaterialButton>(R.id.btnTestBand).setOnClickListener {
            val sample = NavInstruction(
                directionTag = if (prefs.useArrows) "←" else "[RE TRAI]",
                distanceText = "150 m",
                distanceMeters = 150,
                instruction = "Rẽ trái vào đường Nguyễn Trãi",
                nextInstruction = if (prefs.useArrows) "→ Sau đó rẽ phải vào đường Láng" else "[RE PHAI] Sau do re phai vao duong Lang",
                etaText = "12 phút · 4,2 km"
            )
            val (title, body) = NavigationParser.formatForBand(sample, prefs.stripAccents)
            BandNotificationDispatcher.sendToBand(this, title, body)
            Toast.makeText(this, "Đã gửi thử! Hãy kiểm tra Mi Band 9 Active", Toast.LENGTH_SHORT).show()
        }

        findViewById<MaterialButton>(R.id.btnClearLog).setOnClickListener {
            BandNotificationDispatcher.clearLogs()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        tvLog.text = BandNotificationDispatcher.getLogsText()
        BandNotificationDispatcher.registerLogListener(logListener)
    }

    override fun onPause() {
        super.onPause()
        BandNotificationDispatcher.unregisterLogListener(logListener)
    }

    private fun refreshPermissionStatus() {
        val listenerEnabled = isNotificationListenerEnabled()
        val postGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val locationGranted = LocationHelper.hasLocationPermission(this)

        tvListenerStatus.text = buildString {
            append("• Đọc thông báo Google Maps: ")
            append(if (listenerEnabled) "ĐÃ BẬT ✓" else "CHƯA BẬT ✗")
            append("\n• Gửi thông báo sang Mi Fitness: ")
            append(if (postGranted) "ĐÃ CẤP ✓" else "CHƯA CẤP ✗")
            append("\n• Quyền vị trí (gửi mỗi 10 phút): ")
            append(if (locationGranted) "ĐÃ CẤP ✓" else "CHƯA CẤP ✗")
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
    }
}
