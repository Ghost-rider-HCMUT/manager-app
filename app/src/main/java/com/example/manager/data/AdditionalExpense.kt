package com.example.manager.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "additional_expenses")
data class AdditionalExpense(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: Long,
    val truckName: String,
    val amount: Double,
    val reason: String,
    val currency: String = "VND",
    val month: Int,
    val year: Int
)
