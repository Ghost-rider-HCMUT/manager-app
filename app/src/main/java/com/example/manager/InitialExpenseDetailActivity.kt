package com.example.manager

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.AppDatabase
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class InitialExpenseDetailActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private var selectedMonth = Calendar.getInstance().get(Calendar.MONTH) + 1
    private var selectedYear = Calendar.getInstance().get(Calendar.YEAR)
    private lateinit var tvMonth: TextView
    private lateinit var tvTotalExpense: TextView
    private lateinit var rvExpenseList: RecyclerView
    private lateinit var btnPrevMonth: MaterialButton
    private lateinit var btnNextMonth: MaterialButton
    private lateinit var expenseAdapter: InitialExpenseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_initial_expense_detail)

        val targetMonth = intent.takeIf { it.hasExtra(EXTRA_TARGET_MONTH) }
            ?.getIntExtra(EXTRA_TARGET_MONTH, -1)
            ?.takeIf { it in 1..12 }
        val targetYear = intent.takeIf { it.hasExtra(EXTRA_TARGET_YEAR) }
            ?.getIntExtra(EXTRA_TARGET_YEAR, -1)
            ?.takeIf { it >= 1900 }
        if (targetMonth != null && targetYear != null) {
            selectedMonth = targetMonth
            selectedYear = targetYear
        }

        setupToolbar()
        initViews()
        setupMonthNavigation()
        loadExpenseData()
    }

    private fun setupToolbar() {
        val toolbar = findViewById<Toolbar>(R.id.toolbarInitialExpense)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
    }

    private fun initViews() {
        tvMonth = findViewById(R.id.tvExpenseMonth)
        tvTotalExpense = findViewById(R.id.tvTotalExpense)
        rvExpenseList = findViewById(R.id.rvExpenseList)
        btnPrevMonth = findViewById(R.id.btnPrevMonth)
        btnNextMonth = findViewById(R.id.btnNextMonth)

        rvExpenseList.layoutManager = LinearLayoutManager(this)
        expenseAdapter = InitialExpenseAdapter(mutableListOf())
        rvExpenseList.adapter = expenseAdapter

        updateMonthLabel()
    }

    private fun setupMonthNavigation() {
        btnPrevMonth.setOnClickListener {
            selectedMonth--
            if (selectedMonth < 1) {
                selectedMonth = 12
                selectedYear--
            }
            updateMonthLabel()
            loadExpenseData()
        }

        btnNextMonth.setOnClickListener {
            val nextMonth = if (selectedMonth == 12) 1 else selectedMonth + 1
            val nextYear = if (selectedMonth == 12) selectedYear + 1 else selectedYear
            
            if (MonthContext.isFuture(nextMonth, nextYear)) {
                return@setOnClickListener
            }
            
            selectedMonth++
            if (selectedMonth > 12) {
                selectedMonth = 1
                selectedYear++
            }
            updateMonthLabel()
            loadExpenseData()
        }
    }

    private fun updateMonthLabel() {
        tvMonth.text = String.format(Locale.getDefault(), "Tháng %02d/%d", selectedMonth, selectedYear)
        updateMonthNavigationState()
    }

    private fun updateMonthNavigationState() {
        val nextMonth = if (selectedMonth == 12) 1 else selectedMonth + 1
        val nextYear = if (selectedMonth == 12) selectedYear + 1 else selectedYear
        val canGoNext = !MonthContext.isFuture(nextMonth, nextYear)
        btnNextMonth.isEnabled = canGoNext
        btnNextMonth.alpha = if (canGoNext) 1f else 0.4f
    }

    private fun loadExpenseData() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
                // Efficient: query only the needed month instead of all trips
                val trucks = sharedPref.getStringSet("TRUCK_LIST", emptySet()).orEmpty()
                val allMonthTrips = mutableListOf<com.example.manager.data.Trip>()
                val db = AppDatabase.getDatabase(this@InitialExpenseDetailActivity)
                for (truck in trucks) {
                    allMonthTrips.addAll(db.tripDao().getTripsByMonth(truck, selectedMonth, selectedYear))
                }

                val filteredTrips = allMonthTrips
                    .filter { it.initialExpense > 0.0 }
                    .sortedBy { it.date }

                val totalExpense = filteredTrips.sumOf {
                    CurrencyUtils.convertToVndWithMonthlyRate(it.initialExpense, it.initialExpenseCurrency, sharedPref, it.month, it.year)
                }

                val displayItems = filteredTrips.map { trip ->
                    InitialExpenseItem(
                        date = trip.date,
                        truckName = trip.truckName,
                        driverName = trip.driverName,
                        driverName2 = CurrencyUtils.safeString(trip.driverName2),
                        amount = trip.initialExpense,
                        currency = trip.initialExpenseCurrency
                    )
                }

                withContext(Dispatchers.Main) {
                    tvTotalExpense.text = "Tổng phí ban đầu tháng: ${CurrencyUtils.formatAmount(totalExpense)} VND"
                    expenseAdapter.updateData(displayItems)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@InitialExpenseDetailActivity, "Lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    data class InitialExpenseItem(
        val date: Long,
        val truckName: String,
        val driverName: String,
        val driverName2: String = "",
        val amount: Double,
        val currency: String
    )
}
