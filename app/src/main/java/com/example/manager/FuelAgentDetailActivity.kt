package com.example.manager

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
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
import com.example.manager.data.AgentPayment
import com.example.manager.data.AppDatabase
import com.example.manager.data.Trip
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class FuelAgentDetailActivity : AppCompatActivity() {

    private lateinit var tvAgentName: TextView
    private lateinit var tvAgentSelectedMonth: TextView
    private lateinit var btnAgentPrevMonth: MaterialButton
    private lateinit var btnAgentNextMonth: MaterialButton
    private lateinit var tvTotalAmount: TextView
    private lateinit var tvTotalPaid: TextView
    private lateinit var tvRemaining: TextView

    // Tab buttons
    private lateinit var btnTabExportPdf: MaterialButton
    private lateinit var btnTabHistory: MaterialButton
    private lateinit var btnTabPayments: MaterialButton

    // Tab containers
    private lateinit var tabExportPdf: LinearLayout
    private lateinit var tabHistory: LinearLayout
    private lateinit var tabPayments: LinearLayout

    // History
    private lateinit var fuelHistoryContainer: LinearLayout
    private lateinit var tvNoHistory: TextView

    // Payments
    private lateinit var rvPayments: RecyclerView
    private lateinit var tvNoPayments: TextView
    private lateinit var btnAddPayment: MaterialButton

    private var agentName: String = ""
    private var selectedCalendar = Calendar.getInstance()
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    private lateinit var paymentAdapter: AgentPaymentAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fuel_agent_detail)

        val toolbar = findViewById<Toolbar>(R.id.toolbarAgentDetail)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        agentName = intent.getStringExtra("AGENT_NAME")?.uppercase(Locale.getDefault()) ?: ""
        
        // Initialize selected month from MainActivity's saved month
        val savedMonthYear = MonthContext.getSelectedMonth(this)
        selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
        selectedCalendar.set(Calendar.YEAR, savedMonthYear.year)
        selectedCalendar.set(Calendar.MONTH, savedMonthYear.month - 1)

        tvAgentName = findViewById(R.id.tvAgentName)
        tvAgentSelectedMonth = findViewById(R.id.tvAgentSelectedMonth)
        btnAgentPrevMonth = findViewById(R.id.btnAgentPrevMonth)
        btnAgentNextMonth = findViewById(R.id.btnAgentNextMonth)
        tvTotalAmount = findViewById(R.id.tvTotalAmount)
        tvTotalPaid = findViewById(R.id.tvTotalPaid)
        tvRemaining = findViewById(R.id.tvRemaining)

        btnTabExportPdf = findViewById(R.id.btnTabExportPdf)
        btnTabHistory = findViewById(R.id.btnTabHistory)
        btnTabPayments = findViewById(R.id.btnTabPayments)

        tabExportPdf = findViewById(R.id.tabExportPdf)
        tabHistory = findViewById(R.id.tabHistory)
        tabPayments = findViewById(R.id.tabPayments)

        fuelHistoryContainer = findViewById(R.id.fuelHistoryContainer)
        tvNoHistory = findViewById(R.id.tvNoHistory)

        rvPayments = findViewById(R.id.rvPayments)
        tvNoPayments = findViewById(R.id.tvNoPayments)
        btnAddPayment = findViewById(R.id.btnAddPayment)

        tvAgentName.text = "Đại lý: $agentName"

        // Setup month navigation
        btnAgentPrevMonth.setOnClickListener {
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, -1)
            loadData()
        }
        btnAgentNextMonth.setOnClickListener {
            val currentMonth = selectedCalendar.get(Calendar.MONTH) + 1
            val currentYear = selectedCalendar.get(Calendar.YEAR)
            
            val nextMonth = if (currentMonth == 12) 1 else currentMonth + 1
            val nextYear = if (currentMonth == 12) currentYear + 1 else currentYear
            
            if (MonthContext.isFuture(nextMonth, nextYear)) {
                return@setOnClickListener
            }
            
            selectedCalendar.set(Calendar.DAY_OF_MONTH, 1)
            selectedCalendar.add(Calendar.MONTH, 1)
            loadData()
        }

        // Setup tabs
        btnTabExportPdf.setOnClickListener { switchTab(0) }
        btnTabHistory.setOnClickListener { switchTab(1) }
        btnTabPayments.setOnClickListener { switchTab(2) }

        // Export PDF button
        findViewById<MaterialButton>(R.id.btnExportReport).setOnClickListener {
            exportAgentPdf()
        }

        // Add payment button
        btnAddPayment.setOnClickListener {
            showAddPaymentDialog()
        }

        // Setup RecyclerView for payments
        paymentAdapter = AgentPaymentAdapter(emptyList()) { payment ->
            confirmDeletePayment(payment)
        }
        rvPayments.layoutManager = LinearLayoutManager(this)
        rvPayments.adapter = paymentAdapter

        switchTab(1) // default to history tab
        loadData()
    }

    private fun switchTab(tabIndex: Int) {
        // Reset all tabs appearance
        val inactiveStroke = getColor(R.color.primary_gold)
        val activeTextColor = getColor(R.color.dark_bg)
        val inactiveTextColor = getColor(R.color.primary_gold)

        btnTabExportPdf.setTextColor(inactiveTextColor)
        btnTabExportPdf.setBackgroundColor(Color.TRANSPARENT)
        btnTabExportPdf.strokeColor = android.content.res.ColorStateList.valueOf(inactiveStroke)

        btnTabHistory.setTextColor(inactiveTextColor)
        btnTabHistory.setBackgroundColor(Color.TRANSPARENT)
        btnTabHistory.strokeColor = android.content.res.ColorStateList.valueOf(inactiveStroke)

        btnTabPayments.setTextColor(inactiveTextColor)
        btnTabPayments.setBackgroundColor(Color.TRANSPARENT)
        btnTabPayments.strokeColor = android.content.res.ColorStateList.valueOf(inactiveStroke)

        tabExportPdf.visibility = View.GONE
        tabHistory.visibility = View.GONE
        tabPayments.visibility = View.GONE

        when (tabIndex) {
            0 -> {
                tabExportPdf.visibility = View.VISIBLE
                btnTabExportPdf.setTextColor(activeTextColor)
                btnTabExportPdf.setBackgroundColor(getColor(R.color.primary_gold))
            }
            1 -> {
                tabHistory.visibility = View.VISIBLE
                btnTabHistory.setTextColor(activeTextColor)
                btnTabHistory.setBackgroundColor(getColor(R.color.primary_gold))
            }
            2 -> {
                tabPayments.visibility = View.VISIBLE
                btnTabPayments.setTextColor(activeTextColor)
                btnTabPayments.setBackgroundColor(getColor(R.color.primary_gold))
            }
        }
    }

    private fun loadData() {
        val selectedMonth = selectedCalendar.get(Calendar.MONTH) + 1
        val selectedYear = selectedCalendar.get(Calendar.YEAR)
        
        lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(this@FuelAgentDetailActivity)
            val allTrips = db.tripDao().getTripsByFuelAgent(agentName)
            val allPayments = db.agentPaymentDao().getPaymentsByAgent(agentName)
            
            // Filter by selected month
            val trips = allTrips.filter {
                val tripCal = Calendar.getInstance().apply { timeInMillis = it.date }
                tripCal.get(Calendar.MONTH) + 1 == selectedMonth && tripCal.get(Calendar.YEAR) == selectedYear
            }
            
            val payments = allPayments.filter {
                val paymentCal = Calendar.getInstance().apply { timeInMillis = it.date }
                paymentCal.get(Calendar.MONTH) + 1 == selectedMonth && paymentCal.get(Calendar.YEAR) == selectedYear
            }
            
            val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
            val totalFuelVnd = trips.sumOf {
                CurrencyUtils.convertToVnd(it.fuelCost, it.fuelCurrency, sharedPref)
            }
            val totalPaid = payments.sumOf { it.amount }
            val remaining = totalFuelVnd - totalPaid

            withContext(Dispatchers.Main) {
                // Update month display
                tvAgentSelectedMonth.text = MonthContext.format(selectedMonth, selectedYear)
                updateMonthNavigationState(selectedMonth, selectedYear)
                
                // Update summary
                tvTotalAmount.text = "Tổng tiền: ${CurrencyUtils.formatAmount(totalFuelVnd)} VND"
                tvTotalPaid.text = "Đã trả: ${CurrencyUtils.formatAmount(totalPaid)} VND"
                tvRemaining.text = "Dư nợ: ${CurrencyUtils.formatAmount(remaining)} VND"

                if (remaining <= 0) {
                    tvRemaining.setTextColor(getColor(R.color.income_green))
                } else {
                    tvRemaining.setTextColor(getColor(R.color.expense_red))
                }

                // Render trip history
                renderTripHistory(trips)

                // Update payments
                paymentAdapter.updateData(payments)
                tvNoPayments.visibility = if (payments.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun updateMonthNavigationState(month: Int, year: Int) {
        val nextMonth = if (month == 12) 1 else month + 1
        val nextYear = if (month == 12) year + 1 else year
        
        val canGoNext = !MonthContext.isFuture(nextMonth, nextYear)
        btnAgentNextMonth.isEnabled = canGoNext
        btnAgentNextMonth.alpha = if (canGoNext) 1f else 0.4f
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

            fuelHistoryContainer.addView(item)
        }
    }

    private fun showAddPaymentDialog() {
        try {
            val dialogContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(12.dp(), 8.dp(), 12.dp(), 4.dp())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            fun createInputLayout(hint: String): TextInputLayout {
                return TextInputLayout(this).apply {
                    this.hint = hint
                    boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
                    setBoxBackgroundColor(Color.parseColor("#1E1E1E"))
                    boxStrokeColor = getColor(R.color.primary_gold)
                    setHintTextColor(ColorStateList.valueOf(getColor(R.color.text_secondary)))
                    defaultHintTextColor = ColorStateList.valueOf(getColor(R.color.text_secondary))
                    setBoxStrokeColorStateList(
                        ColorStateList(
                            arrayOf(
                                intArrayOf(android.R.attr.state_focused),
                                intArrayOf()
                            ),
                            intArrayOf(
                                getColor(R.color.primary_gold),
                                getColor(R.color.text_secondary)
                            )
                        )
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = 10.dp()
                    }
                }
            }

            val dateLayout = createInputLayout("Ngày đóng")
            val amountLayout = createInputLayout("Số tiền")
            val noteLayout = createInputLayout("Ghi chú (không bắt buộc)").apply {
                (layoutParams as LinearLayout.LayoutParams).bottomMargin = 0
            }

            val etDate = TextInputEditText(dateLayout.context).apply {
                inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE
                isFocusable = false
                isCursorVisible = false
                setTextColor(getColor(R.color.white))
                setHintTextColor(getColor(R.color.text_secondary))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            val etAmount = TextInputEditText(amountLayout.context).apply {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                setTextColor(getColor(R.color.white))
                setHintTextColor(getColor(R.color.text_secondary))
            }

            val etNote = TextInputEditText(noteLayout.context).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                setTextColor(getColor(R.color.white))
                setHintTextColor(getColor(R.color.text_secondary))
            }

            dateLayout.addView(etDate)
            amountLayout.addView(etAmount)
            noteLayout.addView(etNote)
            dialogContainer.addView(dateLayout)
            dialogContainer.addView(amountLayout)
            dialogContainer.addView(noteLayout)

            val paymentCalendar = Calendar.getInstance()
            etDate.setText(dateFormat.format(paymentCalendar.time))

            etDate.setOnClickListener {
                try {
                    DatePickerDialog(
                        this,
                        R.style.CustomDatePickerDialog,
                        { _, year, month, day ->
                            paymentCalendar.set(year, month, day)
                            etDate.setText(dateFormat.format(paymentCalendar.time))
                        },
                        paymentCalendar.get(Calendar.YEAR),
                        paymentCalendar.get(Calendar.MONTH),
                        paymentCalendar.get(Calendar.DAY_OF_MONTH)
            ).apply {
                show()
                // OK xanh, Cancel đỏ (best practice UI)
                getButton(DatePickerDialog.BUTTON_POSITIVE)?.setTextColor(getColor(R.color.income_green))
                getButton(DatePickerDialog.BUTTON_NEGATIVE)?.setTextColor(getColor(R.color.expense_red))
            }
                } catch (e: Exception) {
                    Toast.makeText(this, "Không mở được bộ chọn ngày", Toast.LENGTH_SHORT).show()
                }
            }

            CurrencyUtils.applyAmountFormatWatcher(etAmount)

            val dialog = AlertDialog.Builder(this)
                .setTitle("THÊM KHOẢN ĐÃ ĐÓNG XĂNG DẦU")
                .setView(dialogContainer)
                .setPositiveButton("LƯU") { _, _ ->
                    val amount = CurrencyUtils.parseAmountInput(etAmount.text.toString())
                    val note = etNote.text.toString().trim()

                    if (amount <= 0.0) {
                        Toast.makeText(this, "Số tiền không hợp lệ", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }

                    // Validation: Không cho phép thêm payment cho tháng tương lai
                    val paymentMonth = paymentCalendar.get(Calendar.MONTH) + 1
                    val paymentYear = paymentCalendar.get(Calendar.YEAR)
                    if (MonthContext.isFuture(paymentMonth, paymentYear)) {
                        Toast.makeText(
                            this,
                            "Không thể thêm khoản đóng cho tháng tương lai",
                            Toast.LENGTH_LONG
                        ).show()
                        return@setPositiveButton
                    }
                    
                    // Validation: Ngày đóng phải thuộc tháng đang xem
                    val selectedMonth = selectedCalendar.get(Calendar.MONTH) + 1
                    val selectedYear = selectedCalendar.get(Calendar.YEAR)
                    if (paymentMonth != selectedMonth || paymentYear != selectedYear) {
                        Toast.makeText(
                            this,
                            "Ngày đóng phải thuộc tháng ${MonthContext.format(selectedMonth, selectedYear)}",
                            Toast.LENGTH_LONG
                        ).show()
                        return@setPositiveButton
                    }

                    val payment = AgentPayment(
                        agentName = agentName,
                        date = paymentCalendar.timeInMillis,
                        amount = amount,
                        note = note
                    )

                    lifecycleScope.launch(Dispatchers.IO) {
                        AppDatabase.getDatabase(this@FuelAgentDetailActivity)
                            .agentPaymentDao()
                            .insertPayment(payment)

                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@FuelAgentDetailActivity, "Đã thêm khoản đóng", Toast.LENGTH_SHORT).show()
                            loadData()
                        }
                    }
                }
                .setNegativeButton("HỦY", null)
                .create()

            dialog.show()
            dialog.window?.setBackgroundDrawable(ColorDrawable(getColor(R.color.dark_surface)))
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(getColor(R.color.primary_gold))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(getColor(R.color.primary_gold))
        } catch (e: Exception) {
            val errorText = e.message ?: e.javaClass.simpleName
            Toast.makeText(this, "Lỗi mở dialog: $errorText", Toast.LENGTH_LONG).show()
        }
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()

    private fun confirmDeletePayment(payment: AgentPayment) {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Xóa Khoản Đóng")
            .setMessage("Xóa khoản đóng ${CurrencyUtils.formatAmount(payment.amount)} VND ngày ${dateFormat.format(Date(payment.date))}?")
            .setPositiveButton("XÓA") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    AppDatabase.getDatabase(this@FuelAgentDetailActivity)
                        .agentPaymentDao()
                        .deletePayment(payment)
                    withContext(Dispatchers.Main) {
                        loadData()
                    }
                }
            }
            .setNegativeButton("HỦY", null)
            .create()
        dialog.show()
    }

    private fun exportAgentPdf() {
        val selectedMonth = selectedCalendar.get(Calendar.MONTH) + 1
        val selectedYear = selectedCalendar.get(Calendar.YEAR)
        
        lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(this@FuelAgentDetailActivity)
            val allTrips = db.tripDao().getTripsByFuelAgent(agentName)
            val allPayments = db.agentPaymentDao().getPaymentsByAgent(agentName)
            
            // Filter by selected month
            val trips = allTrips.filter {
                val tripCal = Calendar.getInstance().apply { timeInMillis = it.date }
                tripCal.get(Calendar.MONTH) + 1 == selectedMonth && tripCal.get(Calendar.YEAR) == selectedYear
            }
            
            val payments = allPayments.filter {
                val paymentCal = Calendar.getInstance().apply { timeInMillis = it.date }
                paymentCal.get(Calendar.MONTH) + 1 == selectedMonth && paymentCal.get(Calendar.YEAR) == selectedYear
            }

            if (trips.isEmpty() && payments.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@FuelAgentDetailActivity, "Không có dữ liệu để xuất", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
            val totalFuelVnd = trips.sumOf {
                CurrencyUtils.convertToVnd(it.fuelCost, it.fuelCurrency, sharedPref)
            }
            val totalPaid = payments.sumOf { it.amount }
            val remaining = totalFuelVnd - totalPaid

            val month = selectedMonth
            val year = selectedYear

            val monthFolder = File(getExternalFilesDir(null), "thang_$month")
            if (!monthFolder.exists() && !monthFolder.mkdirs()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@FuelAgentDetailActivity, "Không thể tạo thư mục", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val safeAgentName = agentName.replace(Regex("[^a-zA-Z0-9_\\-\\p{L}]"), "_")
            val fileName = "Bao_cao_${safeAgentName}_${month}_${year}.pdf"
            val file = File(monthFolder, fileName)

            try {
                buildAgentPdf(file, trips, payments, totalFuelVnd, totalPaid, remaining, sharedPref)

                withContext(Dispatchers.Main) {
                    val uri: Uri = FileProvider.getUriForFile(
                        this@FuelAgentDetailActivity,
                        "${packageName}.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Báo cáo đại lý: $agentName")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo đại lý"))
                    Toast.makeText(this@FuelAgentDetailActivity, "Đã xuất PDF: $fileName", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@FuelAgentDetailActivity, "Lỗi xuất PDF: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun buildAgentPdf(
        file: File,
        trips: List<Trip>,
        payments: List<AgentPayment>,
        totalFuelVnd: Double,
        totalPaid: Double,
        remaining: Double,
        sharedPref: android.content.SharedPreferences
    ) {
        val document = PdfDocument()
        val pageWidth = 1240
        val pageHeight = 1754
        val margin = 56
        val rowHeight = 48
        val tableBottom = pageHeight - 90
        val tableWidth = pageWidth - (margin * 2)

        val titlePaint = Paint().apply {
            color = Color.BLACK; textSize = 34f; isFakeBoldText = true
        }
        val infoPaint = Paint().apply {
            color = Color.rgb(90, 90, 90); textSize = 18f
        }
        val sectionTitlePaint = Paint().apply {
            color = Color.rgb(20, 80, 160); textSize = 22f; isFakeBoldText = true
        }
        val headerPaint = Paint().apply {
            color = Color.rgb(30, 30, 30); textSize = 16f; isFakeBoldText = true
        }
        val cellPaint = Paint().apply {
            color = Color.BLACK; textSize = 14f
        }
        // Căn lề trái cho toàn bộ cột (khớp yêu cầu UI giống các PDF khác)
        val amountPaint = Paint(cellPaint).apply {
            textAlign = Paint.Align.LEFT
        }
        val linePaint = Paint().apply {
            color = Color.rgb(210, 210, 210); strokeWidth = 1f
        }
        val sectionBgPaint = Paint().apply {
            color = Color.rgb(247, 247, 247)
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(255, 245, 204)
        }
        val zebraPaint = Paint().apply {
            color = Color.rgb(251, 251, 251)
        }
        val summaryLabelPaint = Paint().apply {
            color = Color.rgb(60, 60, 60); textSize = 18f; isFakeBoldText = true
        }
        val summaryGreenPaint = Paint().apply {
            color = Color.rgb(40, 100, 40); textSize = 18f; isFakeBoldText = true
        }
        val summaryBluePaint = Paint().apply {
            color = Color.rgb(20, 80, 160); textSize = 18f; isFakeBoldText = true
        }
        val summaryRedPaint = Paint().apply {
            color = Color.rgb(180, 0, 0); textSize = 18f; isFakeBoldText = true
        }
        val footerPaint = Paint().apply {
            color = Color.rgb(110, 110, 110); textSize = 12f
        }

        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

        var pageNumber = 1

        fun startNewPage(): Pair<PdfDocument.Page, Canvas> {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // Header banner
            canvas.drawRoundRect(
                margin.toFloat(), 36f,
                (pageWidth - margin).toFloat(), 130f,
                18f, 18f, sectionBgPaint
            )
            canvas.drawText("BÁO CÁO ĐẠI LÝ: $agentName", (margin + 20).toFloat(), 78f, titlePaint)
            canvas.drawText("Ngày xuất: $generatedAt  |  Trang $pageNumber", (margin + 20).toFloat(), 110f, infoPaint)

            return page to canvas
        }

        var (page, canvas) = startNewPage()
        var y = 160f

        // ============ TỔNG QUAN ============
        canvas.drawRoundRect(
            margin.toFloat(), y,
            (pageWidth - margin).toFloat(), y + 100f,
            12f, 12f, Paint().apply { color = Color.rgb(240, 248, 255) }
        )
        y += 30f
        canvas.drawText("Tổng tiền xăng: ${CurrencyUtils.formatAmount(totalFuelVnd)} VND", (margin + 16).toFloat(), y, summaryLabelPaint)
        y += 28f
        canvas.drawText("Đã trả: ${CurrencyUtils.formatAmount(totalPaid)} VND", (margin + 16).toFloat(), y, summaryBluePaint)
        y += 28f
        val remainPaint = if (remaining <= 0) summaryGreenPaint else summaryRedPaint
        canvas.drawText("Dư nợ: ${CurrencyUtils.formatAmount(remaining)} VND", (margin + 16).toFloat(), y, remainPaint)
        y += 40f

        // ============ LỊCH SỬ ĐỔ XĂNG ============
        if (trips.isNotEmpty()) {
            canvas.drawRoundRect(
                margin.toFloat(), y,
                (pageWidth - margin).toFloat(), y + 42f,
                10f, 10f, Paint().apply { color = Color.rgb(230, 242, 255) }
            )
            canvas.drawText("LỊCH SỬ ĐỔ XĂNG (${trips.size} lượt)", (margin + 12).toFloat(), y + 28f, sectionTitlePaint)
            y += 54f

            // Table header
            val fuelColumns = listOf("STT", "Ngày đổ", "Tên xe", "Tiền xăng")
            val fuelColRatios = floatArrayOf(0.09f, 0.23f, 0.34f, 0.34f)
            val fuelColWidths = IntArray(fuelColRatios.size)
            var consumed = 0
            for (i in fuelColRatios.indices) {
                if (i == fuelColRatios.lastIndex) {
                    fuelColWidths[i] = tableWidth - consumed
                } else {
                    fuelColWidths[i] = (tableWidth * fuelColRatios[i]).toInt()
                    consumed += fuelColWidths[i]
                }
            }

            if (y + 50 > tableBottom) {
                canvas.drawText("Quản Lý Đội Xe", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
                document.finishPage(page)
                pageNumber++
                val newPage = startNewPage()
                page = newPage.first; canvas = newPage.second
                y = 160f
            }

            canvas.drawRoundRect(
                margin.toFloat(), y,
                (margin + tableWidth).toFloat(), y + 38f,
                8f, 8f, headerBgPaint
            )
            var x = margin.toFloat()
            fuelColumns.forEachIndexed { i, title ->
                canvas.drawText(title, x + 8f, y + 26f, headerPaint)
                x += fuelColWidths[i]
            }
            y += 48f

            val sortedTrips = trips.sortedBy { it.date }
            sortedTrips.forEachIndexed { index, trip ->
                if (y + rowHeight > tableBottom) {
                    canvas.drawText("Quản Lý Đội Xe", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
                    document.finishPage(page)
                    pageNumber++
                    val newPage = startNewPage()
                    page = newPage.first; canvas = newPage.second
                    y = 160f
                }

                if (index % 2 == 0) {
                    canvas.drawRect(
                        margin.toFloat(), y - 18f,
                        (pageWidth - margin).toFloat(), y + 24f,
                        zebraPaint
                    )
                }

                val fuelVnd = CurrencyUtils.convertToVnd(trip.fuelCost, trip.fuelCurrency, sharedPref)
                val values = listOf(
                    (index + 1).toString(),
                    dateFormat.format(Date(trip.date)),
                    trip.truckName,
                    "${CurrencyUtils.formatAmount(fuelVnd)} VND"
                )

                var cellX = margin.toFloat()
                values.forEachIndexed { i, value ->
                    val clipped = when {
                        i == 2 && value.length > 26 -> value.take(23) + "..."
                        else -> value
                    }
                    canvas.drawText(clipped, cellX + 8f, y, amountPaint)
                    cellX += fuelColWidths[i]
                }

                canvas.drawLine(margin.toFloat(), y + 16f, (pageWidth - margin).toFloat(), y + 16f, linePaint)
                y += rowHeight
            }

            y += 20f
        }

        // ============ KHOẢN ĐÃ ĐÓNG ============
        if (payments.isNotEmpty()) {
            if (y + 120 > tableBottom) {
                canvas.drawText("Quản Lý Đội Xe", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
                document.finishPage(page)
                pageNumber++
                val newPage = startNewPage()
                page = newPage.first; canvas = newPage.second
                y = 160f
            }

            canvas.drawRoundRect(
                margin.toFloat(), y,
                (pageWidth - margin).toFloat(), y + 42f,
                10f, 10f, Paint().apply { color = Color.rgb(232, 245, 232) }
            )
            canvas.drawText("KHOẢN ĐÃ ĐÓNG (${payments.size} khoản)", (margin + 12).toFloat(), y + 28f, summaryGreenPaint)
            y += 54f

            // Payment table header
            val payColumns = listOf("STT", "Ngày đóng", "Số tiền", "Ghi chú")
            val payColRatios = floatArrayOf(0.07f, 0.22f, 0.28f, 0.43f)
            val payColWidths = IntArray(payColRatios.size)
            var consumed2 = 0
            for (i in payColRatios.indices) {
                if (i == payColRatios.lastIndex) {
                    payColWidths[i] = tableWidth - consumed2
                } else {
                    payColWidths[i] = (tableWidth * payColRatios[i]).toInt()
                    consumed2 += payColWidths[i]
                }
            }

            canvas.drawRoundRect(
                margin.toFloat(), y,
                (margin + tableWidth).toFloat(), y + 38f,
                8f, 8f, headerBgPaint
            )
            var px = margin.toFloat()
            payColumns.forEachIndexed { i, title ->
                canvas.drawText(title, px + 8f, y + 26f, headerPaint)
                px += payColWidths[i]
            }
            y += 48f

            val sortedPayments = payments.sortedBy { it.date }
            sortedPayments.forEachIndexed { index, payment ->
                if (y + rowHeight > tableBottom) {
                    canvas.drawText("Quản Lý Đội Xe", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
                    document.finishPage(page)
                    pageNumber++
                    val newPage = startNewPage()
                    page = newPage.first; canvas = newPage.second
                    y = 160f
                }

                if (index % 2 == 0) {
                    canvas.drawRect(
                        margin.toFloat(), y - 18f,
                        (pageWidth - margin).toFloat(), y + 24f,
                        zebraPaint
                    )
                }

                val payValues = listOf(
                    (index + 1).toString(),
                    dateFormat.format(Date(payment.date)),
                    "${CurrencyUtils.formatAmount(payment.amount)} VND",
                    payment.note.ifBlank { "-" }
                )

                var cellX = margin.toFloat()
                payValues.forEachIndexed { i, value ->
                    val clipped = when {
                        i == 3 && value.length > 40 -> value.take(37) + "..."
                        else -> value
                    }
                    canvas.drawText(clipped, cellX + 8f, y, amountPaint)
                    cellX += payColWidths[i]
                }

                canvas.drawLine(margin.toFloat(), y + 16f, (pageWidth - margin).toFloat(), y + 16f, linePaint)
                y += rowHeight
            }
        }

        // Footer
        canvas.drawText("Quản Lý Đội Xe - Báo cáo đại lý xăng dầu", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
        document.finishPage(page)

        FileOutputStream(file).use { output ->
            document.writeTo(output)
        }
        document.close()
    }
}
