package com.example.manager.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fuel_history")
data class FuelHistory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val agentName: String,
    val truckName: String,
    val date: Long,
    val amount: Double,
    val currency: String = "VND"
)
