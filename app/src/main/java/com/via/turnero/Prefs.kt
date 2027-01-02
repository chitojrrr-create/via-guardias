package com.via.turnero

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class ShiftTask(
    val id: Long,
    val bed: String,
    val tag: String,
    val text: String,
    val done: Boolean = false,
    val remindAtMillis: Long = 0L
)

object Prefs {
    private const val PREF_NAME = "via_turnero_prefs"
    private const val KEY_SHIFTS = "shifts_map"
    private const val KEY_TASKS = "tasks_list"
    private const val KEY_POCKET_MODE = "pocket_mode"
    private const val KEY_DARK_MODE = "dark_mode"
    private val gson = Gson()

    // Shift keys: "YYYY-MM-DD" -> "M" | "T" | "N" | "G12" | "G24" | "R" | "L"
    fun getShifts(ctx: Context): MutableMap<String, String> {
        val json = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SHIFTS, null) ?: return mutableMapOf()
        return try {
            val type = object : TypeToken<MutableMap<String, String>>() {}.type
            gson.fromJson(json, type) ?: mutableMapOf()
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    fun saveShifts(ctx: Context, map: Map<String, String>) {
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SHIFTS, gson.toJson(map)).apply()
    }

    fun getTasks(ctx: Context): MutableList<ShiftTask> {
        val json = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TASKS, null) ?: return mutableListOf()
        return try {
            val type = object : TypeToken<MutableList<ShiftTask>>() {}.type
            gson.fromJson(json, type) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveTasks(ctx: Context, list: List<ShiftTask>) {
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_TASKS, gson.toJson(list)).apply()
    }

    fun isPocketMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_POCKET_MODE, true)

    fun setPocketMode(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_POCKET_MODE, enabled).apply()
    }

    fun isDarkMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DARK_MODE, false)

    fun setDarkMode(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }
}
