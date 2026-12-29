package ru.pulse.smartreminders

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var autoStopRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarmEffects()
            activeAlarm = null
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val alarm = intent?.let { AlarmData.fromIntent(it) } ?: run {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        // Must call startForeground immediately on Android 8+
        ensureChannel()
        val notifId = notificationIdFor(alarm.id)
        val notification = buildAlarmNotification(alarm)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(notifId, notification)
        }

        // Stop previous alarm playback if another one triggers
        stopAlarmEffects()
        activeAlarm = alarm

        // Mark non-test alarm as triggered so we don't accidentally reschedule it on reboot
        if (!alarm.isTest) {
            val stored = AlarmStorage.findAlarm(this, alarm.id)
            if (stored != null && !stored.notified) {
                AlarmStorage.upsertAlarm(this, stored.copy(notified = true))
            }
        }

        acquireWakeLock()
        startSound(alarm.sound)
        startVibration(alarm.vibe)
        launchAlarmActivity(alarm)

        // Failsafe auto-stop after 5 minutes so battery isn't drained indefinitely
        autoStopRunnable = Runnable {
            stopAlarmEffects()
            activeAlarm = null
            stopForegroundCompat()
            stopSelf()
        }.also {
            handler.postDelayed(it, 5 * 60 * 1000L)
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopAlarmEffects()
        activeAlarm = null
        super.onDestroy()
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.alarm_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.alarm_channel_desc)
            setSound(null, null) // MediaPlayer plays the selected USAGE_ALARM sound
            enableVibration(false) // Managed explicitly by AlarmService pattern player
            enableLights(true)
            lightColor = Color.RED
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildAlarmNotification(alarm: AlarmData): Notification {
        val fsIntent = Intent(this, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("pulse://ring/${alarm.id}")
        }
        alarm.putExtras(fsIntent)

        val fullScreenPi = PendingIntent.getActivity(
            this,
            (alarm.id + "_fs").hashCode() and 0x7FFFFFFF,
            fsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(this, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_SNOOZE
            data = Uri.parse("pulse://snooze/${alarm.id}")
            putExtra(AlarmActionReceiver.EXTRA_SNOOZE_MINS, alarm.snooze)
        }
        alarm.putExtras(snoozeIntent)

        val snoozePi = PendingIntent.getBroadcast(
            this,
            (alarm.id + "_snooze").hashCode() and 0x7FFFFFFF,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_DISMISS
            data = Uri.parse("pulse://dismiss/${alarm.id}")
        }
        alarm.putExtras(dismissIntent)

        val dismissPi = PendingIntent.getBroadcast(
            this,
            (alarm.id + "_dismiss").hashCode() and 0x7FFFFFFF,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val icon = Icon.createWithResource(this, R.drawable.ic_stat_pulse)
        val snoozeAction = Notification.Action.Builder(icon, "+${alarm.snooze} мин", snoozePi).build()
        val dismissAction = Notification.Action.Builder(icon, "Отключить", dismissPi).build()

        val subtitle = buildString {
            if (alarm.categoryIcon.isNotBlank()) append(alarm.categoryIcon).append(" ")
            append(alarm.categoryName)
            if (alarm.time.isNotBlank()) append(" • ").append(alarm.time)
        }

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setColor(Color.parseColor("#FF2E2E"))
            .setContentTitle(alarm.title)
            .setContentText(subtitle)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(snoozeAction)
            .addAction(dismissAction)
            .build()
    }

    private fun launchAlarmActivity(alarm: AlarmData) {
        try {
            val intent = Intent(this, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                data = Uri.parse("pulse://ring/${alarm.id}")
            }
            alarm.putExtras(intent)
            startActivity(intent)
        } catch (_: Throwable) {
            // Heads-up notification with fullScreenIntent remains active as fallback
        }
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pulse:alarm_wakelock").apply {
                setReferenceCounted(false)
                acquire(5 * 60 * 1000L)
            }
        } catch (_: Throwable) {
        }
    }

    private fun soundResId(sound: String): Int {
        return when (sound) {
            "pulse" -> R.raw.pulse
            "soft" -> R.raw.soft
            "siren" -> R.raw.siren
            "crystal" -> R.raw.crystal
            else -> R.raw.bell
        }
    }

    private fun startSound(sound: String) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        try {
            val afd = resources.openRawResourceFd(soundResId(sound)) ?: throw IllegalStateException("No raw fd")
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                isLooping = true
                setVolume(1.0f, 1.0f)
                prepare()
                start()
            }
            mediaPlayer = mp
            return
        } catch (_: Throwable) {
        }

        // Fallback to system default alarm ringtone
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(this@AlarmService, uri)
                isLooping = true
                setVolume(1.0f, 1.0f)
                prepare()
                start()
            }
            mediaPlayer = mp
        } catch (_: Throwable) {
        }
    }

    private fun startVibration(vibeId: String) {
        if (!AlarmStorage.isVibeEnabled(this) || vibeId == "none") return
        val basePattern = vibePatternFor(vibeId)
        if (basePattern.isEmpty()) return

        val vib = obtainVibrator(this) ?: return
        vibrator = vib
        try {
            if (!vib.hasVibrator()) return
            // Prepend 0ms initial delay and append pause between repeats
            val fullPattern = longArrayOf(0L) + basePattern + longArrayOf(700L)
            vib.vibrate(VibrationEffect.createWaveform(fullPattern, 0))
        } catch (_: Throwable) {
        }
    }

    private fun stopAlarmEffects() {
        autoStopRunnable?.let { handler.removeCallbacks(it) }
        autoStopRunnable = null

        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        } catch (_: Throwable) {
        }
        mediaPlayer = null

        try {
            vibrator?.cancel()
        } catch (_: Throwable) {
        }
        vibrator = null

        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Throwable) {
        }
        wakeLock = null
    }

    companion object {
        const val CHANNEL_ID = "pulse_alarm_channel_v2"
        const val ACTION_START = "ru.pulse.smartreminders.ACTION_ALARM_START"
        const val ACTION_STOP = "ru.pulse.smartreminders.ACTION_ALARM_STOP"

        @Volatile
        var activeAlarm: AlarmData? = null

        fun notificationIdFor(taskId: String): Int {
            return (taskId.hashCode() and 0x0FFFFFFF) + 1000
        }

        fun obtainVibrator(context: Context): Vibrator? {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
            } catch (_: Throwable) {
                null
            }
        }

        fun vibePatternFor(vibeId: String): LongArray {
            return when (vibeId) {
                "short" -> longArrayOf(220L)
                "double" -> longArrayOf(180L, 100L, 180L)
                "pulse" -> longArrayOf(120L, 90L, 120L, 90L, 260L)
                "long" -> longArrayOf(600L)
                "sos" -> longArrayOf(100, 60, 100, 60, 100, 150, 300, 60, 300, 60, 300, 150, 100, 60, 100, 60, 100)
                "none" -> longArrayOf()
                else -> longArrayOf(180L, 100L, 180L)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, AlarmService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}
