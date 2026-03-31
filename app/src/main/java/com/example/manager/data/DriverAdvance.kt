package com.example.manager.data

data class DriverAdvance(
    val date: Long,
    val amount: Double,
    val currency: String = "VND",
    val note: String = "",
    val salaryMonth: Int,
    val salaryYear: Int
)
