package com.example.manager

import android.content.Context
import android.util.Log
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.AppDatabase
import com.example.manager.data.DriverStore
import com.example.manager.data.Trip
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import java.util.*

class MonthlyOverviewActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "MonthlyOverview"
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private lateinit var tvMonth: TextView
    private lateinit var tvIncomeTotal: TextView
    private lateinit var tvExpenseTotal: TextView
    private lateinit var tvNetTotal: TextView
    private lateinit var rvTrips: RecyclerView
    private lateinit var btnPrevMonth: MaterialButton
    private lateinit var btnNextMonth: MaterialButton
    private lateinit var adapter: TripAdapter
    private lateinit var appSharedPref: android.content.SharedPreferences

    private var selectedCalendar = Calendar.getInstance()
    private lateinit var truckName: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_monthly_overview)

        appSharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        truckName = intent.getStringExtra("TRUCK_NAME") ?: ""
        val targetMonth = intent.takeIf { it.hasExtra(EXTRA_TARGET_MONTH) }
            ?.getIntExtra(EXTRA_TARGET_MONTH, -1)
            ?.takeIf { it in 1..12 }
        val targetYear = intent.takeIf { it.hasExtra(EXTRA_TARGET_YEAR) }
            ?.getIntExtra(EXTRA_TARGET_YEAR, -1)
            ?.takeIf { it >= 1900 }

        if (targetMonth != null && targetYear != null) {
            selectedCalendar.set(Calendar.YEAR, targetYear)
            selectedCalendar.set(Calendar.MONTH, targetMonth - 1)
        }

        setupToolbar()
        initViews()
        loadMonthlyData()

        btnPrevMonth.setOnClickListener {
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, -1)
            loadMonthlyData()
        }
        btnNextMonth.setOnClickListener {
            val currentMonth = selectedCalendar.get(Calendar.MONTH) + 1 // 1-12
            val currentYear = selectedCalendar.get(Calendar.YEAR)
            
            val nextMonth = if (currentMonth == 12) 1 else currentMonth + 1
            val nextYear = if (currentMonth == 12) currentYear + 1 else currentYear
            
            if (MonthContext.isFuture(nextMonth, nextYear)) {
                return@setOnClickListener
            }
            
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, 1)
            loadMonthlyData()
        }

        findViewById<View>(R.id.fabAddTrip).setOnClickListener {
            if (!hasRegisteredDrivers()) {
                startActivity(Intent(this, DriverManagementActivity::class.java).apply {
                    putExtra(DriverManagementActivity.EXTRA_OPEN_ADD_DIALOG, true)
                })
                Toast.makeText(this, "Chưa có tài xế. Vui lòng thêm tài xế trước khi tạo chuyến.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val intent = Intent(this, AddTripActivity::class.java)
            intent.putExtra("TRUCK_NAME", truckName)
            intent.putExtra(AddTripActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
            intent.putExtra(AddTripActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            startActivity(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        loadMonthlyData()
    }

    private fun setupToolbar() {
        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbarOverview)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        supportActionBar?.title = "Chi tiết xe: $truckName"
    }

    private fun initViews() {
        tvMonth = findViewById(R.id.tvCurrentMonth)
        tvIncomeTotal = findViewById(R.id.tvTotalRevenue)
        tvExpenseTotal = findViewById(R.id.tvTotalExpense)
        tvNetTotal = findViewById(R.id.tvNetProfit)
        rvTrips = findViewById(R.id.rvTrips)
        btnPrevMonth = findViewById(R.id.btnOverviewPrevMonth)
        btnNextMonth = findViewById(R.id.btnOverviewNextMonth)

        adapter = TripAdapter(
            trips = emptyList(),
            appSharedPref = appSharedPref,
            onEdit = { trip -> openEditTrip(trip) },
            onDelete = { trip -> confirmDeleteTrip(trip) }
        )
        rvTrips.layoutManager = LinearLayoutManager(this)
        rvTrips.adapter = adapter
    }

    private fun openEditTrip(trip: Trip) {
        val intent = Intent(this, AddTripActivity::class.java)
        intent.putExtra("TRUCK_NAME", truckName)
        intent.putExtra("TRIP_ID", trip.id)
        intent.putExtra(AddTripActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
        intent.putExtra(AddTripActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
        startActivity(intent)
    }

    private fun loadMonthlyData() {
        val month = selectedCalendar.get(Calendar.MONTH) + 1
        val year = selectedCalendar.get(Calendar.YEAR)
        
        tvMonth.text = MonthContext.format(month, year)
        updateMonthNavigationState(month, year)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val trips = AppDatabase.getDatabase(this@MonthlyOverviewActivity)
                    .tripDao().getTripsByMonth(truckName, month, year)
                val additionalExpenses = AppDatabase.getDatabase(this@MonthlyOverviewActivity)
                    .additionalExpenseDao().getByTruckAndDebtMonth(truckName, month, year)

                withContext(Dispatchers.Main) {
                    adapter.updateData(trips)
                    calculateSummary(trips, additionalExpenses)
                }
            } catch (e: Exception) {
                Log.e(TAG, "loadMonthlyData failed", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MonthlyOverviewActivity, "Không tải được dữ liệu tháng", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun calculateSummary(
        trips: List<Trip>,
        additionalExpenses: List<com.example.manager.data.AdditionalExpense>
    ) {
        var totalIncome = 0.0
        var totalExpense = 0.0
        var netAmount = 0.0
        
        for (trip in trips) {
            val incomeVnd = PriceLookup.resolveIncomeVnd(trip, appSharedPref)
            val expenseVnd = PriceLookup.resolveTotalCostVnd(trip, appSharedPref)

            totalIncome += incomeVnd
            totalExpense += expenseVnd
            netAmount += (incomeVnd - expenseVnd)
        }

        val additionalExpenseVnd = additionalExpenses.sumOf {
            CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, appSharedPref, it.debtMonth ?: (selectedCalendar.get(Calendar.MONTH) + 1), it.debtYear ?: selectedCalendar.get(Calendar.YEAR))
        }
        totalExpense += additionalExpenseVnd
        netAmount -= additionalExpenseVnd

        tvIncomeTotal.text = "${CurrencyUtils.formatAmount(totalIncome)} VND"
        tvExpenseTotal.text = "${CurrencyUtils.formatAmount(totalExpense)} VND"
        tvNetTotal.text = "${CurrencyUtils.formatAmount(netAmount)} VND"
        tvNetTotal.setTextColor(getColor(if (netAmount >= 0) R.color.income_green else R.color.expense_red))
    }

    private fun updateMonthNavigationState(month: Int, year: Int) {
        val canGoNext = !MonthContext.isFuture(month + 1, year)
        btnNextMonth.isEnabled = canGoNext
        btnNextMonth.alpha = if (canGoNext) 1f else 0.4f
    }

    private fun confirmDeleteTrip(trip: Trip) {
        AlertDialog.Builder(this)
            .setTitle("Xác nhận xóa")
            .setMessage("Bạn có chắc chắn muốn xóa chuyến đi này?")
            .setPositiveButton("XÓA") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    AppDatabase.getDatabase(this@MonthlyOverviewActivity).tripDao().deleteTrip(trip)
                    withContext(Dispatchers.Main) { loadMonthlyData() }
                }
            }
            .setNegativeButton("HỦY", null)
            .show()
    }

    private fun hasRegisteredDrivers(): Boolean {
        return DriverStore.getDrivers(appSharedPref).any { it.name.trim().isNotBlank() }
    }
}
