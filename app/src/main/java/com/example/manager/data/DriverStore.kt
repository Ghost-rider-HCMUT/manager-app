package com.example.manager.data

import android.content.SharedPreferences
import android.util.Log
import com.example.manager.CurrencyUtils
import org.json.JSONArray
import org.json.JSONObject

object DriverStore {
    private const val PREF_DRIVERS = "DRIVER_LIST_JSON"
    private const val PREF_ADVANCES_PREFIX = "DRIVER_ADVANCES_"
    private const val TAG = "DriverStore"

    fun getDrivers(sharedPref: SharedPreferences): MutableList<Driver> {
        return try {
            val raw = sharedPref.getString(PREF_DRIVERS, "[]") ?: "[]"
            val arr = JSONArray(raw)
            val result = mutableListOf<Driver>()

                for (i in 0 until arr.length()) {
                    try {
                        val obj = arr.getJSONObject(i)
                        val name = obj.optString("name", "Unknown Driver")
                        
                        // Bỏ qua tài xế nếu name là null, empty hoặc "null" string
                        if (CurrencyUtils.isNullOrBlankOrNullString(name) || name == "Unknown Driver") {
                            Log.w(TAG, "Skipping driver with invalid name: '$name'")
                            continue
                        }
                        
                        result.add(
                            Driver(
                                name = name,
                                birthday = CurrencyUtils.safeString(obj.optString("birthday", "")),
                                phone = CurrencyUtils.safeString(obj.optString("phone", "")),
                                hometown = CurrencyUtils.safeString(obj.optString("hometown", "")),
                                debt = obj.optDouble("debt", 0.0),
                                advance = obj.optDouble("advance", 0.0)
                            )
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipping malformed driver entry at index $i", e)
                    }
                }
            result
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing drivers from SharedPreferences", e)
            mutableListOf()
        }
    }

    fun saveDrivers(sharedPref: SharedPreferences, drivers: List<Driver>) {
        val arr = JSONArray()
        drivers.forEach { driver ->
            // Chỉ lưu driver có tên hợp lệ
            if (!CurrencyUtils.isNullOrBlankOrNullString(driver.name)) {
                arr.put(
                    JSONObject().apply {
                        put("name", driver.name)
                        put("birthday", CurrencyUtils.safeString(driver.birthday))
                        put("phone", CurrencyUtils.safeString(driver.phone))
                        put("hometown", CurrencyUtils.safeString(driver.hometown))
                        put("debt", driver.debt)
                        put("advance", driver.advance)
                    }
                )
            }
        }
        sharedPref.edit().putString(PREF_DRIVERS, arr.toString()).apply()
    }

    fun getAdvances(sharedPref: SharedPreferences, driverName: String): MutableList<DriverAdvance> {
        return try {
            val key = advanceKey(driverName)
            val raw = sharedPref.getString(key, "[]") ?: "[]"
            val arr = JSONArray(raw)
            val result = mutableListOf<DriverAdvance>()

            for (i in 0 until arr.length()) {
                try {
                    val obj = arr.getJSONObject(i)
                    val date = obj.optLong("date", System.currentTimeMillis())
                    val dateCal = java.util.Calendar.getInstance().apply { timeInMillis = date }
                    result.add(
                        DriverAdvance(
                            date = date,
                            amount = obj.optDouble("amount", 0.0),
                            currency = obj.optString("currency", "VND")
                                .uppercase()
                                .takeIf { it == "VND" || it == "KIP" || it == "THB" } ?: "VND",
                            note = obj.optString("note", ""),
                            salaryMonth = obj.optInt("salaryMonth", dateCal.get(java.util.Calendar.MONTH) + 1),
                            salaryYear = obj.optInt("salaryYear", dateCal.get(java.util.Calendar.YEAR))
                        )
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Skipping malformed advance entry at index $i", e)
                }
            }
            result
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing advances for driver $driverName", e)
            mutableListOf()
        }
    }

    fun addAdvance(sharedPref: SharedPreferences, driverName: String, advance: DriverAdvance) {
        if (driverName.isBlank()) {
            Log.e(TAG, "Cannot add advance: driverName is blank")
            return
        }
        val list = getAdvances(sharedPref, driverName)
        list.add(advance)
        saveAdvances(sharedPref, driverName, list)
    }

    fun saveAdvances(sharedPref: SharedPreferences, driverName: String, advances: List<DriverAdvance>) {
        if (driverName.isBlank()) {
            Log.e(TAG, "Cannot save advances: driverName is blank")
            return
        }
        try {
            val arr = JSONArray()
            advances.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("date", item.date)
                        put("amount", item.amount)
                        put("currency", item.currency)
                        put("note", item.note)
                        put("salaryMonth", item.salaryMonth)
                        put("salaryYear", item.salaryYear)
                    }
                )
            }
            sharedPref.edit().putString(advanceKey(driverName), arr.toString()).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error saving advances for driver $driverName", e)
        }
    }

    private fun advanceKey(driverName: String): String {
        return PREF_ADVANCES_PREFIX + driverName.lowercase().trim()
    }

    /**
     * Dọn dẹp danh sách tài xế, loại bỏ những tài xế có thông tin null hoặc không hợp lệ
     */
    fun cleanupDrivers(sharedPref: SharedPreferences) {
        val drivers = getDrivers(sharedPref)
        val validDrivers = drivers.filter { driver ->
            !CurrencyUtils.isNullOrBlankOrNullString(driver.name)
        }
        
        if (validDrivers.size != drivers.size) {
            Log.i(TAG, "Cleaned up ${drivers.size - validDrivers.size} invalid drivers")
            saveDrivers(sharedPref, validDrivers)
        }
    }
}
