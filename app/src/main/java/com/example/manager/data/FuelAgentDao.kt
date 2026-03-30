package com.example.manager.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query

@Dao
interface FuelAgentDao {
    @Query("SELECT * FROM fuel_agents ORDER BY name ASC")
    fun getAll(): List<FuelAgent>

    @Insert
    fun insert(agent: FuelAgent)

    @Delete
    fun delete(agent: FuelAgent)
}
