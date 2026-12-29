package ru.pulse.smartreminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarm = AlarmData.fromIntent(intent) ?: return
        AlarmService.stop(context)

        when (intent.action) {
            ACTION_SNOOZE -> {
                val mins = intent.getIntExtra(EXTRA_SNOOZE_MINS, alarm.snooze)
                AlarmScheduler.snoozeAlarm(context, alarm, mins)
                Toast.makeText(context, "Отложено на $mins мин", Toast.LENGTH_SHORT).show()
            }
            ACTION_DISMISS -> {
                AlarmScheduler.dismissAlarm(context, alarm, markDone = true)
                Toast.makeText(context, "Задача выполнена ✓", Toast.LENGTH_SHORT).show()
            }
            ACTION_CLOSE_ONLY -> {
                AlarmScheduler.dismissAlarm(context, alarm, markDone = false)
            }
        }

        MainActivity.notifyPendingEvents()
    }

    companion object {
        const val ACTION_SNOOZE = "ru.pulse.smartreminders.ACTION_SNOOZE"
        const val ACTION_DISMISS = "ru.pulse.smartreminders.ACTION_DISMISS"
        const val ACTION_CLOSE_ONLY = "ru.pulse.smartreminders.ACTION_CLOSE_ONLY"
        const val EXTRA_SNOOZE_MINS = "extra_snooze_minutes"
    }
}
