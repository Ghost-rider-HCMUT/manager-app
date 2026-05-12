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
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.AdditionalExpense
import com.example.manager.data.AppDatabase
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AdditionalExpenseActivity : AppCompatActivity() {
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
    private lateinit var btnAddExpense: MaterialButton
    private lateinit var btnExportReport: MaterialButton
    private lateinit var expenseAdapter: AdditionalExpenseAdapter

    private var currentItems: List<AdditionalExpense> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_additional_expense)

        val targetMonth = intent.takeIf { it.hasExtra(EXTRA_TARGET_MONTH) }
            ?.getIntExtra(EXTRA_TARGET_MONTH, -1)
            ?.takeIf { it in 1..12 }
        val targetYear = intent.takeIf { it.hasExtra(EXTRA_TARGET_YEAR) }
            ?.getIntExtra(EXTRA_TARGET_YEAR, -1)
            ?.takeIf { it >= 1900 }
        if (targetMonth != null && targetYear != null) {
            selectedMonth = targetMonth
            selectedYear = targetYear
        } else {
            // Fallback to saved month from MainActivity
            val savedMonthYear = MonthContext.getSelectedMonth(this)
            selectedMonth = savedMonthYear.month
            selectedYear = savedMonthYear.year
        }

        setupToolbar()
        initViews()
        setupActions()
        loadExpenseData()
    }

    private fun setupToolbar() {
        val toolbar = findViewById<Toolbar>(R.id.toolbarAdditionalExpense)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
    }

    private fun initViews() {
        tvMonth = findViewById(R.id.tvAdditionalExpenseMonth)
        tvTotalExpense = findViewById(R.id.tvAdditionalExpenseTotal)
        rvExpenseList = findViewById(R.id.rvAdditionalExpenseList)
        btnPrevMonth = findViewById(R.id.btnAdditionalPrevMonth)
        btnNextMonth = findViewById(R.id.btnAdditionalNextMonth)
        btnAddExpense = findViewById(R.id.btnAddAdditionalExpense)
        btnExportReport = findViewById(R.id.btnExportAdditionalExpense)

        expenseAdapter = AdditionalExpenseAdapter(
            items = mutableListOf(),
            onEdit = { showExpenseDialog(it) },
            onDelete = { confirmDelete(it) }
        )
        rvExpenseList.layoutManager = LinearLayoutManager(this)
        rvExpenseList.adapter = expenseAdapter

        updateMonthLabel()
    }

    private fun setupActions() {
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

        btnAddExpense.setOnClickListener { showExpenseDialog(null) }
        btnExportReport.setOnClickListener { exportPdf() }
    }

    private fun updateMonthLabel() {
        tvMonth.text = "Tháng ${MonthContext.format(selectedMonth, selectedYear)}"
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
                val dao = AppDatabase.getDatabase(this@AdditionalExpenseActivity).additionalExpenseDao()
                // Load expenses theo debtMonth/debtYear thay vì month/year
                val items = dao.getByDebtMonth(selectedMonth, selectedYear)
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
                val totalVnd = items.sumOf { CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, sharedPref, selectedMonth, selectedYear) }

                withContext(Dispatchers.Main) {
                    currentItems = items
                    expenseAdapter.updateData(items)
                    tvTotalExpense.text = "Tổng: ${CurrencyUtils.formatAmount(totalVnd)} VND"
                    tvTotalExpense.setTextColor(getColor(R.color.expense_red))
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@AdditionalExpenseActivity, "Lỗi tải dữ liệu: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun getTruckOptions(): List<String> {
        val trucks = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet("TRUCK_LIST", emptySet())
            .orEmpty()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .sortedBy { it.lowercase(Locale.getDefault()) }
        return trucks
    }

    private fun showExpenseDialog(expense: AdditionalExpense?) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_additional_expense, null)
        val etDate = dialogView.findViewById<TextInputEditText>(R.id.etAdditionalExpenseDate)
        val etTruck = dialogView.findViewById<TextInputEditText>(R.id.etAdditionalExpenseTruck)
        val etAmount = dialogView.findViewById<TextInputEditText>(R.id.etAdditionalExpenseAmount)
        val etReason = dialogView.findViewById<TextInputEditText>(R.id.etAdditionalExpenseReason)
        val etDebtMonth = dialogView.findViewById<MaterialAutoCompleteTextView>(R.id.etDebtMonth)

        val formCalendar = Calendar.getInstance()
        
        // Setup dropdown tháng đóng nợ - CHỈ cho chọn tháng đang được trỏ
        val currentMonthText = MonthContext.format(selectedMonth, selectedYear)
        val monthOptions = mutableListOf(currentMonthText)
        val monthValues = mutableListOf(Pair(selectedMonth, selectedYear))
        
        val monthAdapter = ArrayAdapter(this, R.layout.item_currency_dropdown, monthOptions)
        etDebtMonth.setAdapter(monthAdapter)
        
        // Mặc định và bắt buộc chọn tháng hiện tại đang xem
        etDebtMonth.setText(currentMonthText, false)
        etDebtMonth.setOnClickListener { etDebtMonth.showDropDown() }
        
        if (expense != null) {
            formCalendar.timeInMillis = expense.date
            etDate.setText(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(expense.date)))
            etTruck.setText(expense.truckName)
            etTruck.setTextColor(getColor(R.color.primary_gold))
            etAmount.setText(if (expense.amount <= 0.0) "" else CurrencyUtils.formatAmount(expense.amount))
            etReason.setText(expense.reason)
            
            // Khi edit: Hiển thị tháng đóng nợ cũ nhưng cảnh báo nếu khác tháng hiện tại
            val expenseDebtMonth = MonthContext.format(expense.debtMonth, expense.debtYear)
            if (expense.debtMonth != selectedMonth || expense.debtYear != selectedYear) {
                // Nếu expense cũ đóng cho tháng khác, thêm vào dropdown để hiển thị
                val expandedOptions = listOf(expenseDebtMonth, currentMonthText).distinct()
                val expandedValues = listOf(
                    Pair(expense.debtMonth, expense.debtYear),
                    Pair(selectedMonth, selectedYear)
                ).distinct()
                
                val expandedAdapter = ArrayAdapter(this, R.layout.item_currency_dropdown, expandedOptions)
                etDebtMonth.setAdapter(expandedAdapter)
                
                // Update monthOptions và monthValues cho validation
                monthOptions.clear()
                monthOptions.addAll(expandedOptions)
                monthValues.clear()
                monthValues.addAll(expandedValues)
            }
            etDebtMonth.setText(expenseDebtMonth, false)
        } else {
            // Mặc định ngày đóng là hôm nay
            etDate.setText(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(formCalendar.time))
            etTruck.setTextColor(getColor(R.color.white))
        }

        CurrencyUtils.applyAmountFormatWatcher(etAmount)

        val truckOptions = getTruckOptions()
        etTruck.setOnClickListener {
            if (truckOptions.isEmpty()) {
                Toast.makeText(this, "Chưa có xe trong mục Thiết lập. Vui lòng thêm xe trước.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val adapter = ArrayAdapter(this, R.layout.item_currency_option_dialog, truckOptions)
            MaterialAlertDialogBuilder(this)
                .setTitle("Chọn xe")
                .setAdapter(adapter) { _, which ->
                    etTruck.setText(truckOptions[which])
                    etTruck.setTextColor(getColor(R.color.primary_gold))
                }
                .setNegativeButton("HỦY", null)
                .show()
                .also { DialogColorizer.apply(it, this) }
        }

        if (truckOptions.isEmpty() && expense == null) {
            Toast.makeText(this, "Chưa có xe trong mục Thiết lập. Vui lòng thêm xe trước khi tạo chi phí.", Toast.LENGTH_SHORT).show()
            return
        }

        etDate.setOnClickListener {
            DatePickerDialog(
                this,
                R.style.CustomDatePickerDialog,
                { _, year, month, dayOfMonth ->
                    formCalendar.set(Calendar.YEAR, year)
                    formCalendar.set(Calendar.MONTH, month)
                    formCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    etDate.setText(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(formCalendar.time))
                },
                formCalendar.get(Calendar.YEAR),
                formCalendar.get(Calendar.MONTH),
                formCalendar.get(Calendar.DAY_OF_MONTH)
            ).apply {
                show()
                // Apply colors to buttons
                getButton(DatePickerDialog.BUTTON_POSITIVE)?.setTextColor(getColor(R.color.income_green))
                getButton(DatePickerDialog.BUTTON_NEGATIVE)?.setTextColor(getColor(R.color.expense_red))
            }
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (expense == null) "Thêm chi phí phát sinh" else "Sửa chi phí phát sinh")
            .setView(dialogView)
            .setPositiveButton("LƯU", null) // Set null để tự xử lý
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this)
        
        // Tự xử lý nút LƯU để không đóng dialog khi validate fail
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val truckName = etTruck.text?.toString()?.trim().orEmpty()
            val amount = CurrencyUtils.parseAmountInput(etAmount.text?.toString().orEmpty())
            val reason = etReason.text?.toString()?.trim().orEmpty()
            val selectedDebtMonthText = etDebtMonth.text?.toString()?.trim().orEmpty()

            // Validate và hiển thị lỗi mà không đóng dialog
            if (truckName.isBlank()) {
                Toast.makeText(this, "Vui lòng chọn xe", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (truckOptions.isNotEmpty() && !truckOptions.contains(truckName)) {
                Toast.makeText(this, "Xe phải chọn từ danh sách đã thiết lập", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (amount <= 0.0) {
                Toast.makeText(this, "Chi phí phải lớn hơn 0", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (reason.isBlank()) {
                Toast.makeText(this, "Vui lòng nhập lý do", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (selectedDebtMonthText.isBlank()) {
                Toast.makeText(this, "Vui lòng chọn đóng cho tháng nào", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Parse tháng đóng nợ từ dropdown
            val selectedDebtMonthIndex = monthOptions.indexOf(selectedDebtMonthText)
            if (selectedDebtMonthIndex == -1) {
                Toast.makeText(this, "Tháng đóng nợ không hợp lệ", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val (debtMonth, debtYear) = monthValues[selectedDebtMonthIndex]
            
            // Validate: Khi tạo mới, chỉ cho phép đóng cho tháng đang được trỏ
            // Khi edit, cho phép giữ tháng cũ hoặc chuyển sang tháng hiện tại
            if (expense == null) {
                // Tạo mới: Bắt buộc phải là tháng hiện tại
                if (debtMonth != selectedMonth || debtYear != selectedYear) {
                    Toast.makeText(this, "Chỉ được đóng cho tháng ${MonthContext.format(selectedMonth, selectedYear)} đang được chọn", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
            } else {
                // Edit: Cho phép giữ tháng cũ hoặc chuyển sang tháng hiện tại
                val isOriginalMonth = (debtMonth == expense.debtMonth && debtYear == expense.debtYear)
                val isCurrentMonth = (debtMonth == selectedMonth && debtYear == selectedYear)
                
                if (!isOriginalMonth && !isCurrentMonth) {
                    Toast.makeText(this, "Chỉ được giữ nguyên hoặc chuyển sang tháng ${MonthContext.format(selectedMonth, selectedYear)}", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
            }

            // Ngày đóng và tháng đóng nợ là 2 khái niệm khác nhau
            val paymentDate = formCalendar.timeInMillis // Ngày thực tế đóng tiền
            val paymentMonth = formCalendar.get(Calendar.MONTH) + 1 // Tháng thực tế đóng tiền
            val paymentYear = formCalendar.get(Calendar.YEAR) // Năm thực tế đóng tiền

            val model = AdditionalExpense(
                id = expense?.id ?: 0,
                date = paymentDate, // Ngày thực tế đóng
                truckName = truckName,
                amount = amount,
                reason = reason,
                currency = "VND",
                month = paymentMonth, // Tháng thực tế đóng (để báo cáo)
                year = paymentYear, // Năm thực tế đóng (để báo cáo)
                debtMonth = debtMonth, // Tháng bị trừ nợ (để tính toán)
                debtYear = debtYear // Năm bị trừ nợ (để tính toán)
            )

            // Nếu validate thành công, lưu và đóng dialog
            lifecycleScope.launch(Dispatchers.IO) {
                val dao = AppDatabase.getDatabase(this@AdditionalExpenseActivity).additionalExpenseDao()
                if (expense == null) {
                    dao.insert(model)
                } else {
                    dao.update(model)
                }
                withContext(Dispatchers.Main) { 
                    loadExpenseData()
                    dialog.dismiss() // Chỉ đóng dialog khi thành công
                }
            }
        }
    }

    // applyAmountFormatWatcher moved to CurrencyUtils.applyAmountFormatWatcher()

    private fun confirmDelete(expense: AdditionalExpense) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Xóa chi phí")
            .setMessage("Bạn có chắc muốn xóa khoản chi này?")
            .setPositiveButton("XÓA") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    AppDatabase.getDatabase(this@AdditionalExpenseActivity)
                        .additionalExpenseDao()
                        .delete(expense)
                    withContext(Dispatchers.Main) { loadExpenseData() }
                }
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this, positiveColor = R.color.expense_red)
    }

    private fun exportPdf() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                if (currentItems.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@AdditionalExpenseActivity, "Không có dữ liệu để xuất", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val monthFolder = File(getExternalFilesDir(null), "thang_$selectedMonth")
                if (!monthFolder.exists() && !monthFolder.mkdirs()) {
                    throw IllegalStateException("Không thể tạo thư mục lưu báo cáo")
                }

                val file = File(monthFolder, "Chi_phi_phat_sinh_${selectedMonth}_${selectedYear}.pdf")
                buildPdf(file, currentItems)

                withContext(Dispatchers.Main) {
                    val uri: Uri = FileProvider.getUriForFile(
                        this@AdditionalExpenseActivity,
                        "com.example.manager.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo chi phí phát sinh"))
                    Toast.makeText(this@AdditionalExpenseActivity, "Xuất file thành công", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@AdditionalExpenseActivity, "Xuất file lỗi: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun buildPdf(file: File, items: List<AdditionalExpense>) {
        val document = PdfDocument()
        val pageWidth = 1240
        val pageHeight = 1754
        val margin = 56
        val tableWidth = pageWidth - margin * 2
        val rowHeight = 56f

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
        val headerBgPaint = Paint().apply {
            color = Color.rgb(255, 245, 204)
        }
        val zebraPaint = Paint().apply {
            color = Color.rgb(251, 251, 251)
        }
        val linePaint = Paint().apply {
            color = Color.rgb(210, 210, 210)
            strokeWidth = 1f
        }

        val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val formatter = NumberFormat.getInstance(Locale("vi", "VN"))
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)

        val totalExpenseVnd = items.sumOf { CurrencyUtils.convertToVndWithMonthlyRate(it.amount, it.currency, sharedPref, selectedMonth, selectedYear) }
        val sortedItems = items.sortedBy { it.date }

        val columns = listOf("Ngày", "Xe", "Lý do", "Chi phí")
        val colRatios = floatArrayOf(0.16f, 0.24f, 0.40f, 0.20f)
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

        // Multi-page PDF generation
        val maxContentY = pageHeight - 70f
        var pageNumber = 1
        var currentPage = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = currentPage.canvas

        canvas.drawColor(Color.WHITE)
        canvas.drawText("BAO CAO CHI PHI PHAT SINH", margin.toFloat(), 96f, titlePaint)
        canvas.drawText("Tháng ${String.format(Locale.getDefault(), "%02d/%d", selectedMonth, selectedYear)}", margin.toFloat(), 132f, infoPaint)
        canvas.drawText("Ngày xuất: $generatedAt", margin.toFloat(), 160f, infoPaint)
        canvas.drawText("Tổng chi: ${formatter.format(totalExpenseVnd)}", margin.toFloat(), 188f, infoPaint)

        var y = 250f

        // Draw header
        fun drawTableHeader(c: android.graphics.Canvas, startY: Float): Float {
            var hx = margin.toFloat()
            c.drawRoundRect(margin.toFloat(), startY, (margin + tableWidth).toFloat(), startY + 46f, 10f, 10f, headerBgPaint)
            val baseline = startY + 31f
            columns.forEachIndexed { index, title ->
                c.drawText(title, hx + 8f, baseline, headerPaint)
                hx += colWidths[index]
            }
            return startY + 62f
        }

        y = drawTableHeader(canvas, y)

        sortedItems.forEachIndexed { index, item ->
            if (y + rowHeight > maxContentY) {
                // Finish current page and start a new one
                document.finishPage(currentPage)
                pageNumber++
                currentPage = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = currentPage.canvas
                canvas.drawColor(Color.WHITE)
                y = drawTableHeader(canvas, margin.toFloat() + 20f)
            }

            if (index % 2 == 0) {
                canvas.drawRect(margin.toFloat(), y - 20f, (pageWidth - margin).toFloat(), y + 24f, zebraPaint)
            }

            val values = listOf(
                dateFmt.format(Date(item.date)),
                item.truckName,
                item.reason,
                formatter.format(CurrencyUtils.convertToVnd(item.amount, item.currency, sharedPref))
            )

            var cellX = margin.toFloat()
            values.forEachIndexed { valueIndex, value ->
                val clipped = when {
                    valueIndex == 1 && value.length > 20 -> value.take(17) + "..."
                    valueIndex == 2 && value.length > 32 -> value.take(29) + "..."
                    else -> value
                }
                canvas.drawText(clipped, cellX + 8f, y, cellPaint)
                cellX += colWidths[valueIndex]
            }

            canvas.drawLine(margin.toFloat(), y + 16f, (pageWidth - margin).toFloat(), y + 16f, linePaint)
            y += rowHeight
        }

        document.finishPage(currentPage)
        file.outputStream().use { output -> document.writeTo(output) }
        document.close()
    }
}
