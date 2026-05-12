package com.example.manager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.manager.data.AppDatabase
import com.example.manager.data.BackupManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREF_FIRST_IMPORT_PROMPT_DONE = "FIRST_IMPORT_PROMPT_DONE"
    }

    private lateinit var tvTotalBalance: TextView
    private lateinit var tvTotalIncome: TextView
    private lateinit var tvTotalExpense: TextView
    private lateinit var tvSummaryMonth: TextView
    private lateinit var btnSummaryPrevMonth: MaterialButton
    private lateinit var btnSummaryNextMonth: MaterialButton
    private val selectedCalendar = Calendar.getInstance()
    private lateinit var sharedPref: android.content.SharedPreferences

    private val firstLaunchImportPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runFirstLaunchImport(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)

        // Restore selected month from SharedPreferences (persists across activity transitions)
        val savedMonthYear = MonthContext.getSelectedMonth(this)
        selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
        selectedCalendar.set(Calendar.YEAR, savedMonthYear.year)
        selectedCalendar.set(Calendar.MONTH, savedMonthYear.month - 1)

        tvTotalBalance = findViewById(R.id.tvTotalBalance)
        tvTotalIncome = findViewById(R.id.tvTotalIncome)
        tvTotalExpense = findViewById(R.id.tvTotalExpense)
        tvSummaryMonth = findViewById(R.id.tvSummaryMonth)
        btnSummaryPrevMonth = findViewById(R.id.btnSummaryPrevMonth)
        btnSummaryNextMonth = findViewById(R.id.btnSummaryNextMonth)

        btnSummaryPrevMonth.setOnClickListener {
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, -1)
            saveSelectedMonth()
            loadOwnerProfitSummary()
        }
        btnSummaryNextMonth.setOnClickListener {
            // Calculate what the next month would be
            val currentMonth = selectedCalendar.get(Calendar.MONTH) + 1 // 1-12
            val currentYear = selectedCalendar.get(Calendar.YEAR)
            
            val nextMonth = if (currentMonth == 12) 1 else currentMonth + 1
            val nextYear = if (currentMonth == 12) currentYear + 1 else currentYear
            
            // Allow navigation up to and including current month
            if (MonthContext.isFuture(nextMonth, nextYear)) {
                return@setOnClickListener
            }
            
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, 1)
            saveSelectedMonth()
            loadOwnerProfitSummary()
        }

        findViewById<MaterialCardView>(R.id.cardTruckManagement).setOnClickListener {
            startActivity(Intent(this, TruckManagementActivity::class.java).apply {
                putExtra(TruckDetailActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
                putExtra(TruckDetailActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            })
        }

        findViewById<MaterialCardView>(R.id.cardRevenueReport).setOnClickListener {
            startActivity(Intent(this, RevenueReportActivity::class.java).apply {
                putExtra(RevenueReportActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
                putExtra(RevenueReportActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            })
        }

        findViewById<MaterialCardView>(R.id.cardInitialExpense).setOnClickListener {
            startActivity(Intent(this, InitialExpenseDetailActivity::class.java).apply {
                putExtra(InitialExpenseDetailActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
                putExtra(InitialExpenseDetailActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            })
        }

        findViewById<MaterialCardView>(R.id.cardAdditionalExpense).setOnClickListener {
            startActivity(Intent(this, AdditionalExpenseActivity::class.java).apply {
                putExtra(AdditionalExpenseActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
                putExtra(AdditionalExpenseActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            })
        }

        findViewById<MaterialCardView>(R.id.cardFuelManagement).setOnClickListener {
            startActivity(Intent(this, FuelManagementActivity::class.java).apply {
                putExtra(FuelManagementActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
                putExtra(FuelManagementActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            })
        }

        findViewById<MaterialCardView>(R.id.cardPriceSettings).setOnClickListener {
            startActivity(Intent(this, MonthlyPriceManagementActivity::class.java).apply {
                putExtra(MonthlyPriceManagementActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
                putExtra(MonthlyPriceManagementActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            })
        }

        findViewById<MaterialCardView>(R.id.cardDriverSettings).setOnClickListener {
            startActivity(Intent(this, DriverManagementActivity::class.java).apply {
                putExtra(DriverManagementActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
                putExtra(DriverManagementActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            })
        }

        // Mở Kho lưu trữ file
        findViewById<ImageView>(R.id.ivExportHistory).setOnClickListener {
            startActivity(Intent(this, ExportHistoryActivity::class.java))
        }

        // Clear all data with PIN verification
        findViewById<ImageView>(R.id.ivClearData).setOnClickListener {
            showClearDataDialog()
        }

        maybeShowFirstLaunchImportPrompt()
    }

    private fun saveSelectedMonth() {
        MonthContext.saveSelectedMonth(
            this,
            selectedCalendar.get(Calendar.MONTH) + 1,
            selectedCalendar.get(Calendar.YEAR)
        )
    }

    private fun showClearDataDialog() {
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "Mã PIN"
            setPadding(48, 32, 48, 32)
            setTextColor(getColor(R.color.white))
            setHintTextColor(getColor(R.color.text_secondary))
            backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.primary_gold))
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("XÓA TẤT CẢ DỮ LIỆU")
            .setMessage("Nhập mã PIN để xác nhận xóa tất cả dữ liệu (không thể hoàn tác)")
            .setView(input)
            .setPositiveButton("XÁC NHẬN") { _, _ ->
                val pinInput = input.text.toString()
                val savedPin = sharedPref.getString("SAVED_PIN", null)

                if (CurrencyUtils.hashPin(pinInput) == savedPin && pinInput.isNotEmpty()) {
                    clearAllData()
                } else {
                    Toast.makeText(this, "Mã PIN không đúng", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.setOnDismissListener {
            input.text.clear()
        }

        dialog.show()
        DialogColorizer.apply(dialog, this, positiveColor = R.color.expense_red)
    }

    private fun clearAllData() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // Clear database - clear all trips
                val database = AppDatabase.getDatabase(this@MainActivity)
                database.tripDao().deleteAllTrips()
                database.additionalExpenseDao().deleteAll()

                // Clear SharedPreferences on IO thread for performance
                sharedPref.edit().clear().apply()

                // Switch back to Main for UI
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Đã xóa tất cả dữ liệu!", Toast.LENGTH_SHORT).show()

                    // Return to PinActivity
                    startActivity(Intent(this@MainActivity, PinActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                    })
                    finish()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Xóa thất bại: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadOwnerProfitSummary()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // No longer needed as we save to SharedPreferences
    }

    private fun loadOwnerProfitSummary() {
        val month = selectedCalendar.get(Calendar.MONTH) + 1
        val year = selectedCalendar.get(Calendar.YEAR)
        tvSummaryMonth.text = MonthContext.format(month, year)
        updateMonthNavigationState(month, year)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val db = AppDatabase.getDatabase(this@MainActivity)
                val trips = db.tripDao().getAllTrips()
                val monthTrips = trips.filter { it.month == month && it.year == year }
                val monthAdditionalExpenses = db.additionalExpenseDao().getByDebtMonth(month, year)

                val totalIncomeVnd = monthTrips.sumOf { trip ->
                    PriceLookup.resolveIncomeVnd(trip, sharedPref)
                }
                val totalExpenseVnd = monthTrips.sumOf { trip ->
                    PriceLookup.resolveTotalCostVnd(trip, sharedPref)
                } + monthAdditionalExpenses.sumOf {
                    CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, sharedPref, it.debtMonth ?: selectedCalendar.get(Calendar.MONTH) + 1, it.debtYear ?: selectedCalendar.get(Calendar.YEAR))
                }
                val totalProfitVnd = totalIncomeVnd - totalExpenseVnd

                withContext(Dispatchers.Main) {
                    tvTotalIncome.text = "${CurrencyUtils.formatAmount(totalIncomeVnd)} VND"
                    tvTotalExpense.text = "${CurrencyUtils.formatAmount(totalExpenseVnd)} VND"
                    tvTotalBalance.text = "${CurrencyUtils.formatAmount(totalProfitVnd)} VND"
                    tvTotalBalance.setTextColor(
                        getColor(if (totalProfitVnd >= 0) R.color.income_green else R.color.expense_red)
                    )
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    tvTotalIncome.text = "0 VND"
                    tvTotalExpense.text = "0 VND"
                    tvTotalBalance.text = "0 VND"
                }
            }
        }
    }

    private fun updateMonthNavigationState(month: Int, year: Int) {
        // Calculate next month
        val nextMonth = if (month == 12) 1 else month + 1
        val nextYear = if (month == 12) year + 1 else year
        
        val canGoNext = !MonthContext.isFuture(nextMonth, nextYear)
        btnSummaryNextMonth.isEnabled = canGoNext
        btnSummaryNextMonth.alpha = if (canGoNext) 1f else 0.4f
    }

    private fun maybeShowFirstLaunchImportPrompt() {
        val prefs = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(PREF_FIRST_IMPORT_PROMPT_DONE, false)) {
            return
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Khôi phục dữ liệu cũ?")
            .setMessage("Lần đầu mở app trên máy này. Bạn có muốn import dữ liệu backup ngay bây giờ không?")
            .setPositiveButton("KHÔI PHỤC") { _, _ ->
                firstLaunchImportPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
            .setNegativeButton("ĐỂ SAU") { _, _ ->
                prefs.edit().putBoolean(PREF_FIRST_IMPORT_PROMPT_DONE, true).apply()
            }
            .setCancelable(false)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun runFirstLaunchImport(uri: Uri) {
        val prefs = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val hasData = BackupManager.hasAnyBusinessData(this@MainActivity)
                if (hasData) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@MainActivity,
                            "Chỉ cho import khi chưa có dữ liệu.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    return@launch
                }

                BackupManager.importFromUri(this@MainActivity, uri, overwriteExisting = true)
                prefs.edit().putBoolean(PREF_FIRST_IMPORT_PROMPT_DONE, true).apply()
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Khôi phục dữ liệu thành công", Toast.LENGTH_LONG).show()
                    loadOwnerProfitSummary()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Import lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                    maybeShowFirstLaunchImportPrompt()
                }
            }
        }
    }

}