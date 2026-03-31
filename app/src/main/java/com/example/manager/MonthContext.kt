package com.example.manager

import java.util.Calendar
import java.util.Locale

object MonthContext {
    data class MonthYear(val month: Int, val year: Int)
    
    private const val PREF_SELECTED_MONTH = "MAIN_SELECTED_MONTH"
    private const val PREF_SELECTED_YEAR = "MAIN_SELECTED_YEAR"

    fun now(): MonthYear {
        val current = Calendar.getInstance()
        return MonthYear(
            month = current.get(Calendar.MONTH) + 1,
            year = current.get(Calendar.YEAR)
        )
    }

    fun format(month: Int, year: Int): String {
        return String.format(Locale.getDefault(), "%02d/%d", month, year)
    }

    fun isFuture(month: Int, year: Int): Boolean {
        val current = now()
        return year > current.year || (year == current.year && month > current.month)
    }

    fun isSameMonth(dateMillis: Long, month: Int, year: Int): Boolean {
        val calendar = Calendar.getInstance().apply { timeInMillis = dateMillis }
        return calendar.get(Calendar.MONTH) + 1 == month && calendar.get(Calendar.YEAR) == year
    }
    
    /**
     * Get the currently selected month from SharedPreferences.
     * Falls back to current month if not set.
     */
    fun getSelectedMonth(context: android.content.Context): MonthYear {
        val prefs = context.getSharedPreferences(CurrencyUtils.PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val month = prefs.getInt(PREF_SELECTED_MONTH, -1)
        val year = prefs.getInt(PREF_SELECTED_YEAR, -1)
        
        return if (month in 1..12 && year >= 1900) {
            MonthYear(month, year)
        } else {
            now()
        }
    }
    
    /**
     * Save the selected month to SharedPreferences.
     */
    fun saveSelectedMonth(context: android.content.Context, month: Int, year: Int) {
        val prefs = context.getSharedPreferences(CurrencyUtils.PREFS_NAME, android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(PREF_SELECTED_MONTH, month)
            .putInt(PREF_SELECTED_YEAR, year)
            .apply()
    }
    
    /**
     * Initialize calendar from intent extras, falling back to SharedPreferences.
     * Use this in child activities to ensure they follow MainActivity's selected month.
     */
    fun initializeCalendar(
        context: android.content.Context,
        intent: android.content.Intent,
        extraMonthKey: String,
        extraYearKey: String
    ): Calendar {
        val calendar = Calendar.getInstance()
        
        val targetMonth = intent.takeIf { it.hasExtra(extraMonthKey) }
            ?.getIntExtra(extraMonthKey, -1)
            ?.takeIf { it in 1..12 }
        val targetYear = intent.takeIf { it.hasExtra(extraYearKey) }
            ?.getIntExtra(extraYearKey, -1)
            ?.takeIf { it >= 1900 }

        if (targetMonth != null && targetYear != null) {
            // CRITICAL: Set day to 1 first to avoid month overflow
            // (e.g., setting month to Feb when current day is 31 would overflow to March)
            calendar.set(Calendar.DAY_OF_MONTH, 1)
            calendar.set(Calendar.YEAR, targetYear)
            calendar.set(Calendar.MONTH, targetMonth - 1)
        } else {
            // Fallback to saved month from MainActivity
            val savedMonthYear = getSelectedMonth(context)
            calendar.set(Calendar.DAY_OF_MONTH, 1)
            calendar.set(Calendar.YEAR, savedMonthYear.year)
            calendar.set(Calendar.MONTH, savedMonthYear.month - 1)
        }
        
        return calendar
    }
}
