package com.example.manager.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
@JvmSuppressWildcards
interface TripDao {
    @Query("SELECT * FROM trips WHERE truckName = :truckName AND month = :month AND year = :year ORDER BY date ASC")
    suspend fun getTripsByMonth(truckName: String, month: Int, year: Int): List<Trip>

    @Query("SELECT * FROM trips WHERE month = :month AND year = :year ORDER BY date ASC")
    suspend fun getAllTripsByMonth(month: Int, year: Int): List<Trip>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: Trip): Long

    @Update
    suspend fun updateTrip(trip: Trip): Int

    @Delete
    suspend fun deleteTrip(trip: Trip): Int

    @Query("SELECT * FROM trips WHERE id = :tripId LIMIT 1")
    suspend fun getTripById(tripId: Int): Trip?

    @Query("SELECT COUNT(*) FROM trips WHERE driverName = :driverName AND month = :month AND year = :year")
    suspend fun getTripCountByDriverInMonth(driverName: String, month: Int, year: Int): Int

    @Query("SELECT * FROM trips WHERE driverName = :driverName ORDER BY date DESC")
    suspend fun getTripsByDriver(driverName: String): List<Trip>

    @Query("SELECT * FROM trips WHERE driverName = :driverName OR driverName2 = :driverName ORDER BY date DESC")
    suspend fun getTripsByDriverOrDriver2(driverName: String): List<Trip>

    @Query("SELECT * FROM trips WHERE truckName = :truckName ORDER BY date DESC")
    suspend fun getAllTripsForTruck(truckName: String): List<Trip>

    @Query("SELECT * FROM trips WHERE fuelAgent = :agentName ORDER BY date DESC")
    suspend fun getTripsByFuelAgent(agentName: String): List<Trip>

    @Query("DELETE FROM trips WHERE truckName = :truckName")
    suspend fun deleteTripsForTruck(truckName: String): Int

    @Query("SELECT * FROM trips ORDER BY date DESC")
    suspend fun getAllTrips(): List<Trip>

    @Query("DELETE FROM trips")
    suspend fun deleteAllTrips(): Int
}