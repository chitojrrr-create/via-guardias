package com.via.guardias

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object ViaStorage {
    private const val PREF_NAME = "via_guardias_prefs"
    private const val KEY_TURNOS = "turnos_por_dia"
    private const val KEY_SEDES = "sedes"
    private const val KEY_PASE = "pase_items"
    private const val KEY_CAMBIOS = "cambios"
    private const val KEY_TIMERS = "timers"
    private const val KEY_ALARMAS = "alarmas_on"
    private const val KEY_SEDE_ACTIVA = "sede_activa"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun saveTurnos(ctx: Context, map: Map<Int, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k.toString(), v) }
        prefs(ctx).edit().putString(KEY_TURNOS, obj.toString()).apply()
    }

    fun loadTurnos(ctx: Context): MutableMap<Int, String>? {
        val raw = prefs(ctx).getString(KEY_TURNOS, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val out = mutableMapOf<Int, String>()
            obj.keys().forEach { k -> k.toIntOrNull()?.let { out[it] = obj.optString(k) } }
            out
        } catch (_: Exception) {
            null
        }
    }

    fun saveJsonArray(ctx: Context, key: String, arr: JSONArray) {
        prefs(ctx).edit().putString(key, arr.toString()).apply()
    }

    fun loadJsonArray(ctx: Context, key: String): JSONArray? {
        val raw = prefs(ctx).getString(key, null) ?: return null
        return try { JSONArray(raw) } catch (_: Exception) { null }
    }

    fun saveSedes(ctx: Context, arr: JSONArray) = saveJsonArray(ctx, KEY_SEDES, arr)
    fun loadSedes(ctx: Context): JSONArray? = loadJsonArray(ctx, KEY_SEDES)

    fun savePase(ctx: Context, arr: JSONArray) = saveJsonArray(ctx, KEY_PASE, arr)
    fun loadPase(ctx: Context): JSONArray? = loadJsonArray(ctx, KEY_PASE)

    fun saveCambios(ctx: Context, arr: JSONArray) = saveJsonArray(ctx, KEY_CAMBIOS, arr)
    fun loadCambios(ctx: Context): JSONArray? = loadJsonArray(ctx, KEY_CAMBIOS)

    fun saveTimers(ctx: Context, arr: JSONArray) = saveJsonArray(ctx, KEY_TIMERS, arr)
    fun loadTimers(ctx: Context): JSONArray? = loadJsonArray(ctx, KEY_TIMERS)

    fun saveAlarmas(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(KEY_ALARMAS, on).apply()
    fun loadAlarmas(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ALARMAS, true)

    fun saveSedeActiva(ctx: Context, name: String) = prefs(ctx).edit().putString(KEY_SEDE_ACTIVA, name).apply()
    fun loadSedeActiva(ctx: Context): String = prefs(ctx).getString(KEY_SEDE_ACTIVA, "Hospital Central") ?: "Hospital Central"
}
