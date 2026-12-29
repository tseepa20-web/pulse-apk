package ru.pulse.smartreminders

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.provider.Settings
import android.webkit.JavascriptInterface
import org.json.JSONArray
import org.json.JSONObject

class PulseBridge(private val activity: MainActivity) {

    @JavascriptInterface
    fun isNative(): Boolean = true

    @JavascriptInterface
    fun syncTasks(json: String) {
        try {
            val arr = JSONArray(json)
            val list = mutableListOf<AlarmData>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val data = AlarmData.fromJson(obj)
                if (data.id.isNotEmpty()) list.add(data)
            }
            AlarmScheduler.syncAll(activity.applicationContext, list)
        } catch (_: Throwable) {
        }
    }

    @JavascriptInterface
    fun setVibeEnabled(enabled: Boolean) {
        AlarmStorage.setVibeEnabled(activity.applicationContext, enabled)
    }

    @JavascriptInterface
    fun testAlarm(taskJson: String) {
        try {
            val obj = JSONObject(taskJson)
            val alarm = AlarmData.fromJson(obj, isTest = true)
            val serviceIntent = Intent(activity.applicationContext, AlarmService::class.java).apply {
                action = AlarmService.ACTION_START
            }
            alarm.putExtras(serviceIntent)
            activity.applicationContext.startForegroundService(serviceIntent)
        } catch (_: Throwable) {
        }
    }

    @JavascriptInterface
    fun consumePendingEvents(): String {
        return AlarmStorage.consumeEventsJson(activity.applicationContext)
    }

    @JavascriptInterface
    fun vibrate(patternJson: String) {
        if (!AlarmStorage.isVibeEnabled(activity.applicationContext)) return
        val vib = AlarmService.obtainVibrator(activity.applicationContext) ?: return
        try {
            val arr = JSONArray(patternJson)
            if (arr.length() == 0) return
            val pattern = LongArray(arr.length() + 1)
            pattern[0] = 0L
            for (i in 0 until arr.length()) {
                pattern[i + 1] = arr.optLong(i, 100L).coerceAtLeast(10L)
            }
            vib.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Throwable) {
        }
    }

    @JavascriptInterface
    fun stopVibration() {
        try {
            AlarmService.obtainVibrator(activity.applicationContext)?.cancel()
        } catch (_: Throwable) {
        }
    }

    @JavascriptInterface
    fun getPermissionsStatus(): String {
        val ctx = activity.applicationContext
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.areNotificationsEnabled()
        }

        val exactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }

        val overlay = Settings.canDrawOverlays(ctx)

        val fullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }

        val batteryUnrestricted = try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(ctx.packageName)
        } catch (_: Throwable) {
            false
        }

        return JSONObject().apply {
            put("notifications", notifications)
            put("exactAlarm", exactAlarm)
            put("overlay", overlay)
            put("fullScreen", fullScreen)
            put("battery", batteryUnrestricted)
            put("sdk", Build.VERSION.SDK_INT)
        }.toString()
    }

    @JavascriptInterface
    fun requestNotificationPermission() {
        activity.runOnUiThread {
            activity.requestPostNotificationsPermission()
        }
    }

    @JavascriptInterface
    fun openExactAlarmSettings() {
        activity.runOnUiThread {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${activity.packageName}")
                    }
                    activity.startActivity(intent)
                }
            } catch (_: Throwable) {
                openAppSettingsInternal()
            }
        }
    }

    @JavascriptInterface
    fun openOverlaySettings() {
        activity.runOnUiThread {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = Uri.parse("package:${activity.packageName}")
                }
                activity.startActivity(intent)
            } catch (_: Throwable) {
                openAppSettingsInternal()
            }
        }
    }

    @JavascriptInterface
    fun openFullScreenIntentSettings() {
        activity.runOnUiThread {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:${activity.packageName}")
                    }
                    activity.startActivity(intent)
                } else {
                    openAppSettingsInternal()
                }
            } catch (_: Throwable) {
                openAppSettingsInternal()
            }
        }
    }

    @JavascriptInterface
    fun openBatterySettings() {
        activity.runOnUiThread {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${activity.packageName}")
                }
                activity.startActivity(intent)
            } catch (_: Throwable) {
                try {
                    activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                } catch (_: Throwable) {
                    openAppSettingsInternal()
                }
            }
        }
    }

    @JavascriptInterface
    fun openAppSettings() {
        activity.runOnUiThread { openAppSettingsInternal() }
    }

    private fun openAppSettingsInternal() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            activity.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    @JavascriptInterface
    fun shareJson(filename: String, content: String) {
        activity.runOnUiThread {
            try {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, filename)
                    putExtra(Intent.EXTRA_TEXT, content)
                }
                activity.startActivity(Intent.createChooser(sendIntent, "Сохранить резервную копию"))
            } catch (_: Throwable) {
            }
        }
    }
}
