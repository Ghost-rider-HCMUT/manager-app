package com.example.manager.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fuel_agents")
data class FuelAgent(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String
)
