package com.example.manager

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.example.manager.data.AppDatabase
import com.example.manager.data.FuelAgent
import com.example.manager.data.Trip
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class FuelManagementActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private lateinit var agentListContainer: LinearLayout
    private val selectedCalendar = Calendar.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fuel_management)

        val targetMonth = intent.takeIf { it.hasExtra(EXTRA_TARGET_MONTH) }
            ?.getIntExtra(EXTRA_TARGET_MONTH, -1)
            ?.takeIf { it in 1..12 }
        val targetYear = intent.takeIf { it.hasExtra(EXTRA_TARGET_YEAR) }
            ?.getIntExtra(EXTRA_TARGET_YEAR, -1)
            ?.takeIf { it >= 1900 }
        if (targetMonth != null && targetYear != null) {
            selectedCalendar.set(Calendar.MONTH, targetMonth - 1)
            selectedCalendar.set(Calendar.YEAR, targetYear)
        } else {
            // Fallback to saved month from MainActivity
            val savedMonthYear = MonthContext.getSelectedMonth(this)
            selectedCalendar.set(Calendar.YEAR, savedMonthYear.year)
            selectedCalendar.set(Calendar.MONTH, savedMonthYear.month - 1)
        }

        val toolbar = findViewById<Toolbar>(R.id.toolbarFuel)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        agentListContainer = findViewById(R.id.agentListContainer)

        findViewById<MaterialButton>(R.id.btnAddAgent).setOnClickListener {
            showAddAgentDialog()
        }

        findViewById<MaterialButton>(R.id.btnFuelReport).setOnClickListener {
            exportFuelReport()
        }

        loadAgents()
    }

    override fun onResume() {
        super.onResume()
        loadAgents()
    }

    private fun loadAgents() {
        lifecycleScope.launch(Dispatchers.IO) {
            val agents = AppDatabase.getDatabase(this@FuelManagementActivity).fuelAgentDao().getAll()
            withContext(Dispatchers.Main) {
                renderAgentCards(agents)
            }
        }
    }

    private fun renderAgentCards(agents: List<FuelAgent>) {
        agentListContainer.removeAllViews()
        if (agents.isEmpty()) {
            val emptyTv = TextView(this)
            emptyTv.text = "Chưa có đại lý nào. Nhấn biểu tượng + để thêm."
            emptyTv.setTextColor(getColor(R.color.text_secondary))
            emptyTv.textAlignment = View.TEXT_ALIGNMENT_CENTER
            emptyTv.setPadding(0, 60, 0, 60)
            agentListContainer.addView(emptyTv)
            return
        }

        for (agent in agents) {
            val card = createAgentCard(agent)
            agentListContainer.addView(card)
        }
    }

    private fun createAgentCard(agent: FuelAgent): View {
        val card = MaterialCardView(this)
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(0, 0, 0, 24)
        card.layoutParams = params
        card.cardElevation = 4f
        card.radius = 24f
        card.setCardBackgroundColor(getColor(R.color.dark_surface))
        card.strokeWidth = 1
        card.strokeColor = getColor(R.color.accent_blue)

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.HORIZONTAL
        layout.setPadding(50, 50, 50, 50)
        layout.gravity = android.view.Gravity.CENTER_VERTICAL

        val icon = TextView(this)
        icon.text = "⛽"
        icon.textSize = 24f

        val textView = TextView(this)
        textView.text = agent.name
        textView.setTextColor(getColor(R.color.white))
        textView.textSize = 18f
        textView.setTypeface(null, android.graphics.Typeface.BOLD)
        textView.setPadding(30, 0, 0, 0)
        textView.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        val arrow = TextView(this)
        arrow.text = "❯"
        arrow.setTextColor(getColor(R.color.accent_blue))

        layout.addView(icon)
        layout.addView(textView)
        layout.addView(arrow)

        card.addView(layout)

        card.setOnClickListener {
            val intent = Intent(this, FuelAgentDetailActivity::class.java)
            intent.putExtra("AGENT_NAME", agent.name)
            intent.putExtra("AGENT_ID", agent.id)
            startActivity(intent)
        }

        card.setOnLongClickListener {
            confirmDeleteAgent(agent)
            true
        }

        return card
    }

    private fun showAddAgentDialog() {
        val input = TextInputEditText(this).apply {
            hint = "TÊN ĐẠI LÝ (VD: PETROLIMEX SỐ 1)"
            setPadding(64, 40, 64, 40)
            setTextColor(getColor(R.color.white))
            backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.primary_gold))
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Thêm Đại Lý")
            .setView(input)
            .setPositiveButton("LƯU") { _, _ ->
                val name = input.text.toString().trim().uppercase(Locale.getDefault())
                if (name.isNotEmpty()) {
                    saveAgent(name)
                }
            }
            .setNegativeButton("HỦY", null)
            .create()
        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun saveAgent(name: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            AppDatabase.getDatabase(this@FuelManagementActivity).fuelAgentDao().insert(FuelAgent(name = name))
            withContext(Dispatchers.Main) {
                Toast.makeText(this@FuelManagementActivity, "Đã thêm đại lý", Toast.LENGTH_SHORT).show()
                loadAgents()
            }
        }
    }

    private fun confirmDeleteAgent(agent: FuelAgent) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Xóa Đại Lý")
            .setMessage("Bạn có chắc chắn muốn xóa đại lý \"${agent.name}\"?")
            .setPositiveButton("XÓA") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    AppDatabase.getDatabase(this@FuelManagementActivity).fuelAgentDao().delete(agent)
                    withContext(Dispatchers.Main) {
                        loadAgents()
                    }
                }
            }
            .setNegativeButton("HỦY", null)
            .create()
        dialog.show()
        DialogColorizer.apply(dialog, this, positiveColor = R.color.expense_red)
    }

    private fun exportFuelReport() {
        val month = selectedCalendar.get(Calendar.MONTH) + 1
        val year = selectedCalendar.get(Calendar.YEAR)

        lifecycleScope.launch(Dispatchers.IO) {
            val trips = AppDatabase.getDatabase(this@FuelManagementActivity).tripDao().getAllTripsByMonth(month, year)
            val tripsByAgent = trips.filter { !it.fuelAgent.isNullOrEmpty() }.groupBy { it.fuelAgent!! }

            if (trips.isEmpty() || tripsByAgent.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@FuelManagementActivity, "Không có dữ liệu xăng dầu tháng $month/$year", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val monthFolder = File(getExternalFilesDir(null), "thang_$month")
            if (!monthFolder.exists() && !monthFolder.mkdirs()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@FuelManagementActivity, "Không thể tạo thư mục lưu báo cáo", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val fileName = "Bao_cao_xang_dau_${month}_${year}.pdf"
            val file = File(monthFolder, fileName)

            try {
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
                buildFuelPdf(file, tripsByAgent, month, year, sharedPref)
                withContext(Dispatchers.Main) {
                    val uri: Uri = FileProvider.getUriForFile(
                        this@FuelManagementActivity,
                        "${packageName}.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Báo cáo xăng dầu tháng $month/$year")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo xăng dầu"))
                    Toast.makeText(this@FuelManagementActivity, "Đã xuất PDF: $fileName", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@FuelManagementActivity, "Lỗi xuất PDF: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun buildFuelPdf(
        file: File,
        tripsByAgent: Map<String, List<Trip>>,
        month: Int,
        year: Int,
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
            color = Color.BLACK
            textSize = 34f
            isFakeBoldText = true
        }
        val infoPaint = Paint().apply {
            color = Color.rgb(90, 90, 90)
            textSize = 18f
        }
        val sectionTitlePaint = Paint().apply {
            color = Color.rgb(20, 80, 160)
            textSize = 22f
            isFakeBoldText = true
        }
        val headerPaint = Paint().apply {
            color = Color.rgb(30, 30, 30)
            textSize = 16f
            isFakeBoldText = true
        }
        val cellPaint = Paint().apply {
            color = Color.BLACK
            textSize = 14f
        }
        val amountPaint = Paint(cellPaint).apply {
            textAlign = Paint.Align.RIGHT
        }
        val linePaint = Paint().apply {
            color = Color.rgb(210, 210, 210)
            strokeWidth = 1f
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
        val agentBgPaint = Paint().apply {
            color = Color.rgb(230, 242, 255)
        }
        val subtotalPaint = Paint().apply {
            color = Color.rgb(40, 100, 40)
            textSize = 17f
            isFakeBoldText = true
        }
        val grandTotalPaint = Paint().apply {
            color = Color.rgb(180, 0, 0)
            textSize = 20f
            isFakeBoldText = true
        }
        val footerPaint = Paint().apply {
            color = Color.rgb(110, 110, 110)
            textSize = 12f
        }

        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

        val columns = listOf("STT", "Ngày đổ", "Tên xe", "Tiền xăng", "Tiền tệ")
        val colRatios = floatArrayOf(0.07f, 0.20f, 0.28f, 0.25f, 0.20f)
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

        // Tổng quan tất cả
        val allTrips = tripsByAgent.values.flatten()
        val grandTotalFuelVnd = allTrips.sumOf { CurrencyUtils.convertToVndWithMonthlyRate(it.fuelCost, it.fuelCurrency, sharedPref, it.month, it.year) }
        val grandTotalTrips = allTrips.size

        var pageNumber = 1

        fun startNewPage(): Pair<PdfDocument.Page, Canvas> {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // Header banner
            canvas.drawRoundRect(
                margin.toFloat(), 36f,
                (pageWidth - margin).toFloat(), 160f,
                18f, 18f, sectionBgPaint
            )
            canvas.drawText("BÁO CÁO XĂNG DẦU THÁNG ${String.format("%02d/%d", month, year)}", (margin + 20).toFloat(), 82f, titlePaint)
            canvas.drawText("Ngày xuất: $generatedAt", (margin + 20).toFloat(), 114f, infoPaint)
            canvas.drawText("Tổng: $grandTotalTrips chuyến | ${CurrencyUtils.formatAmount(grandTotalFuelVnd)} VND", (margin + 20).toFloat(), 144f, infoPaint)
            canvas.drawText("Trang $pageNumber", (pageWidth - margin - 120).toFloat(), 82f, infoPaint)

            return page to canvas
        }

        var (page, canvas) = startNewPage()
        var y = 182f

        // Sắp xếp agents theo tên
        val sortedAgents = tripsByAgent.toList().sortedBy { it.first }

        for ((agentName, agentTrips) in sortedAgents) {
            // Sắp xếp chuyến theo ngày tăng dần (đầu tháng → cuối tháng)
            val sortedTrips = agentTrips.sortedBy { it.date }

            val agentTotalVnd = sortedTrips.sumOf { CurrencyUtils.convertToVndWithMonthlyRate(it.fuelCost, it.fuelCurrency, sharedPref, it.month, it.year) }

            // Check space cho agent header
            if (y + 80 > tableBottom) {
                canvas.drawText("Quản Lý Đội Xe - Báo cáo xăng dầu", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
                document.finishPage(page)
                pageNumber++
                val newPage = startNewPage()
                page = newPage.first
                canvas = newPage.second
                y = 182f
            }

            // Agent section header
            canvas.drawRoundRect(
                margin.toFloat(), y,
                (pageWidth - margin).toFloat(), y + 42f,
                10f, 10f, agentBgPaint
            )
            canvas.drawText("⛽ ĐẠI LÝ: $agentName", (margin + 12).toFloat(), y + 28f, sectionTitlePaint)
            y += 54f

            // Table header
            if (y + 50 > tableBottom) {
                canvas.drawText("Quản Lý Đội Xe - Báo cáo xăng dầu", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
                document.finishPage(page)
                pageNumber++
                val newPage = startNewPage()
                page = newPage.first
                canvas = newPage.second
                y = 182f
            }

            canvas.drawRoundRect(
                margin.toFloat(), y,
                (margin + tableWidth).toFloat(), y + 38f,
                8f, 8f, headerBgPaint
            )

            var x = margin.toFloat()
            columns.forEachIndexed { i, title ->
                canvas.drawText(title, x + 8f, y + 26f, headerPaint)
                x += colWidths[i]
            }
            y += 48f

            // Rows
            sortedTrips.forEachIndexed { index, trip ->
                if (y + rowHeight > tableBottom) {
                    canvas.drawText("Quản Lý Đội Xe - Báo cáo xăng dầu", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
                    document.finishPage(page)
                    pageNumber++
                    val newPage = startNewPage()
                    page = newPage.first
                    canvas = newPage.second
                    y = 182f
                }

                if (index % 2 == 0) {
                    canvas.drawRect(
                        margin.toFloat(), y - 18f,
                        (pageWidth - margin).toFloat(), y + 24f,
                        zebraPaint
                    )
                }

                val fuelVnd = CurrencyUtils.convertToVndWithMonthlyRate(trip.fuelCost, trip.fuelCurrency, sharedPref, trip.month, trip.year)
                val values = listOf(
                    (index + 1).toString(),
                    dateFormat.format(Date(trip.date)),
                    trip.truckName,
                    CurrencyUtils.formatAmount(fuelVnd),
                    "${CurrencyUtils.formatAmount(trip.fuelCost)} ${trip.fuelCurrency}"
                )

                var cellX = margin.toFloat()
                values.forEachIndexed { i, value ->
                    val clipped = when {
                        i == 2 && value.length > 26 -> value.take(23) + "..."
                        else -> value
                    }
                    if (i == 3) {
                        canvas.drawText(clipped, cellX + colWidths[i] - 10f, y, amountPaint)
                    } else {
                        canvas.drawText(clipped, cellX + 8f, y, cellPaint)
                    }
                    cellX += colWidths[i]
                }

                canvas.drawLine(margin.toFloat(), y + 16f, (pageWidth - margin).toFloat(), y + 16f, linePaint)
                y += rowHeight
            }

            // Subtotal per agent
            if (y + 36 > tableBottom) {
                canvas.drawText("Quản Lý Đội Xe - Báo cáo xăng dầu", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
                document.finishPage(page)
                pageNumber++
                val newPage = startNewPage()
                page = newPage.first
                canvas = newPage.second
                y = 182f
            }

            canvas.drawText(
                "Tổng $agentName: ${sortedTrips.size} chuyến — ${CurrencyUtils.formatAmount(agentTotalVnd)} VND",
                (margin + 8).toFloat(), y + 6f, subtotalPaint
            )
            y += 42f
        }

        // Grand total at the end
        if (y + 56 > tableBottom) {
            canvas.drawText("Quản Lý Đội Xe - Báo cáo xăng dầu", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
            document.finishPage(page)
            pageNumber++
            val newPage = startNewPage()
            page = newPage.first
            canvas = newPage.second
            y = 182f
        }

        canvas.drawLine(margin.toFloat(), y, (pageWidth - margin).toFloat(), y, Paint().apply {
            color = Color.rgb(180, 0, 0); strokeWidth = 2f
        })
        y += 30f
        canvas.drawText(
            "TỔNG KẾT THÁNG ${String.format("%02d/%d", month, year)}: $grandTotalTrips lượt đổ — ${CurrencyUtils.formatAmount(grandTotalFuelVnd)} VND",
            (margin + 8).toFloat(), y, grandTotalPaint
        )

        // Footer
        canvas.drawText("Quản Lý Đội Xe - Báo cáo xăng dầu", margin.toFloat(), (pageHeight - 36).toFloat(), footerPaint)
        document.finishPage(page)

        FileOutputStream(file).use { output ->
            document.writeTo(output)
        }
        document.close()
    }
}
