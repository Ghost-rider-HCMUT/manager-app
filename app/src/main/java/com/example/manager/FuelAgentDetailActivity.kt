package com.example.manager

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.lifecycleScope
import com.example.manager.data.AppDatabase
import com.example.manager.data.FuelHistory
import com.example.manager.data.Trip
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class FuelAgentDetailActivity : AppCompatActivity() {

    private lateinit var tvAgentName: TextView
    private lateinit var tvSummaryMonth: TextView
    private lateinit var tvSummaryTrips: TextView
    private lateinit var tvSummaryFuelCost: TextView
    private lateinit var fuelHistoryContainer: LinearLayout
    private lateinit var tvNoHistory: TextView

    private var agentName: String = ""
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fuel_agent_detail)

        val toolbar = findViewById<Toolbar>(R.id.toolbarAgentDetail)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        agentName = intent.getStringExtra("AGENT_NAME") ?: ""

        tvAgentName = findViewById(R.id.tvAgentName)
        tvSummaryMonth = findViewById(R.id.tvSummaryMonth)
        tvSummaryTrips = findViewById(R.id.tvSummaryTrips)
        tvSummaryFuelCost = findViewById(R.id.tvSummaryFuelCost)
        fuelHistoryContainer = findViewById(R.id.fuelHistoryContainer)
        tvNoHistory = findViewById(R.id.tvNoHistory)

        tvAgentName.text = "Đại lý: $agentName"

        loadAgentTrips()
    }

    private fun loadAgentTrips() {
        lifecycleScope.launch(Dispatchers.IO) {
            val trips = AppDatabase.getDatabase(this@FuelAgentDetailActivity)
                .tripDao()
                .getTripsByFuelAgent(agentName)

            withContext(Dispatchers.Main) {
                renderSummary(trips)
                renderTripHistory(trips)
            }
        }
    }

    private fun renderSummary(trips: List<Trip>) {
        if (trips.isEmpty()) {
            tvSummaryMonth.text = "Tháng: -"
            tvSummaryTrips.text = "Số chuyến: 0"
            tvSummaryFuelCost.text = "Tổng tiền xăng: 0"
            return
        }

        val monthSet = trips.map { Date(it.date) }.map { date ->
            val c = Calendar.getInstance().apply { time = date }
            String.format(Locale.getDefault(), "%02d/%04d", c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
        }.distinct()

        tvSummaryMonth.text = if (monthSet.size == 1) "Tháng: ${monthSet.first()}" else "Tháng: Nhiều tháng"
        tvSummaryTrips.text = "Số chuyến: ${trips.size}"
        val totalFuel = trips.sumOf { it.fuelCost }
        tvSummaryFuelCost.text = "Tổng tiền xăng: ${CurrencyUtils.formatAmount(totalFuel)}"
    }


    private fun renderTripHistory(trips: List<Trip>) {
        fuelHistoryContainer.removeAllViews()

        if (trips.isEmpty()) {
            tvNoHistory.visibility = View.VISIBLE
            return
        }

        tvNoHistory.visibility = View.GONE

        trips.forEach { trip ->
            val item = layoutInflater.inflate(R.layout.item_fuel_history, fuelHistoryContainer, false)
            val tvDate = item.findViewById<TextView>(R.id.tvFuelDate)
            val tvTruck = item.findViewById<TextView>(R.id.tvFuelTruck)
            val tvAmount = item.findViewById<TextView>(R.id.tvFuelAmount)

            tvDate.text = dateFormat.format(Date(trip.date))
            tvTruck.text = trip.truckName
            tvAmount.text = "${CurrencyUtils.formatAmount(trip.fuelCost)} ${trip.fuelCurrency}"

            // Không có hành động khi nhấn vào mục
            fuelHistoryContainer.addView(item)
        }
    }

    private fun showAddFuelEntryDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_fuel_history, null)
        val etTruck = dialogView.findViewById<TextInputEditText>(R.id.etTruckName)
        val etAmount = dialogView.findViewById<TextInputEditText>(R.id.etAmount)

        MaterialAlertDialogBuilder(this, R.style.ThemeOverlay_Manager_DriverDialog)
            .setTitle("Thêm lịch sử đổ xăng")
            .setView(dialogView)
            .setPositiveButton("LƯU") { _, _ ->
                val truck = etTruck.text.toString().trim()
                val amountText = etAmount.text.toString().trim()

                if (truck.isEmpty() || amountText.isEmpty()) {
                    Toast.makeText(this, "Nhập đủ xe và số tiền", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val amount = amountText.replace("[, ]", "").toDoubleOrNull()
                if (amount == null || amount <= 0.0) {
                    Toast.makeText(this, "Số tiền không hợp lệ", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                lifecycleScope.launch(Dispatchers.IO) {
                    AppDatabase.getDatabase(this@FuelAgentDetailActivity)
                        .fuelHistoryDao()
                        .insertHistory(
                            FuelHistory(
                                agentName = agentName,
                                truckName = truck,
                                date = Date().time,
                                amount = amount
                            )
                        )

                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@FuelAgentDetailActivity, "Đã thêm lịch sử đổ xăng", Toast.LENGTH_SHORT).show()
                        loadAgentTrips()
                    }
                }
            }
            .setNegativeButton("HỦY", null)
            .show()
    }
}
