package com.example.manager.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface FuelHistoryDao {
    @Query("SELECT * FROM fuel_history ORDER BY date DESC")
    suspend fun getAllHistory(): List<FuelHistory>

    @Query("SELECT * FROM fuel_history WHERE agentName = :agentName ORDER BY date DESC")
    suspend fun getHistoryByAgent(agentName: String): List<FuelHistory>

    @Query("SELECT * FROM fuel_history WHERE agentName = :agentName AND truckName = :truckName ORDER BY date DESC")
    suspend fun getHistoryByAgentAndTruck(agentName: String, truckName: String): List<FuelHistory>

    @Insert
    suspend fun insertHistory(history: FuelHistory): Long

    @Query("DELETE FROM fuel_history WHERE agentName = :agentName")
    suspend fun deleteByAgent(agentName: String): Int
}
