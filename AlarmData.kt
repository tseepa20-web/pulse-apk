package ru.pulse.smartreminders

import android.content.Intent
import org.json.JSONObject

data class AlarmData(
    val id: String,
    val title: String,
    val categoryName: String,
    val categoryIcon: String,
    val categoryColor: String,
    val date: String,
    val time: String,
    val triggerAtMillis: Long,
    val sound: String,
    val vibe: String,
    val snooze: Int,
    val done: Boolean,
    val notified: Boolean,
    val isTest: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("categoryName", categoryName)
        put("categoryIcon", categoryIcon)
        put("categoryColor", categoryColor)
        put("date", date)
        put("time", time)
        put("triggerAtMillis", triggerAtMillis)
        put("sound", sound)
        put("vibe", vibe)
        put("snooze", snooze)
        put("done", done)
        put("notified", notified)
    }

    fun putExtras(intent: Intent): Intent = intent.apply {
        putExtra(EXTRA_ID, id)
        putExtra(EXTRA_TITLE, title)
        putExtra(EXTRA_CAT_NAME, categoryName)
        putExtra(EXTRA_CAT_ICON, categoryIcon)
        putExtra(EXTRA_CAT_COLOR, categoryColor)
        putExtra(EXTRA_DATE, date)
        putExtra(EXTRA_TIME, time)
        putExtra(EXTRA_TRIGGER_MS, triggerAtMillis)
        putExtra(EXTRA_SOUND, sound)
        putExtra(EXTRA_VIBE, vibe)
        putExtra(EXTRA_SNOOZE, snooze)
        putExtra(EXTRA_DONE, done)
        putExtra(EXTRA_NOTIFIED, notified)
        putExtra(EXTRA_IS_TEST, isTest)
    }

    companion object {
        const val EXTRA_ID = "extra_alarm_id"
        const val EXTRA_TITLE = "extra_alarm_title"
        const val EXTRA_CAT_NAME = "extra_alarm_cat_name"
        const val EXTRA_CAT_ICON = "extra_alarm_cat_icon"
        const val EXTRA_CAT_COLOR = "extra_alarm_cat_color"
        const val EXTRA_DATE = "extra_alarm_date"
        const val EXTRA_TIME = "extra_alarm_time"
        const val EXTRA_TRIGGER_MS = "extra_alarm_trigger_ms"
        const val EXTRA_SOUND = "extra_alarm_sound"
        const val EXTRA_VIBE = "extra_alarm_vibe"
        const val EXTRA_SNOOZE = "extra_alarm_snooze"
        const val EXTRA_DONE = "extra_alarm_done"
        const val EXTRA_NOTIFIED = "extra_alarm_notified"
        const val EXTRA_IS_TEST = "extra_alarm_is_test"

        fun fromJson(obj: JSONObject, isTest: Boolean = false): AlarmData {
            return AlarmData(
                id = obj.optString("id", ""),
                title = obj.optString("title", "Напоминание"),
                categoryName = obj.optString("categoryName", "Задача"),
                categoryIcon = obj.optString("categoryIcon", "🔔"),
                categoryColor = obj.optString("categoryColor", "#FF2E2E"),
                date = obj.optString("date", ""),
                time = obj.optString("time", ""),
                triggerAtMillis = obj.optLong("triggerAtMillis", 0L),
                sound = obj.optString("sound", "bell"),
                vibe = obj.optString("vibe", "double"),
                snooze = obj.optInt("snooze", 10).coerceIn(1, 180),
                done = obj.optBoolean("done", false),
                notified = obj.optBoolean("notified", false),
                isTest = isTest
            )
        }

        fun fromIntent(intent: Intent): AlarmData? {
            val id = intent.getStringExtra(EXTRA_ID) ?: return null
            if (id.isEmpty()) return null
            return AlarmData(
                id = id,
                title = intent.getStringExtra(EXTRA_TITLE) ?: "Напоминание",
                categoryName = intent.getStringExtra(EXTRA_CAT_NAME) ?: "Задача",
                categoryIcon = intent.getStringExtra(EXTRA_CAT_ICON) ?: "🔔",
                categoryColor = intent.getStringExtra(EXTRA_CAT_COLOR) ?: "#FF2E2E",
                date = intent.getStringExtra(EXTRA_DATE) ?: "",
                time = intent.getStringExtra(EXTRA_TIME) ?: "",
                triggerAtMillis = intent.getLongExtra(EXTRA_TRIGGER_MS, 0L),
                sound = intent.getStringExtra(EXTRA_SOUND) ?: "bell",
                vibe = intent.getStringExtra(EXTRA_VIBE) ?: "double",
                snooze = intent.getIntExtra(EXTRA_SNOOZE, 10).coerceIn(1, 180),
                done = intent.getBooleanExtra(EXTRA_DONE, false),
                notified = intent.getBooleanExtra(EXTRA_NOTIFIED, false),
                isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
            )
        }
    }
}
