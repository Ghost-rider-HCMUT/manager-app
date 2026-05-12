package com.example.manager

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.example.manager.data.AppDatabase
import com.example.manager.data.DriverStore
import com.example.manager.data.Trip
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Calendar

class TruckDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private lateinit var truckName: String
    private lateinit var tvCurrentMonth: TextView
    private lateinit var tvTripCount: TextView
    private lateinit var tvTotalRevenue: TextView
    private lateinit var tvTotalExpense: TextView
    private lateinit var tvNetProfit: TextView
    private lateinit var btnTruckPrevMonth: com.google.android.material.button.MaterialButton
    private lateinit var btnTruckNextMonth: com.google.android.material.button.MaterialButton
    private var selectedCalendar = Calendar.getInstance()
    private val TRUCK_PREF_KEY = "TRUCK_LIST"
    private val CURRENCY_OPTIONS = arrayOf("VND", "KIP", "THB")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_truck_detail)

        truckName = savedInstanceState?.getString("TRUCK_NAME").orEmpty()
        if (truckName.isBlank()) {
            truckName = intent.getStringExtra("TRUCK_NAME") ?: "N/A"
        }
        
        selectedCalendar = MonthContext.initializeCalendar(
            this,
            intent,
            EXTRA_TARGET_MONTH,
            EXTRA_TARGET_YEAR
        )

        val toolbar = findViewById<Toolbar>(R.id.toolbarDetail)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        findViewById<TextView>(R.id.tvDetailTruckName).text = truckName
        initSummaryViews()
        setupMonthNavigation()
        setupClickListeners()
        loadCurrentMonthSummary()
    }

    override fun onResume() {
        super.onResume()
        loadCurrentMonthSummary()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("TRUCK_NAME", truckName)
    }

    private fun initSummaryViews() {
        tvCurrentMonth = findViewById(R.id.tvTruckCurrentMonth)
        tvTripCount = findViewById(R.id.tvTruckTripCount)
        tvTotalRevenue = findViewById(R.id.tvTruckTotalRevenue)
        tvTotalExpense = findViewById(R.id.tvTruckTotalExpense)
        tvNetProfit = findViewById(R.id.tvTruckNetProfit)
        btnTruckPrevMonth = findViewById(R.id.btnTruckPrevMonth)
        btnTruckNextMonth = findViewById(R.id.btnTruckNextMonth)
    }

    private fun setupMonthNavigation() {
        btnTruckPrevMonth.setOnClickListener {
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, -1)
            loadCurrentMonthSummary()
        }

        btnTruckNextMonth.setOnClickListener {
            val currentMonth = selectedCalendar.get(Calendar.MONTH) + 1 // 1-12
            val currentYear = selectedCalendar.get(Calendar.YEAR)
            
            val nextMonth = if (currentMonth == 12) 1 else currentMonth + 1
            val nextYear = if (currentMonth == 12) currentYear + 1 else currentYear
            
            if (MonthContext.isFuture(nextMonth, nextYear)) {
                return@setOnClickListener
            }
            
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, 1)
            loadCurrentMonthSummary()
        }
    }

    private fun updateMonthNavigationState(month: Int, year: Int) {
        val nextMonth = if (month == 12) 1 else month + 1
        val nextYear = if (month == 12) year + 1 else year
        
        val canGoNext = !MonthContext.isFuture(nextMonth, nextYear)
        btnTruckNextMonth.isEnabled = canGoNext
        btnTruckNextMonth.alpha = if (canGoNext) 1f else 0.4f
    }

    private fun setupClickListeners() {
        // Thiết lập chuyến đi
        findViewById<MaterialCardView>(R.id.cardAddTrip).setOnClickListener {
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

        findViewById<MaterialCardView>(R.id.cardExportTruckCsv).setOnClickListener {
            exportTruckTripsPdf()
        }

        findViewById<MaterialCardView>(R.id.cardTripHistory).setOnClickListener {
            startActivity(Intent(this, MonthlyOverviewActivity::class.java).apply {
                putExtra("TRUCK_NAME", truckName)
                putExtra(MonthlyOverviewActivity.EXTRA_TARGET_MONTH, selectedCalendar.get(Calendar.MONTH) + 1)
                putExtra(MonthlyOverviewActivity.EXTRA_TARGET_YEAR, selectedCalendar.get(Calendar.YEAR))
            })
        }

        findViewById<MaterialCardView>(R.id.cardCurrencySetting).setOnClickListener {
            showCurrencyPicker()
        }
    }

    private fun hasRegisteredDrivers(): Boolean {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        return DriverStore.getDrivers(sharedPref).any { it.name.trim().isNotBlank() }
    }

    private fun loadCurrentMonthSummary() {
        if (isFinishing || isDestroyed) {
            return
        }

        val month = selectedCalendar.get(Calendar.MONTH) + 1
        val year = selectedCalendar.get(Calendar.YEAR)

        tvCurrentMonth.text = MonthContext.format(month, year)
        updateMonthNavigationState(month, year)

        lifecycleScope.launch {
            try {
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
                val db = AppDatabase.getDatabase(this@TruckDetailActivity)
                val trips = db.tripDao().getTripsByMonth(truckName, month, year)
                val additionalExpenses = db.additionalExpenseDao().getByTruckAndDebtMonth(truckName, month, year)

                // Check if activity is still alive before updating UI
                if (isFinishing || isDestroyed) {
                    return@launch
                }

                val totalIncomeVnd = trips.sumOf { trip ->
                    PriceLookup.resolveIncomeVnd(trip, sharedPref)
                }
                val totalCostVnd = trips.sumOf { trip ->
                    PriceLookup.resolveTotalCostVnd(trip, sharedPref)
                } + additionalExpenses.sumOf { expense ->
                    CurrencyUtils.convertToVndWithMonthlyRate(expense.amount, expense.currency, sharedPref, expense.debtMonth ?: (selectedCalendar.get(Calendar.MONTH) + 1), expense.debtYear ?: selectedCalendar.get(Calendar.YEAR))
                }
                val totalProfitVnd = totalIncomeVnd - totalCostVnd

                tvTripCount.text = "${trips.size} chuyến"
                tvTotalRevenue.text = "${CurrencyUtils.formatAmount(totalIncomeVnd)} VND"
                tvTotalExpense.text = "${CurrencyUtils.formatAmount(totalCostVnd)} VND"
                tvNetProfit.text = "${CurrencyUtils.formatAmount(totalProfitVnd)} VND"
                tvNetProfit.setTextColor(getColor(if (totalProfitVnd >= 0) R.color.income_green else R.color.expense_red))
            } catch (e: Exception) {
                if (!isFinishing && !isDestroyed) {
                    tvTripCount.text = "0 chuyến"
                    tvTotalRevenue.text = "0 VND"
                    tvTotalExpense.text = "0 VND"
                    tvNetProfit.text = "0 VND"
                }
            }
        }
    }

    private fun showCurrencyPicker() {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        val currentCurrency = sharedPref.getString("TRUCK_CURRENCY_$truckName", "VND") ?: "VND"
        val checkedIndex = CURRENCY_OPTIONS.indexOf(currentCurrency).takeIf { it >= 0 } ?: 0
        var selectedIndex = checkedIndex
        val adapter = ArrayAdapter(this, R.layout.item_currency_option_dialog, CURRENCY_OPTIONS)

        try {
            val dialog = MaterialAlertDialogBuilder(this)
                .setTitle("Tiền tệ mặc định")
                .setSingleChoiceItems(adapter, checkedIndex) { _, which ->
                    selectedIndex = which
                }
                .setPositiveButton("LƯU") { _, _ ->
                    try {
                        if (isFinishing || isDestroyed) {
                            return@setPositiveButton
                        }
                        val selected = CURRENCY_OPTIONS.getOrNull(selectedIndex) ?: "VND"
                        sharedPref.edit().putString("TRUCK_CURRENCY_$truckName", selected).apply()
                        Toast.makeText(this, "Đã lưu tiền tệ mặc định: $selected", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        if (!isFinishing && !isDestroyed) {
                            Toast.makeText(this, "Lỗi lưu tiền tệ: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .setNegativeButton("HỦY", null)
                .create()

            dialog.show()
            DialogColorizer.apply(dialog, this)
        } catch (e: Exception) {
            if (!isFinishing && !isDestroyed) {
                Toast.makeText(this, "Không mở được hộp chọn tiền tệ: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun exportTruckTripsPdf() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val allTrips = AppDatabase.getDatabase(this@TruckDetailActivity)
                    .tripDao().getAllTripsForTruck(truckName)

                val month = selectedCalendar.get(Calendar.MONTH) + 1
                val year = selectedCalendar.get(Calendar.YEAR)
                val trips = allTrips.filter { trip ->
                    val c = Calendar.getInstance().apply { timeInMillis = trip.date }
                    c.get(Calendar.MONTH) + 1 == month && c.get(Calendar.YEAR) == year
                }
                    .sortedBy { it.date }

                if (trips.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@TruckDetailActivity, "Tháng này chưa có chuyến để xuất", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val safeTruckName = truckName.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().replace(" ", "_")

                // Group files by month folder in Export History
                val monthFolder = File(getExternalFilesDir(null), "thang_$month")
                if (!monthFolder.exists() && !monthFolder.mkdirs()) {
                    throw IllegalStateException("Không thể tạo thư mục lưu báo cáo")
                }
                val fileName = "${safeTruckName}_${month}_${year}.pdf"
                val file = File(monthFolder, fileName)

                val additionalExpenseVnd = AppDatabase.getDatabase(this@TruckDetailActivity)
                    .additionalExpenseDao()
                    .getByTruckAndMonth(month = month, year = year, truckName = truckName)
                    .sumOf { CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE), month, year) }

                buildTripsPdf(file, trips, additionalExpenseVnd)

                withContext(Dispatchers.Main) {
                    val uri: Uri = FileProvider.getUriForFile(this@TruckDetailActivity, "com.example.manager.fileprovider", file)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Chia sẻ file PDF"))
                    Toast.makeText(this@TruckDetailActivity, "Xuất file thành công", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@TruckDetailActivity, "Xuất file lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun buildTripsPdf(file: File, trips: List<Trip>, additionalExpenseVnd: Double) {
        val document = PdfDocument()
        val pageWidth = 1240
        val pageHeight = 1754
        val margin = 56
        val rowHeight = 54
        val tableTopStart = 312
        val tableBottom = pageHeight - 72
        val tableWidth = pageWidth - (margin * 2)

        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 36f
            isFakeBoldText = true
        }
        val infoPaint = Paint().apply {
            color = Color.rgb(90, 90, 90)
            textSize = 18f
        }
        val headerPaint = Paint().apply {
            color = Color.rgb(30, 30, 30)
            textSize = 17f
            isFakeBoldText = true
        }
        val cellPaint = Paint().apply {
            color = Color.BLACK
            textSize = 15f
        }
        val linePaint = Paint().apply {
            color = Color.rgb(210, 210, 210)
            strokeWidth = 1f
        }
        val sectionPaint = Paint().apply {
            color = Color.rgb(247, 247, 247)
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(255, 245, 204)
        }
        val zebraPaint = Paint().apply {
            color = Color.rgb(251, 251, 251)
        }
        val footerPaint = Paint().apply {
            color = Color.rgb(110, 110, 110)
            textSize = 12f
        }

        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val formatter = NumberFormat.getInstance(Locale("vi", "VN"))
        val columns = listOf("Ngay", "Tai xe 1", "Tai xe 2", "Lo trinh", "Thu", "TX", "Ban dau", "Xang", "Sua", "Khac", "Tong chi")
        val colRatios = floatArrayOf(0.09f, 0.08f, 0.08f, 0.12f, 0.09f, 0.09f, 0.10f, 0.08f, 0.08f, 0.08f, 0.08f)
        val colWidths = IntArray(colRatios.size)
        var consumed = 0
        for (i in colRatios.indices) {
            if (i == colRatios.lastIndex) {
                colWidths[i] = tableWidth - consumed
            } else {
                colWidths[i] = (tableWidth * colRatios[i]).toInt()
                consumed += colWidths[i]
            }
        }

        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val sortedTrips = trips.sortedBy { it.date }
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        val totalIncome = sortedTrips.sumOf {
            PriceLookup.resolveIncomeVnd(it, sharedPref)
        }
        val totalDriverFee = sortedTrips.sumOf {
            PriceLookup.resolveDriverFeeVnd(it, sharedPref)
        }
        val totalInitialExpense = sortedTrips.sumOf {
            CurrencyUtils.convertToVndWithMonthlyRate(it.initialExpense, it.initialExpenseCurrency, sharedPref, it.month, it.year)
        }
        val totalFuel = sortedTrips.sumOf {
            CurrencyUtils.convertToVndWithMonthlyRate(it.fuelCost, it.fuelCurrency, sharedPref, it.month, it.year)
        }
        val totalRepair = sortedTrips.sumOf {
            CurrencyUtils.convertToVndWithMonthlyRate(it.repairCost, it.repairCurrency, sharedPref, it.month, it.year)
        }
        val totalOther = sortedTrips.sumOf {
            CurrencyUtils.convertToVndWithMonthlyRate(it.otherCost, it.otherCurrency, sharedPref, it.month, it.year)
        }
        val totalCost = sortedTrips.sumOf {
            PriceLookup.resolveTotalCostVnd(it, sharedPref)
        } + additionalExpenseVnd
        val totalProfit = totalIncome - totalCost

        var pageNumber = 1
        var tripIndex = 0

        while (tripIndex < sortedTrips.size) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            canvas.drawColor(Color.WHITE)
            canvas.drawRoundRect(
                margin.toFloat(),
                44f,
                (pageWidth - margin).toFloat(),
                254f,
                18f,
                18f,
                sectionPaint
            )

            canvas.drawText("BAO CAO CHUYEN XE", (margin + 20).toFloat(), 90f, titlePaint)
            canvas.drawText("Xe: $truckName", (margin + 20).toFloat(), 124f, infoPaint)
            canvas.drawText(
                "Ngay xuat: $generatedAt",
                (margin + 20).toFloat(),
                152f,
                infoPaint
            )
            canvas.drawText("Trang $pageNumber", (pageWidth - margin - 120).toFloat(), 90f, infoPaint)
            canvas.drawText("Tong thu: ${formatter.format(totalIncome)}", (margin + 20).toFloat(), 190f, infoPaint)
            canvas.drawText("Tong chi: ${formatter.format(totalCost)}", (margin + 390).toFloat(), 190f, infoPaint)
            canvas.drawText("Loi nhuan: ${formatter.format(totalProfit)}", (margin + 760).toFloat(), 190f, infoPaint)
            canvas.drawText("So chuyen: ${sortedTrips.size}", (margin + 20).toFloat(), 224f, infoPaint)
            canvas.drawText("TX: ${formatter.format(totalDriverFee)}", (margin + 180).toFloat(), 224f, infoPaint)
            canvas.drawText("Ban dau: ${formatter.format(totalInitialExpense)}", (margin + 360).toFloat(), 224f, infoPaint)
            canvas.drawText("Xang: ${formatter.format(totalFuel)}", (margin + 600).toFloat(), 224f, infoPaint)
            canvas.drawText("Sua: ${formatter.format(totalRepair)}", (margin + 760).toFloat(), 224f, infoPaint)
            canvas.drawText("Khac: ${formatter.format(totalOther)}", (margin + 920).toFloat(), 224f, infoPaint)
            canvas.drawText("Phat sinh: ${formatter.format(additionalExpenseVnd)}", (margin + 20).toFloat(), 248f, infoPaint)

            var x = margin.toFloat()
            var y = tableTopStart.toFloat()
            canvas.drawRoundRect(
                margin.toFloat(),
                y,
                (margin + tableWidth).toFloat(),
                y + 44f,
                10f,
                10f,
                headerBgPaint
            )

            val headerBaseline = y + 30f

            columns.forEachIndexed { i, title ->
                canvas.drawText(title, x + 6f, headerBaseline, headerPaint)
                x += colWidths[i]
            }

            y += 58f

            while (tripIndex < sortedTrips.size && y + rowHeight < tableBottom) {
                val trip = sortedTrips[tripIndex]
                if (tripIndex % 2 == 0) {
                    canvas.drawRect(
                        margin.toFloat(),
                        y - 22f,
                        (pageWidth - margin).toFloat(),
                        y + 26f,
                        zebraPaint
                    )
                }

                val incomeVnd = PriceLookup.resolveIncomeVnd(trip, sharedPref)
                val driverFeeVnd = PriceLookup.resolveDriverFeeVnd(trip, sharedPref)
                val initialExpenseVnd = CurrencyUtils.convertToVndWithMonthlyRate(trip.initialExpense, trip.initialExpenseCurrency, sharedPref, trip.month, trip.year)
                val fuelVnd = CurrencyUtils.convertToVndWithMonthlyRate(trip.fuelCost, trip.fuelCurrency, sharedPref, trip.month, trip.year)
                val repairVnd = CurrencyUtils.convertToVndWithMonthlyRate(trip.repairCost, trip.repairCurrency, sharedPref, trip.month, trip.year)
                val otherVnd = CurrencyUtils.convertToVndWithMonthlyRate(trip.otherCost, trip.otherCurrency, sharedPref, trip.month, trip.year)
                val costVnd = driverFeeVnd + fuelVnd + repairVnd + otherVnd

                val values = listOf(
                    dateFormat.format(Date(trip.date)),
                    trip.driverName,
                    trip.driverName2 ?: "",
                    trip.route,
                    formatter.format(incomeVnd),
                    formatter.format(driverFeeVnd),
                    formatter.format(initialExpenseVnd),
                    formatter.format(fuelVnd),
                    formatter.format(repairVnd),
                    formatter.format(otherVnd),
                    formatter.format(costVnd),
                )

                var cellX = margin.toFloat()
                values.forEachIndexed { i, value ->
                    val clipped = when {
                        i == 1 && value.length > 14 -> value.take(11) + "..."
                        i == 2 && value.length > 14 -> value.take(11) + "..."
                        i == 3 && value.length > 24 -> value.take(21) + "..."
                        else -> value
                    }

                    canvas.drawText(clipped, cellX + 6f, y, cellPaint)
                    cellX += colWidths[i]
                }

                canvas.drawLine(margin.toFloat(), y + 16f, (pageWidth - margin).toFloat(), y + 16f, linePaint)
                y += rowHeight
                tripIndex++
            }

            canvas.drawText(
                "Quan Ly Doi Xe - Bao cao chuyen",
                margin.toFloat(),
                (pageHeight - 36).toFloat(),
                footerPaint
            )

            document.finishPage(page)
            pageNumber++
        }

        file.outputStream().use { output ->
            document.writeTo(output)
        }
        document.close()
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        val deleteItem = menu?.add(0, 101, 0, "Xóa Xe")
        deleteItem?.setIcon(android.R.drawable.ic_menu_delete)
        deleteItem?.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 101) {
            confirmDeleteTruck()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun confirmDeleteTruck() {
        AlertDialog.Builder(this)
            .setTitle("Xác nhận xóa")
            .setMessage("Bạn có chắc chắn muốn xóa xe \"$truckName\" không? Toàn bộ dữ liệu của xe sẽ bị mất.")
            .setPositiveButton("XÓA NGAY") { _, _ ->
                deleteTruckFromSystem()
            }
            .setNegativeButton("HỦY", null)
            .show()
    }

    private fun deleteTruckFromSystem() {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        val currentTrucks = sharedPref.getStringSet(TRUCK_PREF_KEY, mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        
        if (currentTrucks.remove(truckName)) {
            sharedPref.edit()
                .putStringSet(TRUCK_PREF_KEY, currentTrucks)
                .remove("TRUCK_CURRENCY_$truckName")
                .apply()
            // Xóa cả trips và additional expenses của xe trong Room DB
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val db = AppDatabase.getDatabase(this@TruckDetailActivity)
                    db.tripDao().deleteTripsForTruck(truckName)
                    db.additionalExpenseDao().deleteByTruck(truckName)
                } catch (_: Exception) { /* best-effort cleanup */ }
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@TruckDetailActivity, "Đã xóa xe thành công!", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }
}