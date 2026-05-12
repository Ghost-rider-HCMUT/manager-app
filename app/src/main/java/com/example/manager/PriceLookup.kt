package com.example.manager

import android.content.SharedPreferences
import com.example.manager.data.Trip
import org.json.JSONArray

/**
 * Centralized price lookup — tất cả nơi cần income/driverFee
 * đều phải đi qua đây để đảm bảo tham chiếu bảng giá hiện tại.
 *
 * Logic:
 *  • Nếu trip.route trùng tên route trong bảng giá → dùng giá bảng giá (live)
 *  • Nếu không trùng (route tùy chỉnh "Khác") → dùng giá lưu trong Trip record
 */
object PriceLookup {

    private const val PREF_PRICE_DATA = "PRICE_DATA_JSON"

    data class RoutePricing(
        val name: String,
        val driverFee: Double,
        val income: Double
    )

    /** Load toàn bộ bảng giá từ SharedPreferences */
    fun loadAllRoutes(sharedPref: SharedPreferences): List<RoutePricing> {
        val jsonData = sharedPref.getString(PREF_PRICE_DATA, "[]") ?: "[]"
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

    /** Tìm pricing cho 1 route cụ thể (case-insensitive) */
    fun findRoute(routeName: String, sharedPref: SharedPreferences): RoutePricing? {
        return loadAllRoutes(sharedPref).firstOrNull {
            it.name.equals(routeName.trim(), ignoreCase = true)
        }
    }

    /**
     * Trả income thực tế cho trip:
     * - Nếu route match bảng giá → income bảng giá
     * - Nếu không match → income lưu trong Trip
     */
    fun resolveIncome(trip: Trip, sharedPref: SharedPreferences): Double {
        // Ưu tiên sử dụng bảng giá theo tháng
        val monthlyIncome = MonthlyPriceLookup.resolveIncomeForTrip(trip, sharedPref)
        if (monthlyIncome > 0.0) {
            return monthlyIncome
        }
        
        // Fallback: sử dụng bảng giá global
        val pricing = findRoute(trip.route, sharedPref)
        return if (pricing != null && pricing.income > 0.0) {
            pricing.income
        } else {
            trip.income
        }
    }

    /**
     * Trả driver fee thực tế cho trip (TỔNG CHO CẢ CHUYẾN):
     * - Mỗi chuyến luôn phải trả 2 lần giá set (2 phần).
     * - Nếu route match bảng giá → pricing.driverFee * 2
     * - Nếu không match → revenue lưu trong Trip (đã được nhân đôi lúc lưu)
     */
    fun resolveDriverFee(trip: Trip, sharedPref: SharedPreferences): Double {
        // Ưu tiên sử dụng bảng giá theo tháng
        val monthlyFee = MonthlyPriceLookup.resolveDriverFeeForTrip(trip, sharedPref)
        if (monthlyFee > 0.0) {
            return monthlyFee
        }
        
        // Fallback: sử dụng bảng giá global
        val pricing = findRoute(trip.route, sharedPref)
        return if (pricing != null && pricing.driverFee > 0.0) {
            // Mỗi chuyến luôn trả 2 phần tiền tài xế (bất kể 1 hay 2 tài)
            pricing.driverFee * 2
        } else {
            trip.revenue
        }
    }

    /**
     * Trả số tiền THỰC NHẬN của MỖI tài xế:
     * - Nếu có 2 tài: Mỗi người nhận 1 phần (pricing.driverFee).
     * - Nếu có 1 tài: Người đó nhận 2 phần (pricing.driverFee * 2).
     */
    fun resolvePerDriverFee(trip: Trip, sharedPref: SharedPreferences): Double {
        // Ưu tiên sử dụng bảng giá theo tháng
        val monthlyPerDriverFee = MonthlyPriceLookup.resolvePerDriverFeeForTrip(trip, sharedPref)
        if (monthlyPerDriverFee > 0.0) {
            return monthlyPerDriverFee
        }
        
        // Fallback: tính từ bảng giá global
        val totalFee = resolveDriverFee(trip, sharedPref)
        val hasDriver2 = !CurrencyUtils.isNullOrBlankOrNullString(trip.driverName2)
        return if (hasDriver2) {
            totalFee / 2.0
        } else {
            totalFee
        }
    }

    /**
     * Tiện ích: Convert income đã resolve về VND (sử dụng tỷ giá theo tháng)
     */
    fun resolveIncomeVnd(trip: Trip, sharedPref: SharedPreferences): Double {
        return MonthlyPriceLookup.convertToVndForMonth(
            resolveIncome(trip, sharedPref),
            trip.incomeCurrency,
            sharedPref,
            trip.month,
            trip.year
        )
    }

    /**
     * Tiện ích: Convert driverFee đã resolve (TỔNG) về VND (sử dụng tỷ giá theo tháng)
     */
    fun resolveDriverFeeVnd(trip: Trip, sharedPref: SharedPreferences): Double {
        return MonthlyPriceLookup.convertToVndForMonth(
            resolveDriverFee(trip, sharedPref),
            trip.driverFeeCurrency,
            sharedPref,
            trip.month,
            trip.year
        )
    }

    /**
     * Tiện ích: Convert số tiền MỖI tài xế nhận về VND (sử dụng tỷ giá theo tháng)
     */
    fun resolvePerDriverFeeVnd(trip: Trip, sharedPref: SharedPreferences): Double {
        return MonthlyPriceLookup.convertToVndForMonth(
            resolvePerDriverFee(trip, sharedPref),
            trip.driverFeeCurrency,
            sharedPref,
            trip.month,
            trip.year
        )
    }

    /**
     * Tổng chi phí VND cho 1 trip (dùng bảng giá cho driverFee và tỷ giá theo tháng)
     * KHÔNG BAO GỒM initialExpense theo yêu cầu (chỉ dùng để note).
     */
    fun resolveTotalCostVnd(trip: Trip, sharedPref: SharedPreferences): Double {
        return resolveDriverFeeVnd(trip, sharedPref) +
            MonthlyPriceLookup.convertToVndForMonth(trip.fuelCost, trip.fuelCurrency, sharedPref, trip.month, trip.year) +
            MonthlyPriceLookup.convertToVndForMonth(trip.repairCost, trip.repairCurrency, sharedPref, trip.month, trip.year) +
            MonthlyPriceLookup.convertToVndForMonth(trip.otherCost, trip.otherCurrency, sharedPref, trip.month, trip.year)
    }
}
