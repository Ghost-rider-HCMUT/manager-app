package com.example.manager

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class PinActivity : AppCompatActivity() {

    companion object {
        private const val PIN_KEY = "SAVED_PIN"
        private const val PIN_HASHED_KEY = "PIN_IS_HASHED"
    }

    private var currentPin = ""
    private var savedPin: String? = null
    private var isSetupMode = false
    
    private lateinit var dots: List<View>
    private lateinit var tvInstruction: TextView


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pin)

        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        savedPin = sharedPref.getString(PIN_KEY, null)
        isSetupMode = savedPin == null

        tvInstruction = findViewById(R.id.tvInstruction)
        if (isSetupMode) {
            tvInstruction.text = "THIẾT LẬP MÃ PIN LẦN ĐẦU\n(Nhập 4 số bất kỳ để bảo mật)"
        } else {
            tvInstruction.text = "NHẬP MÃ PIN ĐỂ TIẾP TỤC"
        }

        dots = listOf(
            findViewById(R.id.dot1),
            findViewById(R.id.dot2),
            findViewById(R.id.dot3),
            findViewById(R.id.dot4)
        )

        val keypad = findViewById<GridLayout>(R.id.keypad)
        for (i in 0 until keypad.childCount) {
            val child = keypad.getChildAt(i)
            if (child is Button && child.id != R.id.btnDelete) {
                child.setOnClickListener {
                    onNumberTyped((child as Button).text.toString())
                }
            }
        }

        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            onDeleteClicked()
        }
    }

    private fun onNumberTyped(number: String) {
        if (currentPin.length < 4) {
            currentPin += number
            updateDots()

            if (currentPin.length == 4) {
                if (isSetupMode) {
                    saveNewPin(currentPin)
                } else {
                    verifyPin(currentPin)
                }
            }
        }
    }

    private fun onDeleteClicked() {
        if (currentPin.isNotEmpty()) {
            currentPin = currentPin.substring(0, currentPin.length - 1)
            updateDots()
        }
    }

    private fun updateDots() {
        for (i in dots.indices) {
            dots[i].isSelected = i < currentPin.length
        }
    }

    private fun saveNewPin(pin: String) {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        sharedPref.edit()
            .putString(PIN_KEY, CurrencyUtils.hashPin(pin))
            .putBoolean(PIN_HASHED_KEY, true)
            .apply()
        Toast.makeText(this, "Đã thiết lập mã PIN thành công!", Toast.LENGTH_SHORT).show()
        goToMainActivity()
    }

    private fun verifyPin(pin: String) {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        val isHashed = sharedPref.getBoolean(PIN_HASHED_KEY, false)
        val hashedInput = CurrencyUtils.hashPin(pin)

        val match = if (isHashed) {
            hashedInput == savedPin
        } else {
            // Backward compat: migrate plaintext PIN to hashed
            if (pin == savedPin) {
                sharedPref.edit()
                    .putString(PIN_KEY, hashedInput)
                    .putBoolean(PIN_HASHED_KEY, true)
                    .apply()
                true
            } else false
        }

        if (match) {
            Toast.makeText(this, "Chào mừng bạn quay trở lại!", Toast.LENGTH_SHORT).show()
            goToMainActivity()
        } else {
            Toast.makeText(this, "Mã PIN không đúng, vui lòng thử lại", Toast.LENGTH_SHORT).show()
            currentPin = ""
            updateDots()
        }
    }

    private fun goToMainActivity() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}