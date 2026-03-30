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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREF_FIRST_IMPORT_PROMPT_DONE = "FIRST_IMPORT_PROMPT_DONE"
    }

    private lateinit var tvTotalBalance: TextView
    private lateinit var tvSummaryMonth: TextView
    private lateinit var btnSummarySelectMonth: MaterialButton
    private val selectedCalendar = Calendar.getInstance()

    private val firstLaunchImportPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runFirstLaunchImport(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvTotalBalance = findViewById(R.id.tvTotalBalance)
        tvSummaryMonth = findViewById(R.id.tvSummaryMonth)
        btnSummarySelectMonth = findViewById(R.id.btnSummarySelectMonth)

        btnSummarySelectMonth.setOnClickListener {
            showMonthPicker()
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
            startActivity(Intent(this, InitialExpenseDetailActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.cardAdditionalExpense).setOnClickListener {
            startActivity(Intent(this, AdditionalExpenseActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.cardFuelManagement).setOnClickListener {
            startActivity(Intent(this, FuelManagementActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.cardPriceSettings).setOnClickListener {
            startActivity(Intent(this, PriceManagementActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.cardDriverSettings).setOnClickListener {
            startActivity(Intent(this, DriverManagementActivity::class.java))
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
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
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
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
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

    private fun loadOwnerProfitSummary() {
        val month = selectedCalendar.get(Calendar.MONTH) + 1
        val year = selectedCalendar.get(Calendar.YEAR)
        tvSummaryMonth.text = String.format(Locale.getDefault(), "Tháng %02d / %d", month, year)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
                val db = AppDatabase.getDatabase(this@MainActivity)
                val trips = db.tripDao().getAllTrips()
                val monthTrips = trips.filter { it.month == month && it.year == year }
                val monthAdditionalExpenses = db.additionalExpenseDao().getByMonth(month, year)

                val totalProfitVnd = monthTrips.sumOf { trip ->
                    val incomeVnd = PriceLookup.resolveIncomeVnd(trip, sharedPref)
                    val costVnd = PriceLookup.resolveTotalCostVnd(trip, sharedPref)
                    incomeVnd - costVnd
                } - monthAdditionalExpenses.sumOf {
                    CurrencyUtils.convertToVnd(it.amount, it.currency, sharedPref)
                }

                withContext(Dispatchers.Main) {
                    tvTotalBalance.text = "${CurrencyUtils.formatAmount(totalProfitVnd)} VND"
                    tvTotalBalance.setTextColor(
                        getColor(if (totalProfitVnd >= 0) R.color.income_green else R.color.expense_red)
                    )
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    tvTotalBalance.text = "0 VND"
                }
            }
        }
    }

    private fun showMonthPicker() {
        val options = mutableListOf<Pair<String, Calendar>>()
        val formatter = SimpleDateFormat("MM/yyyy", Locale.getDefault())
        val current = Calendar.getInstance()

        for (offset in -24..24) {
            val cal = (current.clone() as Calendar).apply { add(Calendar.MONTH, offset) }
            options.add("Tháng ${formatter.format(cal.time)}" to cal)
        }

        val selectedMonth = selectedCalendar.get(Calendar.MONTH)
        val selectedYear = selectedCalendar.get(Calendar.YEAR)
        val checkedIndex = options.indexOfFirst {
            it.second.get(Calendar.MONTH) == selectedMonth &&
                it.second.get(Calendar.YEAR) == selectedYear
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Chọn tháng phân tích")
            .setSingleChoiceItems(options.map { it.first }.toTypedArray(), checkedIndex) { dialog, which ->
                val picked = options[which].second
                selectedCalendar.set(Calendar.YEAR, picked.get(Calendar.YEAR))
                selectedCalendar.set(Calendar.MONTH, picked.get(Calendar.MONTH))
                loadOwnerProfitSummary()
                dialog.dismiss()
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this)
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