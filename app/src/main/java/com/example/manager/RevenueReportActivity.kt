package com.example.manager

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.AdditionalExpense
import com.example.manager.data.AppDatabase
import com.example.manager.data.Trip
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class RevenueReportActivity : AppCompatActivity() {

    sealed class RevenueListItem {
        data class Header(val title: String) : RevenueListItem()
        data class Entry(
            val primary: String,
            val secondary: String,
            val amountVnd: Double,
            val amountLabel: String = "Thu về",
            val isExpense: Boolean = false
        ) : RevenueListItem()
    }

    companion object {
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private lateinit var tvRevenueMonth: TextView
    private lateinit var tvRevenueTotalTrips: TextView
    private lateinit var tvRevenueTotalIncome: TextView
    private lateinit var tvRevenueTotalAdditional: TextView
    private lateinit var tvRevenueNet: TextView
    private lateinit var btnRevenuePrevMonth: MaterialButton
    private lateinit var btnRevenueNextMonth: MaterialButton
    private lateinit var btnExportRevenueReport: MaterialButton
    private lateinit var btnSortByDay: MaterialButton
    private lateinit var btnSortByTruck: MaterialButton
    private lateinit var rvRevenue: RecyclerView

    private var selectedCalendar = Calendar.getInstance()
    private lateinit var appSharedPref: android.content.SharedPreferences

    private var monthTrips: List<Trip> = emptyList()
    private var monthAdditionalExpenses: List<AdditionalExpense> = emptyList()
    private var dayItems: List<RevenueListItem> = emptyList()
    private var truckItems: List<RevenueListItem> = emptyList()
    private var isDayMode = true

    private lateinit var sectionAdapter: RevenueSectionAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_revenue_report)

        appSharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)

        selectedCalendar = MonthContext.initializeCalendar(
            this,
            intent,
            EXTRA_TARGET_MONTH,
            EXTRA_TARGET_YEAR
        )

        setupToolbar()
        initViews()
        setupActions()
        loadRevenueData()
    }

    private fun setupToolbar() {
        val toolbar = findViewById<Toolbar>(R.id.toolbarRevenue)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
    }

    private fun initViews() {
        tvRevenueMonth = findViewById(R.id.tvRevenueMonth)
        tvRevenueTotalTrips = findViewById(R.id.tvRevenueTotalTrips)
        tvRevenueTotalIncome = findViewById(R.id.tvRevenueTotalIncome)
        tvRevenueTotalAdditional = findViewById(R.id.tvRevenueTotalAdditional)
        tvRevenueNet = findViewById(R.id.tvRevenueNet)
        btnRevenuePrevMonth = findViewById(R.id.btnRevenuePrevMonth)
        btnRevenueNextMonth = findViewById(R.id.btnRevenueNextMonth)
        btnExportRevenueReport = findViewById(R.id.btnExportRevenueReport)
        btnSortByDay = findViewById(R.id.btnSortByDay)
        btnSortByTruck = findViewById(R.id.btnSortByTruck)
        rvRevenue = findViewById(R.id.rvRevenue)

        sectionAdapter = RevenueSectionAdapter(emptyList())

        rvRevenue.layoutManager = LinearLayoutManager(this)
        rvRevenue.adapter = sectionAdapter
    }

    private fun setupActions() {
        btnRevenuePrevMonth.setOnClickListener {
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, -1)
            loadRevenueData()
        }
        btnRevenueNextMonth.setOnClickListener {
            val currentMonth = selectedCalendar.get(Calendar.MONTH) + 1 // 1-12
            val currentYear = selectedCalendar.get(Calendar.YEAR)
            
            val nextMonth = if (currentMonth == 12) 1 else currentMonth + 1
            val nextYear = if (currentMonth == 12) currentYear + 1 else currentYear
            
            if (MonthContext.isFuture(nextMonth, nextYear)) {
                return@setOnClickListener
            }
            
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, 1)
            loadRevenueData()
        }
        btnExportRevenueReport.setOnClickListener { exportRevenueReportPdf() }

        btnSortByDay.setOnClickListener {
            isDayMode = true
            applyModeUi()
        }
        btnSortByTruck.setOnClickListener {
            isDayMode = false
            applyModeUi()
        }
    }

    private fun applyModeUi() {
        if (isDayMode) {
            btnSortByDay.setTextColor(getColor(R.color.primary_gold))
            btnSortByDay.setStrokeColorResource(R.color.primary_gold)
            btnSortByTruck.setTextColor(getColor(R.color.text_secondary))
            btnSortByTruck.setStrokeColorResource(R.color.text_secondary)
            sectionAdapter.update(dayItems)
        } else {
            btnSortByTruck.setTextColor(getColor(R.color.primary_gold))
            btnSortByTruck.setStrokeColorResource(R.color.primary_gold)
            btnSortByDay.setTextColor(getColor(R.color.text_secondary))
            btnSortByDay.setStrokeColorResource(R.color.text_secondary)
            sectionAdapter.update(truckItems)
        }
    }

    private fun loadRevenueData() {
        val month = selectedCalendar.get(Calendar.MONTH) + 1
        val year = selectedCalendar.get(Calendar.YEAR)
        tvRevenueMonth.text = "Tháng ${MonthContext.format(month, year)}"
        updateMonthNavigationState(month, year)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val trips = AppDatabase.getDatabase(this@RevenueReportActivity)
                    .tripDao()
                    .getAllTripsByMonth(month, year)
                val additionalExpenses = AppDatabase.getDatabase(this@RevenueReportActivity)
                    .additionalExpenseDao()
                    .getByDebtMonth(month, year)

                val dayItemsBuilt = buildDayItems(trips)
                val truckItemsBuilt = buildTruckItems(trips)
                val totalTrips = trips.size
                val totalIncome = trips.sumOf {
                    PriceLookup.resolveIncomeVnd(it, appSharedPref)
                }
                val totalAdditional = additionalExpenses.sumOf {
                    CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, appSharedPref, it.debtMonth ?: (selectedCalendar.get(Calendar.MONTH) + 1), it.debtYear ?: selectedCalendar.get(Calendar.YEAR))
                }
                val net = totalIncome - totalAdditional

                withContext(Dispatchers.Main) {
                    monthTrips = trips
                    monthAdditionalExpenses = additionalExpenses
                    dayItems = dayItemsBuilt
                    truckItems = truckItemsBuilt
                    tvRevenueTotalTrips.text = "Tổng chuyến: $totalTrips"
                    tvRevenueTotalIncome.text = "Tổng thu về: ${CurrencyUtils.formatAmount(totalIncome)} VND"
                    tvRevenueTotalAdditional.text = "Phát sinh: ${CurrencyUtils.formatAmount(totalAdditional)} VND"
                    tvRevenueNet.text = "Thực nhận: ${CurrencyUtils.formatAmount(net)} VND"
                    tvRevenueNet.setTextColor(getColor(if (net >= 0) R.color.income_green else R.color.expense_red))
                    applyModeUi()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@RevenueReportActivity, "Không tải được dữ liệu doanh thu", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun updateMonthNavigationState(month: Int, year: Int) {
        val canGoNext = !MonthContext.isFuture(month + 1, year)
        btnRevenueNextMonth.isEnabled = canGoNext
        btnRevenueNextMonth.alpha = if (canGoNext) 1f else 0.4f
    }

    private fun buildDayItems(trips: List<Trip>): List<RevenueListItem> {
        val dayFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

        val grouped = trips.groupBy { trip ->
            Calendar.getInstance().apply {
                timeInMillis = trip.date
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }.toSortedMap(compareByDescending { it })

        val items = mutableListOf<RevenueListItem>()
        grouped.forEach { (dayStart, dayTrips) ->
            items.add(
                RevenueListItem.Header(
                    "${dayFmt.format(Date(dayStart))} (${dayTrips.size} chuyến)"
                )
            )

            dayTrips.sortedBy { it.truckName }.forEach { trip ->
                items.add(
                    RevenueListItem.Entry(
                        primary = "Biển số/xe: ${trip.truckName}",
                        secondary = "Tuyến: ${trip.route}",
                        amountVnd = PriceLookup.resolveIncomeVnd(trip, appSharedPref),
                        amountLabel = "Thu về",
                        isExpense = false
                    )
                )
            }
        }
        return items
    }

    private fun buildTruckItems(trips: List<Trip>): List<RevenueListItem> {
        val dayFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val grouped = trips.groupBy { it.truckName }
            .toList()
            .sortedByDescending { (_, rows) ->
                rows.sumOf { PriceLookup.resolveIncomeVnd(it, appSharedPref) }
            }

        val items = mutableListOf<RevenueListItem>()
        grouped.forEach { (truckName, truckTrips) ->
            items.add(
                RevenueListItem.Header(
                    "$truckName (${truckTrips.size} chuyến)"
                )
            )

            truckTrips.sortedByDescending { it.date }.forEach { trip ->
                items.add(
                    RevenueListItem.Entry(
                        primary = "Ngày: ${dayFmt.format(Date(trip.date))}",
                        secondary = "Tuyến: ${trip.route}",
                        amountVnd = PriceLookup.resolveIncomeVnd(trip, appSharedPref),
                        amountLabel = "Thu về",
                        isExpense = false
                    )
                )
            }
        }
        return items
    }

    @Suppress("unused")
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

        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Chọn tháng doanh thu")
            .setSingleChoiceItems(options.map { it.first }.toTypedArray(), checkedIndex) { dialog, which ->
                val picked = options[which].second
                selectedCalendar.set(Calendar.YEAR, picked.get(Calendar.YEAR))
                selectedCalendar.set(Calendar.MONTH, picked.get(Calendar.MONTH))
                loadRevenueData()
                dialog.dismiss()
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun exportRevenueReportPdf() {
        if (monthTrips.isEmpty() && monthAdditionalExpenses.isEmpty()) {
            Toast.makeText(this, "Không có dữ liệu để xuất", Toast.LENGTH_SHORT).show()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 12.dp(), 16.dp(), 6.dp())
        }

        val btnByDay = MaterialButton(this).apply {
            text = "Xuất theo ngày (1 file tổng hợp)"
            textSize = 16f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            isAllCaps = false
            setTextColor(getColor(R.color.rainbow_blue))
            backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.dark_bg))
            strokeWidth = 1.dp()
            setStrokeColorResource(R.color.rainbow_blue)
            insetTop = 0
            insetBottom = 0
            setPadding(14.dp(), 14.dp(), 14.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 10.dp()
            }
        }

        val btnByTruck = MaterialButton(this).apply {
            text = "Xuất theo xe (mỗi xe 1 file)"
            textSize = 16f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            isAllCaps = false
            setTextColor(getColor(R.color.rainbow_blue))
            backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.dark_bg))
            strokeWidth = 1.dp()
            setStrokeColorResource(R.color.rainbow_blue)
            insetTop = 0
            insetBottom = 0
            setPadding(14.dp(), 14.dp(), 14.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        container.addView(btnByDay)
        container.addView(btnByTruck)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Chọn chế độ xuất báo cáo")
            .setView(container)
            .setNegativeButton("HỦY", null)
            .create()

        btnByDay.setOnClickListener {
            dialog.dismiss()
            doExportByDay()
        }
        btnByTruck.setOnClickListener {
            dialog.dismiss()
            doExportByTruck()
        }

        dialog.show()
        dialog.window?.setBackgroundDrawable(ColorDrawable(getColor(R.color.dark_bg)))
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(getColor(R.color.rainbow_blue))
        dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)
            ?.setTextColor(getColor(R.color.rainbow_blue))
    }

    /** Xuất theo ngày – 1 file tổng hợp (giống cũ) */
    private fun doExportByDay() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val month = selectedCalendar.get(Calendar.MONTH) + 1
                val year = selectedCalendar.get(Calendar.YEAR)
                val monthFolder = File(getExternalFilesDir(null), "thang_$month")
                if (!monthFolder.exists() && !monthFolder.mkdirs()) {
                    throw IllegalStateException("Không thể tạo thư mục báo cáo")
                }

                val file = File(monthFolder, "Doanh_thu_${month}_${year}.pdf")
                buildRevenuePdf(file, monthTrips, monthAdditionalExpenses)

                withContext(Dispatchers.Main) {
                    val uri: Uri = FileProvider.getUriForFile(this@RevenueReportActivity, "com.example.manager.fileprovider", file)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo doanh thu"))
                    Toast.makeText(this@RevenueReportActivity, "Xuất báo cáo doanh thu thành công", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@RevenueReportActivity, "Xuất báo cáo lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /** Xuất theo xe – mỗi xe 1 file PDF riêng: xe_thuve_thang_nam.pdf */
    private fun doExportByTruck() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val month = selectedCalendar.get(Calendar.MONTH) + 1
                val year = selectedCalendar.get(Calendar.YEAR)
                val monthFolder = File(getExternalFilesDir(null), "thang_$month")
                if (!monthFolder.exists() && !monthFolder.mkdirs()) {
                    throw IllegalStateException("Không thể tạo thư mục báo cáo")
                }

                val truckGroups = monthTrips.groupBy { it.truckName }
                if (truckGroups.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@RevenueReportActivity, "Không có chuyến nào", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val createdFiles = mutableListOf<File>()

                for ((truckName, truckTrips) in truckGroups) {
                    val safeName = truckName.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().replace(" ", "_")
                    val fileName = "${safeName}_thu_ve_${month}_${year}.pdf"
                    val file = File(monthFolder, fileName)

                    val truckExpenses = monthAdditionalExpenses.filter { it.truckName == truckName }
                    buildRevenuePdf(file, truckTrips, truckExpenses, truckName)
                    createdFiles.add(file)
                }

                withContext(Dispatchers.Main) {
                    if (createdFiles.size == 1) {
                        val uri = FileProvider.getUriForFile(this@RevenueReportActivity, "com.example.manager.fileprovider", createdFiles.first())
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo xe"))
                    } else {
                        val uris = ArrayList<Uri>()
                        for (f in createdFiles) {
                            uris.add(FileProvider.getUriForFile(this@RevenueReportActivity, "com.example.manager.fileprovider", f))
                        }
                        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                            type = "application/pdf"
                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo theo xe"))
                    }
                    Toast.makeText(this@RevenueReportActivity, "Đã xuất ${createdFiles.size} file theo xe", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@RevenueReportActivity, "Lỗi xuất theo xe: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }


    private fun buildRevenuePdf(file: File, trips: List<Trip>, additionalExpenses: List<AdditionalExpense>, truckLabel: String? = null) {
        val document = PdfDocument()
        val pageWidth = 1240
        val pageHeight = 1754
        val margin = 56
        val contentWidth = pageWidth - margin * 2

        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 34f
            isFakeBoldText = true
        }
        val infoPaint = Paint().apply {
            color = Color.rgb(90, 90, 90)
            textSize = 18f
        }
        val sectionPaint = Paint().apply {
            color = Color.rgb(40, 40, 40)
            textSize = 20f
            isFakeBoldText = true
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
        val dayDividerPaint = Paint().apply {
            color = Color.rgb(120, 120, 120)
            strokeWidth = 3f
        }
        val headerBgPaint = Paint().apply { color = Color.rgb(255, 245, 204) }
        val zebraPaint = Paint().apply { color = Color.rgb(251, 251, 251) }

        val columns = listOf("Ngày", "Xe", "Chi tiết", "Số tiền (VND)")
        val colRatios = floatArrayOf(0.20f, 0.20f, 0.30f, 0.30f)
        val colWidths = IntArray(colRatios.size)
        var consumed = 0
        for (i in colRatios.indices) {
            if (i == colRatios.lastIndex) {
                colWidths[i] = contentWidth - consumed
            } else {
                colWidths[i] = (contentWidth * colRatios[i]).toInt()
                consumed += colWidths[i]
            }
        }

        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val dayLabelFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        fun dayKey(timeMillis: Long): String = dayLabelFormat.format(Date(timeMillis))

        data class IncomeRow(val date: Long, val truckName: String, val route: String, val amount: Double)
        data class ExpenseRow(val date: Long, val truckName: String, val reason: String, val amount: Double)

        val sortedTrips = trips.sortedBy { it.date }
        val incomeRows = sortedTrips.map {
            IncomeRow(
                date = it.date,
                truckName = it.truckName,
                route = it.route,
                amount = PriceLookup.resolveIncomeVnd(it, appSharedPref)
            )
        }
        val expenseRows = additionalExpenses.sortedBy { it.date }.map {
            ExpenseRow(
                date = it.date,
                truckName = it.truckName,
                reason = it.reason,
                amount = CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, appSharedPref, it.debtMonth ?: (selectedCalendar.get(Calendar.MONTH) + 1), it.debtYear ?: selectedCalendar.get(Calendar.YEAR))
            )
        }

        val totalTrips = sortedTrips.size
        val totalIncome = incomeRows.sumOf { it.amount }
        val totalAdditional = expenseRows.sumOf { it.amount }
        val net = totalIncome - totalAdditional

        var pageNumber = 1

        fun startPage(): Pair<PdfDocument.Page, android.graphics.Canvas> {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            val titleText = if (truckLabel != null) "DOANH THU XE: $truckLabel" else "BAO CAO DOANH THU THEO NGAY"
            canvas.drawText(titleText, margin.toFloat(), 90f, titlePaint)
            canvas.drawText("Ngay xuat: $generatedAt", margin.toFloat(), 126f, infoPaint)
            canvas.drawText("Tong chuyen: $totalTrips", margin.toFloat(), 156f, infoPaint)
            canvas.drawText("Tong thu: ${CurrencyUtils.formatAmount(totalIncome)} VND", margin.toFloat(), 186f, infoPaint)
            canvas.drawText("Tong phat sinh: ${CurrencyUtils.formatAmount(totalAdditional)} VND", margin.toFloat(), 214f, infoPaint)
            canvas.drawText("Thuc nhan: ${CurrencyUtils.formatAmount(net)} VND", (margin + 560).toFloat(), 214f, infoPaint)
            canvas.drawText("Trang $pageNumber", (pageWidth - margin - 120).toFloat(), 90f, infoPaint)
            return page to canvas
        }

        run {
            var index = 0
            while (index < maxOf(1, incomeRows.size)) {
                val (page, canvas) = startPage()
                var y = 250f

                canvas.drawText("BANG THU", margin.toFloat(), y - 10f, sectionPaint)
                canvas.drawRoundRect(
                    margin.toFloat(),
                    y,
                    (margin + contentWidth).toFloat(),
                    y + 44f,
                    10f,
                    10f,
                    headerBgPaint
                )

                var x = margin.toFloat()
                columns.forEachIndexed { i, title ->
                    val header = if (i == 2) "Tuyến" else title
                    canvas.drawText(header, x + 8f, y + 30f, headerPaint)
                    x += colWidths[i]
                }

                y += 58f

                if (incomeRows.isEmpty()) {
                    canvas.drawText("Không có dữ liệu thu", margin.toFloat() + 8f, y + 8f, cellPaint)
                    y += 54f
                } else {
                    while (index < incomeRows.size && y + 54f < pageHeight - 80) {
                        val row = incomeRows[index]
                        if (index % 2 == 0) {
                            canvas.drawRect(margin.toFloat(), y - 22f, (pageWidth - margin).toFloat(), y + 26f, zebraPaint)
                        }

                        val values = listOf(
                            dayKey(row.date),
                            row.truckName,
                            row.route,
                            CurrencyUtils.formatAmount(row.amount)
                        )

                        var cellX = margin.toFloat()
                        values.forEachIndexed { i, value ->
                            val clipped = when {
                                i == 1 && value.length > 20 -> value.take(17) + "..."
                                i == 2 && value.length > 30 -> value.take(27) + "..."
                                else -> value
                            }
                            canvas.drawText(clipped, cellX + 8f, y, cellPaint)
                            cellX += colWidths[i]
                        }

                        canvas.drawLine(margin.toFloat(), y + 16f, (pageWidth - margin).toFloat(), y + 16f, linePaint)

                        val currentDay = dayKey(row.date)
                        val nextDay = incomeRows.getOrNull(index + 1)?.let { dayKey(it.date) }
                        if (nextDay == null || nextDay != currentDay) {
                            canvas.drawLine(
                                margin.toFloat(),
                                y + 24f,
                                (pageWidth - margin).toFloat(),
                                y + 24f,
                                dayDividerPaint
                            )
                        }

                        y += 54f
                        index++
                    }
                }

                document.finishPage(page)
                pageNumber++

                if (incomeRows.isEmpty()) {
                    break
                }
            }
        }

        run {
            var index = 0
            while (index < maxOf(1, expenseRows.size)) {
                val (page, canvas) = startPage()
                var y = 250f

                canvas.drawText("BANG PHAT SINH", margin.toFloat(), y - 10f, sectionPaint)
                canvas.drawRoundRect(
                    margin.toFloat(),
                    y,
                    (margin + contentWidth).toFloat(),
                    y + 44f,
                    10f,
                    10f,
                    headerBgPaint
                )

                var x = margin.toFloat()
                columns.forEachIndexed { i, title ->
                    val header = if (i == 2) "Lý do" else title
                    canvas.drawText(header, x + 8f, y + 30f, headerPaint)
                    x += colWidths[i]
                }

                y += 58f

                if (expenseRows.isEmpty()) {
                    canvas.drawText("Không có dữ liệu phát sinh", margin.toFloat() + 8f, y + 8f, cellPaint)
                    y += 54f
                } else {
                    while (index < expenseRows.size && y + 54f < pageHeight - 80) {
                        val row = expenseRows[index]
                        if (index % 2 == 0) {
                            canvas.drawRect(margin.toFloat(), y - 22f, (pageWidth - margin).toFloat(), y + 26f, zebraPaint)
                        }

                        val values = listOf(
                            dayKey(row.date),
                            row.truckName,
                            row.reason,
                            "-${CurrencyUtils.formatAmount(row.amount)}"
                        )

                        var cellX = margin.toFloat()
                        values.forEachIndexed { i, value ->
                            val clipped = when {
                                i == 1 && value.length > 20 -> value.take(17) + "..."
                                i == 2 && value.length > 30 -> value.take(27) + "..."
                                else -> value
                            }
                            canvas.drawText(clipped, cellX + 8f, y, cellPaint)
                            cellX += colWidths[i]
                        }

                        canvas.drawLine(margin.toFloat(), y + 16f, (pageWidth - margin).toFloat(), y + 16f, linePaint)

                        val currentDay = dayKey(row.date)
                        val nextDay = expenseRows.getOrNull(index + 1)?.let { dayKey(it.date) }
                        if (nextDay == null || nextDay != currentDay) {
                            canvas.drawLine(
                                margin.toFloat(),
                                y + 24f,
                                (pageWidth - margin).toFloat(),
                                y + 24f,
                                dayDividerPaint
                            )
                        }

                        y += 54f
                        index++
                    }
                }

                if (index >= expenseRows.size) {
                    canvas.drawText(
                        "Tong ket: Thu ${CurrencyUtils.formatAmount(totalIncome)} - Phat sinh ${CurrencyUtils.formatAmount(totalAdditional)} = ${CurrencyUtils.formatAmount(net)} VND",
                        margin.toFloat(),
                        (pageHeight - 52).toFloat(),
                        Paint(infoPaint).apply { isFakeBoldText = true }
                    )
                }

                document.finishPage(page)
                pageNumber++

                if (expenseRows.isEmpty()) {
                    break
                }
            }
        }

        file.outputStream().use { output -> document.writeTo(output) }
        document.close()
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()
}
