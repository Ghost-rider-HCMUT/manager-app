package com.example.manager

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.AppDatabase
import com.example.manager.data.Driver
import com.example.manager.data.DriverAdvance
import com.example.manager.data.DriverStore
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DriverDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_DRIVER_NAME = "DRIVER_NAME"
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private lateinit var driverName: String
    private lateinit var sharedPref: android.content.SharedPreferences

    private lateinit var tvName: TextView
    private lateinit var tvMeta: TextView
    private lateinit var tvSelectedMonth: TextView
    private lateinit var tvMonthTripCount: TextView
    private lateinit var tvTotalTripCount: TextView
    private lateinit var tvTotalIncome: TextView
    private lateinit var tvTotalAdvance: TextView
    private lateinit var tvRemaining: TextView

    private lateinit var btnTabTrips: MaterialButton
    private lateinit var btnTabAdvances: MaterialButton
    private lateinit var btnDriverPrevMonth: MaterialButton
    private lateinit var btnDriverNextMonth: MaterialButton
    private lateinit var btnAddAdvance: MaterialButton
    private lateinit var btnExportDriverReport: MaterialButton
    private lateinit var layoutAdvancesSection: LinearLayout
    private lateinit var rvTrips: RecyclerView
    private lateinit var rvAdvances: RecyclerView
    private lateinit var tripAdapter: DriverTripAdapter
    private lateinit var advanceAdapter: DriverAdvanceAdapter
    private var isAdvancesTabSelected: Boolean = false
    private var selectedCalendar = Calendar.getInstance()
    private val ADVANCE_CURRENCIES = arrayOf("VND", "KIP", "THB")

    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_driver_detail)

        driverName = savedInstanceState?.getString(EXTRA_DRIVER_NAME).orEmpty()
        if (driverName.isBlank()) {
            driverName = intent.getStringExtra(EXTRA_DRIVER_NAME).orEmpty()
        }
        if (driverName.isBlank()) {
            Toast.makeText(this, "Thiếu thông tin tài xế", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        
        selectedCalendar = MonthContext.initializeCalendar(
            this,
            intent,
            EXTRA_TARGET_MONTH,
            EXTRA_TARGET_YEAR
        )

        sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)

        setupToolbar()
        bindViews()
        setupLists()

        btnAddAdvance.setOnClickListener {
            showAddAdvanceDialog()
        }

        btnExportDriverReport.setOnClickListener {
            exportDriverReportPdf()
        }
    }

    override fun onResume() {
        super.onResume()
        loadDriverData()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_DRIVER_NAME, driverName)
    }

    private fun setupToolbar() {
        setSupportActionBar(findViewById(R.id.toolbarDriverDetail))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Chi tiết tài xế"
        findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbarDriverDetail)
            .setNavigationOnClickListener { finish() }
    }

    private fun bindViews() {
        tvName = findViewById(R.id.tvDriverDetailName)
        tvMeta = findViewById(R.id.tvDriverDetailMeta)
        tvSelectedMonth = findViewById(R.id.tvDriverSelectedMonth)
        tvMonthTripCount = findViewById(R.id.tvDriverMonthTrips)
        tvTotalTripCount = findViewById(R.id.tvDriverTotalTrips)
        tvTotalIncome = findViewById(R.id.tvDriverTotalIncome)
        tvTotalAdvance = findViewById(R.id.tvDriverTotalAdvance)
        tvRemaining = findViewById(R.id.tvDriverRemaining)

        btnTabTrips = findViewById(R.id.btnTabTrips)
        btnTabAdvances = findViewById(R.id.btnTabAdvances)
        btnDriverPrevMonth = findViewById(R.id.btnDriverPrevMonth)
        btnDriverNextMonth = findViewById(R.id.btnDriverNextMonth)
        btnAddAdvance = findViewById(R.id.btnAddAdvance)
        btnExportDriverReport = findViewById(R.id.btnExportDriverReport)
        layoutAdvancesSection = findViewById(R.id.layoutAdvancesSection)
        rvTrips = findViewById(R.id.rvDriverTrips)
        rvAdvances = findViewById(R.id.rvDriverAdvances)

        btnTabTrips.setOnClickListener { showTripsTab() }
        btnTabAdvances.setOnClickListener { showAdvancesTab() }
        
        btnDriverPrevMonth.setOnClickListener {
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, -1)
            loadDriverData()
        }
        btnDriverNextMonth.setOnClickListener {
            val currentMonth = selectedCalendar.get(Calendar.MONTH) + 1 // 1-12
            val currentYear = selectedCalendar.get(Calendar.YEAR)
            
            val nextMonth = if (currentMonth == 12) 1 else currentMonth + 1
            val nextYear = if (currentMonth == 12) currentYear + 1 else currentYear
            
            if (MonthContext.isFuture(nextMonth, nextYear)) {
                return@setOnClickListener
            }
            
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, 1)
            loadDriverData()
        }
    }

    private fun setupLists() {
        tripAdapter = DriverTripAdapter(emptyList(), sharedPref)
        rvTrips.layoutManager = LinearLayoutManager(this)
        rvTrips.adapter = tripAdapter

        advanceAdapter = DriverAdvanceAdapter(emptyList())
        rvAdvances.layoutManager = LinearLayoutManager(this)
        rvAdvances.adapter = advanceAdapter
    }

    private fun loadDriverData() {
        if (isFinishing || isDestroyed) {
            return
        }

        val driver = DriverStore.getDrivers(sharedPref).firstOrNull { it.name == driverName }
            ?: Driver(name = driverName)

        tvName.text = driver.name
        tvMeta.text = buildMeta(driver)

        val selectedMonth = selectedCalendar.get(Calendar.MONTH)
        val selectedYear = selectedCalendar.get(Calendar.YEAR)
        tvSelectedMonth.text = MonthContext.format(selectedMonth + 1, selectedYear)
        updateMonthNavigationState(selectedMonth + 1, selectedYear)

        val advances = DriverStore.getAdvances(sharedPref, driver.name)
            .filter {
                it.salaryMonth == selectedMonth + 1 && it.salaryYear == selectedYear
            }
            .sortedByDescending { it.date }

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // Lấy tất cả chuyến đi của tài xế
                val allTrips = AppDatabase.getDatabase(this@DriverDetailActivity)
                    .tripDao()
                    .getTripsByDriverOrDriver2(driver.name)
                
                // Filter chuyến đi theo tháng đang chọn
                val monthTrips = allTrips.filter {
                    val c = Calendar.getInstance().apply { timeInMillis = it.date }
                    c.get(Calendar.MONTH) == selectedMonth && c.get(Calendar.YEAR) == selectedYear
                }

                withContext(Dispatchers.Main) {
                    // Check if activity is still alive before updating UI
                    if (isFinishing || isDestroyed) {
                        return@withContext
                    }

                    val monthTripCount = monthTrips.size
                    val totalTripCount = allTrips.size

                    val totalIncome = monthTrips.sumOf { trip ->
                        PriceLookup.resolvePerDriverFeeVnd(trip, sharedPref)
                    }
                    // Do not carry legacy global advance into month-scoped report.
                    val totalAdvance = advances.sumOf {
                        CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, sharedPref, selectedMonth + 1, selectedYear)
                    }
                    val remaining = totalIncome - totalAdvance

                    tvMonthTripCount.text = "Tháng đã chọn: $monthTripCount chuyến"
                    tvTotalTripCount.text = "Tổng cộng: $totalTripCount chuyến"
                    tvTotalIncome.text = "Tổng thu nhập: ${CurrencyUtils.formatAmount(totalIncome)} VND"
                    tvTotalAdvance.text = "Tiền đã ứng: ${CurrencyUtils.formatAmount(totalAdvance)} VND"
                    tvRemaining.text = "Còn lại: ${CurrencyUtils.formatAmount(remaining)} VND"

                    tripAdapter.updateData(monthTrips)
                    advanceAdapter.updateData(advances)
                    if (isAdvancesTabSelected) {
                        showAdvancesTab()
                    } else {
                        showTripsTab()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (!isFinishing) {
                        Toast.makeText(this@DriverDetailActivity, "Lỗi tải dữ liệu: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun updateMonthNavigationState(month: Int, year: Int) {
        val canGoNext = !MonthContext.isFuture(month + 1, year)
        btnDriverNextMonth.isEnabled = canGoNext
        btnDriverNextMonth.alpha = if (canGoNext) 1f else 0.4f
    }

    private fun showTripsTab() {
        isAdvancesTabSelected = false
        rvTrips.visibility = View.VISIBLE
        rvAdvances.visibility = View.GONE
        layoutAdvancesSection.visibility = View.GONE
        
        btnTabTrips.setTextColor(getColor(R.color.primary_gold))
        btnTabTrips.setStrokeColorResource(R.color.primary_gold)
        btnTabTrips.isEnabled = false
        
        btnTabAdvances.setTextColor(getColor(R.color.text_secondary))
        btnTabAdvances.setStrokeColorResource(R.color.text_secondary)
        btnTabAdvances.isEnabled = true
    }

    private fun showAdvancesTab() {
        isAdvancesTabSelected = true
        rvTrips.visibility = View.GONE
        rvAdvances.visibility = View.VISIBLE
        layoutAdvancesSection.visibility = View.VISIBLE
        
        btnTabTrips.setTextColor(getColor(R.color.text_secondary))
        btnTabTrips.setStrokeColorResource(R.color.text_secondary)
        btnTabTrips.isEnabled = true
        
        btnTabAdvances.setTextColor(getColor(R.color.primary_gold))
        btnTabAdvances.setStrokeColorResource(R.color.primary_gold)
        btnTabAdvances.isEnabled = false
    }

    private fun buildMeta(driver: Driver): String {
        val birthday = CurrencyUtils.safeString(driver.birthday).ifBlank { "-" }
        val phone = CurrencyUtils.safeString(driver.phone).ifBlank { "-" }
        val hometown = CurrencyUtils.safeString(driver.hometown).ifBlank { "-" }
        return "NS: $birthday • SĐT: $phone • Quê: $hometown"
    }

    private fun showAddAdvanceDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_add_advance, null)
        val etDate = view.findViewById<TextInputEditText>(R.id.etAdvanceDate)
        val etAmount = view.findViewById<TextInputEditText>(R.id.etAdvanceAmount)
        val etCurrency = view.findViewById<MaterialAutoCompleteTextView>(R.id.etAdvanceCurrency)
        val etNote = view.findViewById<TextInputEditText>(R.id.etAdvanceNote)

        // Ẩn dropdown tháng lương - tự động lấy tháng đang xem
        val etSalaryMonth = view.findViewById<MaterialAutoCompleteTextView>(R.id.etAdvanceSalaryMonth)
        (etSalaryMonth?.parent?.parent as? View)?.visibility = View.GONE

        val currencyAdapter = ArrayAdapter(this, R.layout.item_currency_dropdown, ADVANCE_CURRENCIES)
        etCurrency.setAdapter(currencyAdapter)
        etCurrency.setDropDownBackgroundDrawable(
            AppCompatResources.getDrawable(this, R.drawable.bg_currency_dropdown_popup)
        )
        etCurrency.threshold = 0
        etCurrency.setText("VND", false)
        etCurrency.setOnClickListener { etCurrency.showDropDown() }
        etCurrency.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) etCurrency.showDropDown() }

        val calendar = Calendar.getInstance().apply {
            set(Calendar.YEAR, selectedCalendar.get(Calendar.YEAR))
            set(Calendar.MONTH, selectedCalendar.get(Calendar.MONTH))
        }
        etDate.setText(dateFormat.format(calendar.time))

        etDate.setOnClickListener {
            DatePickerDialog(
                this,
                android.R.style.Theme_DeviceDefault_Light_Dialog,
                { _, year, month, dayOfMonth ->
                    calendar.set(year, month, dayOfMonth)
                    etDate.setText(dateFormat.format(calendar.time))
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        etAmount.addTextChangedListener(object : TextWatcher {
            private var isUpdating = false

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                if (isUpdating) return

                val digits = s?.toString().orEmpty().filter { it.isDigit() }
                if (digits.isEmpty()) return

                val formatted = CurrencyUtils.formatAmount(digits.toDouble())
                if (formatted == s.toString()) return

                isUpdating = true
                etAmount.setText(formatted)
                etAmount.setSelection(formatted.length)
                isUpdating = false
            }
        })

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Nhập ứng tiền")
            .setView(view)
            .setPositiveButton("LƯU") { _, _ ->
                try {
                    val amountStr = etAmount.text?.toString()?.trim().orEmpty()
                    if (amountStr.isBlank()) {
                        Toast.makeText(this, "Vui lòng nhập số tiền ứng", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }

                    val amount = CurrencyUtils.parseAmountInput(amountStr)
                    if (amount <= 0.0) {
                        Toast.makeText(this, "Nhập số tiền ứng hợp lệ (> 0)", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }

                    val selectedCurrency = etCurrency.text?.toString().orEmpty()
                        .uppercase()
                        .takeIf { it in ADVANCE_CURRENCIES } ?: "VND"

                    // Tự động lấy tháng đang phân tích làm tháng lương
                    val salaryMonth = selectedCalendar.get(Calendar.MONTH) + 1
                    val salaryYear = selectedCalendar.get(Calendar.YEAR)

                    // Validation: Không cho phép thêm ứng tiền cho tháng tương lai
                    if (MonthContext.isFuture(salaryMonth, salaryYear)) {
                        Toast.makeText(
                            this,
                            "Không thể thêm ứng tiền cho tháng tương lai",
                            Toast.LENGTH_LONG
                        ).show()
                        return@setPositiveButton
                    }
                    
                    // Validation: Ngày ứng tiền phải thuộc tháng đang xem
                    val advanceMonth = calendar.get(Calendar.MONTH) + 1
                    val advanceYear = calendar.get(Calendar.YEAR)
                    if (advanceMonth != salaryMonth || advanceYear != salaryYear) {
                        Toast.makeText(
                            this,
                            "Ngày ứng tiền phải thuộc tháng ${MonthContext.format(salaryMonth, salaryYear)}",
                            Toast.LENGTH_LONG
                        ).show()
                        return@setPositiveButton
                    }

                    val item = DriverAdvance(
                        date = calendar.timeInMillis,
                        amount = amount,
                        currency = selectedCurrency,
                        note = etNote.text?.toString()?.trim().orEmpty(),
                        salaryMonth = salaryMonth,
                        salaryYear = salaryYear
                    )
                    
                    DriverStore.addAdvance(sharedPref, driverName, item)
                    
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "Đã lưu ứng tiền: ${CurrencyUtils.formatAmount(amount)} $selectedCurrency", Toast.LENGTH_SHORT).show()
                        loadDriverData()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Lỗi: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun exportDriverReportPdf() {
        lifecycleScope.launch {
            try {
                val driver = DriverStore.getDrivers(sharedPref).firstOrNull { it.name == driverName }
                    ?: Driver(name = driverName)
                val allTrips = AppDatabase.getDatabase(this@DriverDetailActivity)
                    .tripDao()
                    .getTripsByDriverOrDriver2(driverName)
                val trips = allTrips.filter {
                    val c = Calendar.getInstance().apply { timeInMillis = it.date }
                    c.get(Calendar.MONTH) == selectedCalendar.get(Calendar.MONTH) &&
                        c.get(Calendar.YEAR) == selectedCalendar.get(Calendar.YEAR)
                }.sortedBy { it.date }
                val advances = DriverStore.getAdvances(sharedPref, driverName)
                    .filter {
                        it.salaryMonth == selectedCalendar.get(Calendar.MONTH) + 1 &&
                            it.salaryYear == selectedCalendar.get(Calendar.YEAR)
                    }
                    .sortedBy { it.date }

                if (trips.isEmpty() && advances.isEmpty()) {
                    Toast.makeText(this@DriverDetailActivity, "Không có dữ liệu để xuất", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                val month = selectedCalendar.get(Calendar.MONTH) + 1
                val year = selectedCalendar.get(Calendar.YEAR)
                val safeDriverName = driver.name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim()
                val fileName = "${safeDriverName}_${month}_${year}.pdf"
                val monthFolder = File(getExternalFilesDir(null), "thang_$month")
                if (!monthFolder.exists() && !monthFolder.mkdirs()) {
                    throw IllegalStateException("Không thể tạo thư mục lưu báo cáo")
                }
                val file = File(monthFolder, fileName)

                val totalIncome = trips.sumOf {
                    PriceLookup.resolvePerDriverFeeVnd(it, sharedPref)
                }
                // Export follows month-scoped data only, no legacy carry-over.
                val totalAdvance = advances.sumOf {
                    CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, sharedPref, month, year)
                }
                val remaining = totalIncome - totalAdvance

                buildDriverReportPdf(file, driver, trips, advances, totalIncome, totalAdvance, remaining)

                val uri: Uri = FileProvider.getUriForFile(
                    this@DriverDetailActivity,
                    "com.example.manager.fileprovider",
                    file
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo tài xế"))
            } catch (e: Exception) {
                Toast.makeText(this@DriverDetailActivity, "Xuất báo cáo lỗi: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun buildDriverReportPdf(
        file: File,
        driver: Driver,
        trips: List<com.example.manager.data.Trip>,
        advances: List<DriverAdvance>,
        totalIncome: Double,
        totalAdvance: Double,
        remaining: Double
    ) {
        val doc = PdfDocument()
        val pageWidth = 1240
        val pageHeight = 1754
        val margin = 60
        val contentWidth = pageWidth - margin * 2

        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 40f
            isFakeBoldText = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(90, 90, 90)
            textSize = 18f
        }
        val sectionTitlePaint = Paint().apply {
            color = Color.rgb(35, 35, 35)
            textSize = 22f
            isFakeBoldText = true
        }
        val headerPaint = Paint().apply {
            color = Color.rgb(40, 40, 40)
            textSize = 16f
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
        val bannerPaint = Paint().apply { color = Color.rgb(255, 246, 214) }
        val cardPaint = Paint().apply { color = Color.rgb(247, 247, 247) }
        val headerBgPaint = Paint().apply { color = Color.rgb(255, 250, 235) }
        val zebraPaint = Paint().apply { color = Color.rgb(252, 252, 252) }

        val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = 70f

        fun finishAndNewPage() {
            doc.finishPage(page)
            pageNumber += 1
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            y = 70f
        }

        fun ensureSpace(required: Float) {
            if (y + required > pageHeight - 90) {
                finishAndNewPage()
            }
        }

        canvas.drawColor(Color.WHITE)
        canvas.drawRoundRect(
            margin.toFloat(),
            y,
            (margin + contentWidth).toFloat(),
            y + 190f,
            18f,
            18f,
            bannerPaint
        )

        canvas.drawText("BAO CAO CONG TAI XE", (margin + 24).toFloat(), y + 52f, titlePaint)
        canvas.drawText("Tai xe: ${driver.name}", (margin + 24).toFloat(), y + 86f, subtitlePaint)
        canvas.drawText("Ngay xuat: $generatedAt", (margin + 24).toFloat(), y + 114f, subtitlePaint)
        canvas.drawText("Thong tin: ${buildMeta(driver)}", (margin + 24).toFloat(), y + 142f, subtitlePaint)
        canvas.drawText("Trang $pageNumber", (pageWidth - margin - 110).toFloat(), y + 52f, subtitlePaint)

        y += 220f
        ensureSpace(150f)
        canvas.drawRoundRect(
            margin.toFloat(),
            y,
            (margin + contentWidth).toFloat(),
            y + 130f,
            14f,
            14f,
            cardPaint
        )
        canvas.drawText("Tong thu nhap: ${CurrencyUtils.formatAmount(totalIncome)} VND", (margin + 24).toFloat(), y + 44f, sectionTitlePaint)
        canvas.drawText("Tong da ung: ${CurrencyUtils.formatAmount(totalAdvance)} VND", (margin + 24).toFloat(), y + 80f, subtitlePaint)
        canvas.drawText("Con lai: ${CurrencyUtils.formatAmount(remaining)} VND", (margin + 24).toFloat(), y + 112f, subtitlePaint)

        y += 170f
        ensureSpace(80f)
        canvas.drawText("A. DANH SACH CHUYEN DI", margin.toFloat(), y, sectionTitlePaint)
        y += 26f

        val tripCols = listOf("Chuyến", "Ngày", "Xe", "Lộ trình", "Giá chuyến")
        // Requested ratio for trip section: 15-20-20-20-25
        val tripRatios = floatArrayOf(15f, 20f, 20f, 20f, 25f)
        val tripWidths = IntArray(tripRatios.size)
        var tripConsumed = 0
        for (i in tripRatios.indices) {
            if (i == tripRatios.lastIndex) {
                tripWidths[i] = contentWidth - tripConsumed
            } else {
                tripWidths[i] = ((contentWidth * tripRatios[i]) / 100f).toInt()
                tripConsumed += tripWidths[i]
            }
        }

        fun drawTripHeader() {
            canvas.drawRoundRect(
                margin.toFloat(),
                y,
                (margin + contentWidth).toFloat(),
                y + 42f,
                10f,
                10f,
                headerBgPaint
            )
            var x = margin.toFloat()
            tripCols.forEachIndexed { i, h ->
                canvas.drawText(h, x + 8f, y + 28f, headerPaint)
                x += tripWidths[i]
            }
            y += 52f
        }

        drawTripHeader()
        trips.forEachIndexed { index, trip ->
            ensureSpace(44f)
            if (index % 2 == 0) {
                canvas.drawRect(margin.toFloat(), y - 18f, (margin + contentWidth).toFloat(), y + 16f, zebraPaint)
            }
            val income = PriceLookup.resolvePerDriverFeeVnd(trip, sharedPref)
            val rowDate = dateFmt.format(Date(trip.date))
            val rowTruck = if (trip.truckName.length > 18) trip.truckName.take(15) + "..." else trip.truckName
            val rowRouteRaw = if (trip.route.isBlank()) "-" else trip.route
            val rowRoute = if (rowRouteRaw.length > 34) rowRouteRaw.take(31) + "..." else rowRouteRaw
            val baseX = margin.toFloat()
            canvas.drawText("#${index + 1}", baseX + 8f, y, cellPaint)
            canvas.drawText(rowDate, baseX + tripWidths[0] + 8f, y, cellPaint)
            canvas.drawText(rowTruck, baseX + tripWidths[0] + tripWidths[1] + 8f, y, cellPaint)
            canvas.drawText(rowRoute, baseX + tripWidths[0] + tripWidths[1] + tripWidths[2] + 8f, y, cellPaint)
            canvas.drawText(
                CurrencyUtils.formatAmount(income),
                baseX + tripWidths[0] + tripWidths[1] + tripWidths[2] + tripWidths[3] + 8f,
                y,
                cellPaint
            )
            canvas.drawLine(margin.toFloat(), y + 14f, (margin + contentWidth).toFloat(), y + 14f, linePaint)
            y += 40f
            if (y > pageHeight - 120) {
                finishAndNewPage()
                canvas.drawText("A. DANH SACH CHUYEN DI (tiep)", margin.toFloat(), y, sectionTitlePaint)
                y += 26f
                drawTripHeader()
            }
        }

        y += 30f
        ensureSpace(80f)
        canvas.drawText("B. LICH SU UNG TIEN", margin.toFloat(), y, sectionTitlePaint)
        y += 26f

        val advanceCols = listOf("Ngày", "Số tiền", "Ghi chú")
        val advanceRatios = floatArrayOf(20f, 30f, 50f)
        val advanceWidths = IntArray(advanceRatios.size)
        var advanceConsumed = 0
        for (i in advanceRatios.indices) {
            if (i == advanceRatios.lastIndex) {
                advanceWidths[i] = contentWidth - advanceConsumed
            } else {
                advanceWidths[i] = ((contentWidth * advanceRatios[i]) / 100f).toInt()
                advanceConsumed += advanceWidths[i]
            }
        }

        fun drawAdvanceHeader() {
            canvas.drawRoundRect(
                margin.toFloat(),
                y,
                (margin + contentWidth).toFloat(),
                y + 42f,
                10f,
                10f,
                headerBgPaint
            )
            var x = margin.toFloat()
            advanceCols.forEachIndexed { i, h ->
                canvas.drawText(h, x + 8f, y + 28f, headerPaint)
                x += advanceWidths[i]
            }
            y += 52f
        }

        drawAdvanceHeader()
        advances.forEachIndexed { index, item ->
            ensureSpace(44f)
            if (index % 2 == 0) {
                canvas.drawRect(margin.toFloat(), y - 18f, (margin + contentWidth).toFloat(), y + 16f, zebraPaint)
            }

            val note = if (item.note.isBlank()) "-" else item.note
            val clippedNote = if (note.length > 56) note.take(53) + "..." else note
            canvas.drawText(dateFmt.format(Date(item.date)), (margin + 8).toFloat(), y, cellPaint)
            canvas.drawText(
                "${CurrencyUtils.formatAmount(item.amount)} ${item.currency}",
                (margin + advanceWidths[0] + 8).toFloat(),
                y,
                cellPaint
            )
            canvas.drawText(clippedNote, (margin + advanceWidths[0] + advanceWidths[1] + 8).toFloat(), y, cellPaint)
            canvas.drawLine(margin.toFloat(), y + 14f, (margin + contentWidth).toFloat(), y + 14f, linePaint)
            y += 40f

            if (y > pageHeight - 120) {
                finishAndNewPage()
                canvas.drawText("B. LICH SU UNG TIEN (tiep)", margin.toFloat(), y, sectionTitlePaint)
                y += 26f
                drawAdvanceHeader()
            }
        }

        doc.finishPage(page)
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
    }
}
