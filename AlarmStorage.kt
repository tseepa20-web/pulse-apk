package ru.pulse.smartreminders

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object AlarmStorage {
    private const val PREFS_NAME = "pulse_native_prefs"
    private const val KEY_ALARMS = "alarms_json"
    private const val KEY_EVENTS = "pending_events_json"
    private const val KEY_VIBE = "vibe_enabled"
    private val lock = Any()

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isVibeEnabled(context: Context): Boolean {
        return try {
            prefs(context).getBoolean(KEY_VIBE, true)
        } catch (_: Throwable) {
            true
        }
    }

    fun setVibeEnabled(context: Context, enabled: Boolean) {
        try {
            prefs(context).edit().putBoolean(KEY_VIBE, enabled).apply()
        } catch (_: Throwable) {
        }
    }

    fun loadAlarms(context: Context): List<AlarmData> = synchronized(lock) {
        return try {
            val raw = prefs(context).getString(KEY_ALARMS, "[]") ?: "[]"
            val arr = JSONArray(raw)
            val result = mutableListOf<AlarmData>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val data = AlarmData.fromJson(obj)
                if (data.id.isNotEmpty()) result.add(data)
            }
            result
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveAlarms(context: Context, alarms: List<AlarmData>) = synchronized(lock) {
        try {
            val arr = JSONArray()
            alarms.forEach { arr.put(it.toJson()) }
            prefs(context).edit().putString(KEY_ALARMS, arr.toString()).commit()
        } catch (_: Throwable) {
        }
    }

    fun findAlarm(context: Context, taskId: String): AlarmData? = synchronized(lock) {
        return loadAlarms(context).firstOrNull { it.id == taskId }
    }

    fun upsertAlarm(context: Context, alarm: AlarmData) = synchronized(lock) {
        val current = loadAlarms(context).toMutableList()
        val idx = current.indexOfFirst { it.id == alarm.id }
        if (idx >= 0) current[idx] = alarm else current.add(alarm)
        saveAlarms(context, current)
    }

    fun enqueueEvent(context: Context, event: JSONObject) = synchronized(lock) {
        try {
            val raw = prefs(context).getString(KEY_EVENTS, "[]") ?: "[]"
            val arr = JSONArray(raw)
            arr.put(event)
            prefs(context).edit().putString(KEY_EVENTS, arr.toString()).commit()
        } catch (_: Throwable) {
        }
    }

    fun consumeEventsJson(context: Context): String = synchronized(lock) {
        return try {
            val raw = prefs(context).getString(KEY_EVENTS, "[]") ?: "[]"
            prefs(context).edit().putString(KEY_EVENTS, "[]").commit()
            raw
        } catch (_: Throwable) {
            "[]"
        }
    }
}
