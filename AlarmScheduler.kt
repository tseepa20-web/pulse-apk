package ru.pulse.smartreminders

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AlarmScheduler {
    const val ACTION_ALARM_TRIGGER = "ru.pulse.smartreminders.ACTION_ALARM_TRIGGER"

    private fun alarmPendingIntent(context: Context, alarm: AlarmData): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGER
            data = Uri.parse("pulse://alarm/${alarm.id}")
        }
        alarm.putExtras(intent)
        val reqCode = (alarm.id + "_alarm").hashCode() and 0x7FFFFFFF
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelPendingIntent(context: Context, taskId: String) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGER
            data = Uri.parse("pulse://alarm/$taskId")
        }
        val reqCode = (taskId + "_alarm").hashCode() and 0x7FFFFFFF
        val existing = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(existing)
            existing.cancel()
        }
    }

    fun schedule(context: Context, alarm: AlarmData) {
        if (alarm.isTest || alarm.done || alarm.notified || alarm.id.isEmpty()) return
        val now = System.currentTimeMillis()
        // Do not immediately fire stale past alarms on sync/reboot
        if (alarm.triggerAtMillis <= now - 15_000L) return

        val triggerAt = maxOf(alarm.triggerAtMillis, now + 1_200L)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val opIntent = alarmPendingIntent(context, alarm)

        val showIntent = PendingIntent.getActivity(
            context,
            (alarm.id + "_show").hashCode() and 0x7FFFFFFF,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.canScheduleExactAlarms()
            } else {
                true
            }

            if (canExact) {
                val info = AlarmManager.AlarmClockInfo(triggerAt, showIntent)
                am.setAlarmClock(info, opIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, opIntent)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, opIntent)
        }
    }

    fun cancel(context: Context, taskId: String) {
        cancelPendingIntent(context, taskId)
    }

    fun syncAll(context: Context, newAlarms: List<AlarmData>) {
        val oldAlarms = AlarmStorage.loadAlarms(context)
        oldAlarms.forEach { old -> cancel(context, old.id) }
        AlarmStorage.saveAlarms(context, newAlarms)
        newAlarms.forEach { schedule(context, it) }
    }

    fun rescheduleAll(context: Context) {
        val saved = AlarmStorage.loadAlarms(context)
        saved.forEach { schedule(context, it) }
    }

    fun snoozeAlarm(context: Context, alarm: AlarmData, minutes: Int): AlarmData {
        val safeMins = minutes.coerceIn(1, 180)
        val nextMillis = System.currentTimeMillis() + safeMins * 60_000L
        val nextDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nextMillis))
        val nextTime = SimpleDateFormat("HH:mm", Locale.US).format(Date(nextMillis))

        val updated = alarm.copy(
            date = nextDate,
            time = nextTime,
            triggerAtMillis = nextMillis,
            done = false,
            notified = false,
            isTest = false
        )

        cancelNotification(context, alarm.id)

        if (!alarm.isTest) {
            AlarmStorage.upsertAlarm(context, updated)
            schedule(context, updated)
            AlarmStorage.enqueueEvent(
                context,
                JSONObject().apply {
                    put("taskId", alarm.id)
                    put("action", "snooze")
                    put("newDate", nextDate)
                    put("newTime", nextTime)
                    put("minutes", safeMins)
                    put("ts", System.currentTimeMillis())
                }
            )
        }
        return updated
    }

    fun dismissAlarm(context: Context, alarm: AlarmData, markDone: Boolean) {
        cancelNotification(context, alarm.id)
        if (!alarm.isTest) {
            cancel(context, alarm.id)
            val updated = alarm.copy(
                done = if (markDone) true else alarm.done,
                notified = true,
                isTest = false
            )
            AlarmStorage.upsertAlarm(context, updated)
            AlarmStorage.enqueueEvent(
                context,
                JSONObject().apply {
                    put("taskId", alarm.id)
                    put("action", if (markDone) "done" else "notified")
                    put("ts", System.currentTimeMillis())
                }
            )
        }
    }

    fun cancelNotification(context: Context, taskId: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(AlarmService.notificationIdFor(taskId))
    }
}
