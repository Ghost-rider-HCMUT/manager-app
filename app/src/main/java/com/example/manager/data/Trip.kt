package com.example.manager.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val truckName: String,
    val date: Long,
    val driverName: String,
    val driverName2: String? = null,
    val route: String,
    val income: Double = 0.0,
    val revenue: Double,
    val initialExpense: Double = 0.0,
    val fuelCost: Double,
    val repairCost: Double,
    val otherCost: Double,
    val currency: String = "VND",
    val incomeCurrency: String = "VND",
    val driverFeeCurrency: String = "VND",
    val initialExpenseCurrency: String = "VND",
    val fuelCurrency: String = "VND",
    val repairCurrency: String = "VND",
    val otherCurrency: String = "VND",
    val repairNote: String? = null,
    val month: Int,
    val year: Int,
    val fuelAgent: String? = null
) {
    fun getOtherExpense(): Double = fuelCost + repairCost + otherCost
    fun getTotalExpense(): Double = getOtherExpense()
    fun getTotalCost(): Double = revenue + getOtherExpense()
    fun getProfit(): Double = income - getTotalCost()
}
