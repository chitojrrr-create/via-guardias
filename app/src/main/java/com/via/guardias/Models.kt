package com.via.guardias

data class Site(
    val id: Long,
    val name: String,
    val colorHex: String
)

data class ShiftEntry(
    val id: Long,
    val dateKey: String,
    val siteId: Long,
    val code: String,
    val startHour: Int,
    val endHour: Int,
    val hours: Double
)

data class SwapEntry(
    val id: Long,
    val dateKey: String,
    val colleague: String,
    val note: String
)
