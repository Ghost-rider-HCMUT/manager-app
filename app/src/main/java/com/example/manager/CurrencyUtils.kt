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

    fun getKipToVndRate(sharedPref: SharedPreferences): Double {
        val stored = sharedPref.getFloat(PREF_RATE_KIP_TO_VND, DEFAULT_KIP_TO_VND.toFloat()).toDouble()
        return roundRate(stored)
    }

    fun getThbToVndRate(sharedPref: SharedPreferences): Double {
        val stored = sharedPref.getFloat(PREF_RATE_THB_TO_VND, DEFAULT_THB_TO_VND.toFloat()).toDouble()
        return roundRate(stored)
    }

    fun saveRates(sharedPref: SharedPreferences, kipToVnd: Double, thbToVnd: Double) {
        sharedPref.edit()
            .putFloat(PREF_RATE_KIP_TO_VND, kipToVnd.toFloat())
            .putFloat(PREF_RATE_THB_TO_VND, thbToVnd.toFloat())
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

    fun formatRate(rate: Double): String {
        return String.format(Locale.getDefault(), "%.2f", rate)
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

    private fun roundRate(value: Double): Double {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    private fun roundToUnit(value: Double): Double {
        return BigDecimal.valueOf(value).setScale(0, RoundingMode.HALF_UP).toDouble()
    }
}

