package com.example.manager

import android.content.SharedPreferences
import com.example.manager.data.Trip
import org.json.JSONArray
import org.json.JSONObject

/**
 * Quản lý giá theo tháng riêng biệt
 * Mỗi tháng có bảng giá riêng, không ảnh hưởng lẫn nhau
 */
object MonthlyPriceLookup {

    data class RoutePricing(
        val name: String,
        val driverFee: Double,
        val income: Double
    )

    /**
     * Tạo key cho bảng giá theo tháng
     */
    private fun getPriceKey(month: Int, year: Int): String {
        return "MONTHLY_PRICE_DATA_${month}_${year}"
    }

    /**
     * Tạo key cho tỷ giá tiền tệ theo tháng
     */
    private fun getCurrencyKey(month: Int, year: Int): String {
        return "MONTHLY_CURRENCY_${month}_${year}"
    }

    /**
     * Load bảng giá cho tháng cụ thể
     */
    fun loadRoutesForMonth(sharedPref: SharedPreferences, month: Int, year: Int): List<RoutePricing> {
        val key = getPriceKey(month, year)
        val jsonData = sharedPref.getString(key, "[]") ?: "[]"
        return try {
            val array = JSONArray(jsonData)
            val items = mutableListOf<RoutePricing>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val fee = CurrencyUtils.parseAmountInput(obj.optString("price"))
                val income = CurrencyUtils.parseAmountInput(obj.optString("income"))
                if (name.isNotBlank()) {
                    items.add(RoutePricing(name = name, driverFee = fee, income = income))
                }
            }
            items
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Lưu bảng giá cho tháng cụ thể
     */
    fun saveRoutesForMonth(sharedPref: SharedPreferences, month: Int, year: Int, routes: List<RoutePricing>) {
        val key = getPriceKey(month, year)
        val array = JSONArray()
        routes.forEach { route ->
            array.put(JSONObject().apply {
                put("name", route.name)
                put("price", route.driverFee.toString())
                put("income", route.income.toString())
            })
        }
        sharedPref.edit().putString(key, array.toString()).apply()
    }

    /**
     * Tìm pricing cho route trong tháng cụ thể
     */
    fun findRouteForMonth(routeName: String, sharedPref: SharedPreferences, month: Int, year: Int): RoutePricing? {
        return loadRoutesForMonth(sharedPref, month, year).firstOrNull {
            it.name.equals(routeName.trim(), ignoreCase = true)
        }
    }

    /**
     * Copy bảng giá từ tháng khác (khi tạo tháng mới)
     */
    fun copyPricesFromMonth(sharedPref: SharedPreferences, fromMonth: Int, fromYear: Int, toMonth: Int, toYear: Int) {
        val routes = loadRoutesForMonth(sharedPref, fromMonth, fromYear)
        if (routes.isNotEmpty()) {
            saveRoutesForMonth(sharedPref, toMonth, toYear, routes)
        }
    }

    /**
     * Lấy tỷ giá KIP cho tháng cụ thể
     */
    fun getKipRateForMonth(sharedPref: SharedPreferences, month: Int, year: Int): Double {
        val key = "${getCurrencyKey(month, year)}_KIP"
        return try {
            sharedPref.getString(key, null)?.toDoubleOrNull() 
                ?: CurrencyUtils.getKipToVndRate(sharedPref) // Fallback to global rate
        } catch (_: Exception) {
            CurrencyUtils.getKipToVndRate(sharedPref)
        }
    }

    /**
     * Lấy tỷ giá THB cho tháng cụ thể
     */
    fun getThbRateForMonth(sharedPref: SharedPreferences, month: Int, year: Int): Double {
        val key = "${getCurrencyKey(month, year)}_THB"
        return try {
            sharedPref.getString(key, null)?.toDoubleOrNull() 
                ?: CurrencyUtils.getThbToVndRate(sharedPref) // Fallback to global rate
        } catch (_: Exception) {
            CurrencyUtils.getThbToVndRate(sharedPref)
        }
    }

    /**
     * Lưu tỷ giá cho tháng cụ thể
     */
    fun saveCurrencyRatesForMonth(sharedPref: SharedPreferences, month: Int, year: Int, kipRate: Double, thbRate: Double) {
        val currencyKey = getCurrencyKey(month, year)
        sharedPref.edit().apply {
            putString("${currencyKey}_KIP", kipRate.toString())
            putString("${currencyKey}_THB", thbRate.toString())
        }.apply()
    }

    /**
     * Convert tiền tệ theo tỷ giá của tháng cụ thể
     */
    fun convertToVndForMonth(amount: Double, currency: String, sharedPref: SharedPreferences, month: Int, year: Int): Double {
        return when (currency.uppercase()) {
            "VND" -> amount
            "KIP" -> amount * getKipRateForMonth(sharedPref, month, year)
            "THB" -> amount * getThbRateForMonth(sharedPref, month, year)
            else -> amount
        }
    }

    /**
     * Resolve income cho trip theo tháng của trip
     */
    fun resolveIncomeForTrip(trip: Trip, sharedPref: SharedPreferences): Double {
        val pricing = findRouteForMonth(trip.route, sharedPref, trip.month, trip.year)
        return if (pricing != null && pricing.income > 0.0) {
            pricing.income
        } else {
            trip.income
        }
    }

    /**
     * Resolve driver fee cho trip theo tháng của trip
     */
    fun resolveDriverFeeForTrip(trip: Trip, sharedPref: SharedPreferences): Double {
        val pricing = findRouteForMonth(trip.route, sharedPref, trip.month, trip.year)
        return if (pricing != null && pricing.driverFee > 0.0) {
            pricing.driverFee * 2 // Luôn trả 2 phần
        } else {
            trip.revenue
        }
    }

    /**
     * Resolve per-driver fee cho trip theo tháng của trip
     */
    fun resolvePerDriverFeeForTrip(trip: Trip, sharedPref: SharedPreferences): Double {
        val totalFee = resolveDriverFeeForTrip(trip, sharedPref)
        val hasDriver2 = !CurrencyUtils.isNullOrBlankOrNullString(trip.driverName2)
        return if (hasDriver2) {
            totalFee / 2.0
        } else {
            totalFee
        }
    }
}