package com.via.guardias

data class Site(
    val id: Long,
    val name: String,
    val colorHex: String,
    val rateType: String, // "HORA", "TURNO", "GUARDIA"
    val rateAmount: Double
)

data class ShiftEntry(
    val id: Long,
    val dateKey: String, // yyyy-MM-dd
    val siteId: Long,
    val code: String,    // M, T, N, G12, G24, R, L
    val startHour: Int,
    val endHour: Int,
    val hours: Double
)

data class SwapEntry(
    val id: Long,
    val dateKey: String,
    val colleague: String,
    val note: String,
    val resolved: Boolean
)
