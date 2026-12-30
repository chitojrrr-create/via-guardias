package com.via.guardias

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ViaDatabase(context: Context) : SQLiteOpenHelper(context, "via_guardias.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE sites (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                color_hex TEXT NOT NULL,
                rate_type TEXT NOT NULL,
                rate_amount REAL NOT NULL
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE shifts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                date_key TEXT NOT NULL,
                site_id INTEGER NOT NULL,
                code TEXT NOT NULL,
                start_hour INTEGER NOT NULL,
                end_hour INTEGER NOT NULL,
                hours REAL NOT NULL
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE swaps (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                date_key TEXT NOT NULL,
                colleague TEXT NOT NULL,
                note TEXT NOT NULL,
                resolved INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())

        // Sedes iniciales de ejemplo
        db.execSQL("INSERT INTO sites (name, color_hex, rate_type, rate_amount) VALUES ('Hospital', '#16803C', 'GUARDIA', 180.0)")
        db.execSQL("INSERT INTO sites (name, color_hex, rate_type, rate_amount) VALUES ('Clínica', '#B8F26C', 'HORA', 28.0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS sites")
        db.execSQL("DROP TABLE IF EXISTS shifts")
        db.execSQL("DROP TABLE IF EXISTS swaps")
        onCreate(db)
    }

    fun getSites(): List<Site> {
        val list = mutableListOf<Site>()
        readableDatabase.rawQuery("SELECT id, name, color_hex, rate_type, rate_amount FROM sites ORDER BY id", null).use { c ->
            while (c.moveToNext()) {
                list.add(Site(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getDouble(4)))
            }
        }
        return list
    }

    fun addSite(name: String, colorHex: String, rateType: String, rateAmount: Double) {
        val cv = ContentValues().apply {
            put("name", name)
            put("color_hex", colorHex)
            put("rate_type", rateType)
            put("rate_amount", rateAmount)
        }
        writableDatabase.insert("sites", null, cv)
    }

    fun getShiftsForMonth(yearMonthPrefix: String): List<ShiftEntry> {
        val list = mutableListOf<ShiftEntry>()
        readableDatabase.rawQuery(
            "SELECT id, date_key, site_id, code, start_hour, end_hour, hours FROM shifts WHERE date_key LIKE ? ORDER BY date_key, start_hour",
            arrayOf("$yearMonthPrefix%")
        ).use { c ->
            while (c.moveToNext()) {
                list.add(ShiftEntry(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), c.getInt(4), c.getInt(5), c.getDouble(6)))
            }
        }
        return list
    }

    fun addShift(dateKey: String, siteId: Long, code: String) {
        val (startH, endH, hrs) = when (code) {
            "M" -> Triple(7, 13, 6.0)
            "T" -> Triple(13, 19, 6.0)
            "N" -> Triple(19, 31, 12.0)
            "G12" -> Triple(7, 19, 12.0)
            "G24" -> Triple(7, 31, 24.0)
            "R" -> Triple(8, 20, 12.0)
            else -> Triple(0, 0, 0.0) // L = Libre
        }
        val cv = ContentValues().apply {
            put("date_key", dateKey)
            put("site_id", siteId)
            put("code", code)
            put("start_hour", startH)
            put("end_hour", endH)
            put("hours", hrs)
        }
        writableDatabase.insert("shifts", null, cv)
    }

    fun clearShiftsForDay(dateKey: String) {
        writableDatabase.delete("shifts", "date_key = ?", arrayOf(dateKey))
    }

    fun addSwap(dateKey: String, colleague: String, note: String) {
        val cv = ContentValues().apply {
            put("date_key", dateKey)
            put("colleague", colleague)
            put("note", note)
            put("resolved", 0)
        }
        writableDatabase.insert("swaps", null, cv)
    }

    fun getSwaps(): List<SwapEntry> {
        val list = mutableListOf<SwapEntry>()
        readableDatabase.rawQuery("SELECT id, date_key, colleague, note, resolved FROM swaps ORDER BY date_key DESC", null).use { c ->
            while (c.moveToNext()) {
                list.add(SwapEntry(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4) == 1))
            }
        }
        return list
    }
}
