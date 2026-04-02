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
        val totalFee = resolveDriverFee(trip, sharedPref)
        val hasDriver2 = !CurrencyUtils.isNullOrBlankOrNullString(trip.driverName2)
        return if (hasDriver2) {
            totalFee / 2.0
        } else {
            totalFee
        }
    }

    /**
     * Tiện ích: Convert income đã resolve về VND
     */
    fun resolveIncomeVnd(trip: Trip, sharedPref: SharedPreferences): Double {
        return CurrencyUtils.convertToVnd(
            resolveIncome(trip, sharedPref),
            trip.incomeCurrency,
            sharedPref
        )
    }

    /**
     * Tiện ích: Convert driverFee đã resolve (TỔNG) về VND
     */
    fun resolveDriverFeeVnd(trip: Trip, sharedPref: SharedPreferences): Double {
        return CurrencyUtils.convertToVnd(
            resolveDriverFee(trip, sharedPref),
            trip.driverFeeCurrency,
            sharedPref
        )
    }

    /**
     * Tiện ích: Convert số tiền MỖI tài xế nhận về VND
     */
    fun resolvePerDriverFeeVnd(trip: Trip, sharedPref: SharedPreferences): Double {
        return CurrencyUtils.convertToVnd(
            resolvePerDriverFee(trip, sharedPref),
            trip.driverFeeCurrency,
            sharedPref
        )
    }

    /**
     * Tổng chi phí VND cho 1 trip (dùng bảng giá cho driverFee)
     * KHÔNG BAO GỒM initialExpense theo yêu cầu (chỉ dùng để note).
     */
    fun resolveTotalCostVnd(trip: Trip, sharedPref: SharedPreferences): Double {
        return resolveDriverFeeVnd(trip, sharedPref) +
            CurrencyUtils.convertToVnd(trip.fuelCost, trip.fuelCurrency, sharedPref) +
            CurrencyUtils.convertToVnd(trip.repairCost, trip.repairCurrency, sharedPref) +
            CurrencyUtils.convertToVnd(trip.otherCost, trip.otherCurrency, sharedPref)
    }
}
