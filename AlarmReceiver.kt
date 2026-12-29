package ru.pulse.smartreminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarm = AlarmData.fromIntent(intent) ?: return
        if (!alarm.isTest) {
            val saved = AlarmStorage.findAlarm(context, alarm.id)
            if (saved != null && saved.done) return
        }

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START
        }
        alarm.putExtras(serviceIntent)

        try {
            context.startForegroundService(serviceIntent)
        } catch (_: Throwable) {
        }
    }
}
