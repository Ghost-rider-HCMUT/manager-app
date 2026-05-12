package com.example.manager.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface AdditionalExpenseDao {
    @Query("SELECT * FROM additional_expenses ORDER BY date ASC, id ASC")
    suspend fun getAll(): List<AdditionalExpense>

    @Query("SELECT * FROM additional_expenses WHERE month = :month AND year = :year ORDER BY date ASC, id ASC")
    suspend fun getByMonth(month: Int, year: Int): List<AdditionalExpense>

    @Query("SELECT * FROM additional_expenses WHERE debtMonth = :debtMonth AND debtYear = :debtYear ORDER BY date ASC, id ASC")
    suspend fun getByDebtMonth(debtMonth: Int, debtYear: Int): List<AdditionalExpense>

    @Query("SELECT * FROM additional_expenses WHERE truckName = :truckName AND month = :month AND year = :year ORDER BY date ASC, id ASC")
    suspend fun getByTruckAndMonth(truckName: String, month: Int, year: Int): List<AdditionalExpense>

    @Query("SELECT * FROM additional_expenses WHERE truckName = :truckName AND debtMonth = :debtMonth AND debtYear = :debtYear ORDER BY date ASC, id ASC")
    suspend fun getByTruckAndDebtMonth(truckName: String, debtMonth: Int, debtYear: Int): List<AdditionalExpense>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: AdditionalExpense): Long

    @Update
    suspend fun update(expense: AdditionalExpense): Int

    @Delete
    suspend fun delete(expense: AdditionalExpense): Int

    @Query("DELETE FROM additional_expenses WHERE truckName = :truckName")
    suspend fun deleteByTruck(truckName: String): Int

    @Query("DELETE FROM additional_expenses")
    suspend fun deleteAll(): Int
}
