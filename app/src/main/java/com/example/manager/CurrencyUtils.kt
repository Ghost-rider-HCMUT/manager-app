package com.example.manager

import android.content.SharedPreferences
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object CurrencyUtils {
    const val PREFS_NAME = "AppPrefs"
    const val PREF_RATE_KIP_TO_VND = "RATE_KIP_TO_VND"
    const val PREF_RATE_THB_TO_VND = "RATE_THB_TO_VND"
    const val PREF_GLOBAL_CURRENCY = "APP_DEFAULT_CURRENCY"
    val CURRENCIES = listOf("VND", "KIP", "THB")

    // Set mặc định là 0.0 theo yêu cầu người dùng
    private const val DEFAULT_KIP_TO_VND = 0.0
    private const val DEFAULT_THB_TO_VND = 0.0

    /**
     * Kiểm tra xem string có phải là null/empty/blank hoặc "null" string không
     */
    fun isNullOrBlankOrNullString(value: String?): Boolean {
        return value.isNullOrBlank() || value == "null"
    }

    /**
     * Trả về string an toàn, thay thế null/"null" bằng empty string
     */
    fun safeString(value: String?): String {
        return if (isNullOrBlankOrNullString(value)) "" else value!!
    }

    fun getKipToVndRate(sharedPref: SharedPreferences): Double {
        // Ưu tiên đọc từ String trước (chính xác hơn Float)
        val stored = try {
            val strVal = sharedPref.getString("STR_$PREF_RATE_KIP_TO_VND", null)
            if (strVal != null) {
                strVal.toDoubleOrNull() ?: DEFAULT_KIP_TO_VND
            } else {
                // Fallback: đọc từ Float cũ
                try {
                    sharedPref.getFloat(PREF_RATE_KIP_TO_VND, DEFAULT_KIP_TO_VND.toFloat()).toDouble()
                } catch (e: ClassCastException) {
                    sharedPref.getString(PREF_RATE_KIP_TO_VND, DEFAULT_KIP_TO_VND.toString())?.toDoubleOrNull() ?: DEFAULT_KIP_TO_VND
                }
            }
        } catch (_: Exception) {
            DEFAULT_KIP_TO_VND
        }
        return roundRate(stored)
    }

    fun getThbToVndRate(sharedPref: SharedPreferences): Double {
        // Ưu tiên đọc từ String trước (chính xác hơn Float)
        val stored = try {
            val strVal = sharedPref.getString("STR_$PREF_RATE_THB_TO_VND", null)
            if (strVal != null) {
                strVal.toDoubleOrNull() ?: DEFAULT_THB_TO_VND
            } else {
                // Fallback: đọc từ Float cũ
                try {
                    sharedPref.getFloat(PREF_RATE_THB_TO_VND, DEFAULT_THB_TO_VND.toFloat()).toDouble()
                } catch (e: ClassCastException) {
                    sharedPref.getString(PREF_RATE_THB_TO_VND, DEFAULT_THB_TO_VND.toString())?.toDoubleOrNull() ?: DEFAULT_THB_TO_VND
                }
            }
        } catch (_: Exception) {
            DEFAULT_THB_TO_VND
        }
        return roundRate(stored)
    }

    fun saveRates(sharedPref: SharedPreferences, kipToVnd: Double, thbToVnd: Double) {
        val roundedKip = roundRate(kipToVnd)
        val roundedThb = roundRate(thbToVnd)
        sharedPref.edit()
            // Lưu bằng String để tránh mất precision (Float chỉ có ~6-7 digits)
            .putString("STR_$PREF_RATE_KIP_TO_VND", roundedKip.toString())
            .putString("STR_$PREF_RATE_THB_TO_VND", roundedThb.toString())
            // Vẫn lưu Float cho backward compat, nhưng logic đọc ưu tiên String
            .putFloat(PREF_RATE_KIP_TO_VND, roundedKip.toFloat())
            .putFloat(PREF_RATE_THB_TO_VND, roundedThb.toFloat())
            .commit()
    }

    fun convertToVnd(amount: Double, currency: String, sharedPref: SharedPreferences): Double {
        val converted = when (currency.uppercase()) {
            "KIP", "LAK" -> amount * getKipToVndRate(sharedPref)
            "THB" -> amount * getThbToVndRate(sharedPref)
            else -> amount
        }
        return roundToUnit(converted)
    }

    /** Format tỷ giá – 3 chữ số thập phân */
    fun formatRate(rate: Double): String {
        return String.format(Locale.getDefault(), "%.3f", roundRate(rate))
    }

    fun formatAmount(amount: Double): String {
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ' '
            decimalSeparator = '.'
        }
        val format = DecimalFormat("#,##0", symbols)
        return format.format(roundToUnit(amount))
    }

    fun parseAmountInput(raw: String?): Double {
        val normalized = raw.orEmpty().replace(" ", "").replace(",", "").trim()
        return normalized.toDoubleOrNull() ?: 0.0
    }

    /** Reusable TextWatcher — gắn vào bất kỳ EditText nào cần format tiền */
    fun applyAmountFormatWatcher(input: EditText) {
        input.addTextChangedListener(object : TextWatcher {
            private var isUpdating = false

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                if (isUpdating) return
                val digits = s?.toString().orEmpty().filter { it.isDigit() }
                if (digits.isEmpty()) return

                val formatted = formatAmount(digits.toDouble())
                if (formatted == s.toString()) return

                isUpdating = true
                input.setText(formatted)
                input.setSelection(formatted.length)
                isUpdating = false
            }
        })
    }

    /** Hash PIN bằng SHA-256 */
    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(pin.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    /** Làm tròn tỷ giá → 3 chữ số thập phân (fix bug trên một số máy Android) */
    fun roundRate(value: Double): Double {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).toDouble()
    }

    private fun roundToUnit(value: Double): Double {
        return BigDecimal.valueOf(value).setScale(0, RoundingMode.HALF_UP).toDouble()
    }
}
