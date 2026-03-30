package com.example.manager

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.text.InputFilter
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class PriceManagementActivity : AppCompatActivity() {

    private lateinit var rvPriceList: RecyclerView
    private lateinit var etKipRate: TextInputEditText
    private lateinit var etThbRate: TextInputEditText
    private val PREF_PRICE_DATA = "PRICE_DATA_JSON"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_price_management)

        setSupportActionBar(findViewById(R.id.toolbarPrice))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbarPrice).setNavigationOnClickListener { finish() }

        rvPriceList = findViewById(R.id.rvPriceList)
        rvPriceList.layoutManager = LinearLayoutManager(this)
        etKipRate = findViewById(R.id.etKipRate)
        etThbRate = findViewById(R.id.etThbRate)

        findViewById<MaterialButton>(R.id.btnSaveRates).setOnClickListener {
            showEditRatesDialog()
        }

        findViewById<MaterialButton>(R.id.btnAddProduct).setOnClickListener {
            showEditDialog(null, -1)
        }

        findViewById<MaterialButton>(R.id.btnExportExcel).setOnClickListener {
            exportAndSharePdf()
        }

        loadExchangeRates()
        loadPriceData()
    }

    private fun loadExchangeRates() {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        etKipRate.setText(CurrencyUtils.formatRate(CurrencyUtils.getKipToVndRate(sharedPref)))
        etThbRate.setText(CurrencyUtils.formatRate(CurrencyUtils.getThbToVndRate(sharedPref)))
    }

    private fun showEditRatesDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_rates, null)
        val etDialogKipRate = dialogView.findViewById<TextInputEditText>(R.id.etDialogKipRate)
        val etDialogThbRate = dialogView.findViewById<TextInputEditText>(R.id.etDialogThbRate)

        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        etDialogKipRate.setText(CurrencyUtils.formatRate(CurrencyUtils.getKipToVndRate(sharedPref)))
        etDialogThbRate.setText(CurrencyUtils.formatRate(CurrencyUtils.getThbToVndRate(sharedPref)))

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Chỉnh sửa tỷ giá")
            .setMessage("Nhập tỷ giá (tối đa 3 số thập phân). VD: 5.635")
            .setView(dialogView)
            .setPositiveButton("CẬP NHẬT", null)
            .setNegativeButton("HỦY", null)
            .create()

        fun String?.toRateDoubleOrNull(): Double? {
            val text = this?.trim()?.replace("\u00A0", "")?.replace(" ", "") ?: return null
            if (text.isEmpty()) return null

            val normalized = when {
                text.contains(".") && text.contains(",") ->
                    // ví dụ 1.275,50 => 1275.50
                    text.replace(".", "").replace(",", ".")
                text.contains(",") && !text.contains(".") -> {
                    // nếu nhiều dấu phẩy có thể là group separator (750,000) hoặc decimal (5,635)
                    val parts = text.split(",")
                    if (parts.size > 1 && parts.last().length in 1..3 && parts.dropLast(1).all { it.length == 3 }) {
                        // nhóm hàng nghìn: 750,000 => 750000
                        text.replace(",", "")
                    } else {
                        // decimal: 5,635 => 5.635
                        text.replace(",", ".")
                    }
                }
                else -> text
            }
            return normalized.toDoubleOrNull()
        }

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val kipRate = etDialogKipRate.text.toString().toRateDoubleOrNull()
                val thbRate = etDialogThbRate.text.toString().toRateDoubleOrNull()

                if (kipRate == null || thbRate == null || kipRate < 0 || thbRate < 0) {
                    Toast.makeText(this, "Vui lòng nhập tỷ giá hợp lệ (≥ 0)", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                // Làm tròn 3 chữ số thập phân trước khi lưu
                val roundedKip = CurrencyUtils.roundRate(kipRate)
                val roundedThb = CurrencyUtils.roundRate(thbRate)

                CurrencyUtils.saveRates(sharedPref, roundedKip, roundedThb)
                loadExchangeRates()
                Toast.makeText(this, "Đã cập nhật tỷ giá: KIP=${CurrencyUtils.formatRate(roundedKip)}, THB=${CurrencyUtils.formatRate(roundedThb)}", Toast.LENGTH_LONG).show()
                dialog.dismiss()
            }
        }

        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun loadPriceData() {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        val jsonData = sharedPref.getString(PREF_PRICE_DATA, "[]")
        val dataArray = JSONArray(jsonData)
        
        val items = mutableListOf<JSONObject>()
        for (i in 0 until dataArray.length()) {
            items.add(dataArray.getJSONObject(i))
        }
        
        rvPriceList.adapter = PriceAdapter(items) { position, action ->
            if (action == "MORE") {
                showActionOptions(items[position], position)
            }
        }
    }

    private fun showActionOptions(item: JSONObject, position: Int) {
        val actionView = LayoutInflater.from(this).inflate(R.layout.dialog_route_actions, null)
        val btnEdit = actionView.findViewById<MaterialButton>(R.id.btnActionEditRoute)
        val btnDelete = actionView.findViewById<MaterialButton>(R.id.btnActionDeleteRoute)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(item.getString("name"))
            .setView(actionView)
            .setNegativeButton("ĐÓNG", null)
            .create()

        btnEdit.setOnClickListener {
            dialog.dismiss()
            showEditDialog(item, position)
        }
        btnDelete.setOnClickListener {
            dialog.dismiss()
            confirmDelete(position)
        }

        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun showEditDialog(item: JSONObject?, position: Int) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_product, null)
        val etName = dialogView.findViewById<EditText>(R.id.etAddProductName)
        val etPrice = dialogView.findViewById<EditText>(R.id.etAddProductPrice)
        val etIncome = dialogView.findViewById<EditText>(R.id.etAddProductIncome)
        etName.filters = arrayOf(InputFilter.AllCaps())
        CurrencyUtils.applyAmountFormatWatcher(etPrice)
        CurrencyUtils.applyAmountFormatWatcher(etIncome)

        item?.let {
            etName.setText(it.getString("name"))
            etPrice.setText(it.getString("price"))
            etIncome.setText(it.optString("income"))
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (item == null) "Thêm chặng đi" else "Sửa chặng đi")
            .setView(dialogView)
            .setPositiveButton("LƯU", null) // null để chặn auto-dismiss
            .setNegativeButton("HỦY", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = normalizeRouteName(etName.text?.toString())
                val price = etPrice.text.toString().trim()
                val income = etIncome.text.toString().trim()

                if (name.isEmpty()) {
                    Toast.makeText(this, "Vui lòng nhập tên chặng đi", Toast.LENGTH_SHORT).show()
                    etName.requestFocus()
                    return@setOnClickListener
                }
                if (price.isEmpty()) {
                    Toast.makeText(this, "Vui lòng nhập chi phí tài xế", Toast.LENGTH_SHORT).show()
                    etPrice.requestFocus()
                    return@setOnClickListener
                }
                if (income.isEmpty()) {
                    Toast.makeText(this, "Vui lòng nhập tiền thu về", Toast.LENGTH_SHORT).show()
                    etIncome.requestFocus()
                    return@setOnClickListener
                }

                // Check trùng tên route khi thêm mới
                if (position == -1 && isDuplicateRoute(name)) {
                    Toast.makeText(this, "Chặng đi \"$name\" đã tồn tại", Toast.LENGTH_SHORT).show()
                    etName.requestFocus()
                    return@setOnClickListener
                }

                updateRouteFee(name, price, income, position)
                dialog.dismiss()
            }
        }

        dialog.show()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        DialogColorizer.apply(dialog, this)
    }

    private fun isDuplicateRoute(name: String): Boolean {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        val jsonData = sharedPref.getString(PREF_PRICE_DATA, "[]")
        val dataArray = JSONArray(jsonData)
        for (i in 0 until dataArray.length()) {
            val existing = dataArray.optJSONObject(i)?.optString("name", "")?.trim() ?: ""
            if (existing.equals(name, ignoreCase = true)) return true
        }
        return false
    }



    private fun normalizeRouteName(raw: String?): String {
        return raw.orEmpty().trim().uppercase(Locale.getDefault())
    }

    private fun updateRouteFee(name: String, price: String, income: String, position: Int) {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        val jsonData = sharedPref.getString(PREF_PRICE_DATA, "[]")
        val dataArray = JSONArray(jsonData)

        val routeFee = JSONObject().apply {
            put("name", name)
            put("price", CurrencyUtils.formatAmount(CurrencyUtils.parseAmountInput(price)))
            put("income", CurrencyUtils.formatAmount(CurrencyUtils.parseAmountInput(income)))
        }

        if (position == -1) {
            dataArray.put(routeFee)
        } else {
            dataArray.put(position, routeFee)
        }

        sharedPref.edit().putString(PREF_PRICE_DATA, dataArray.toString()).commit()
        loadPriceData()
    }

    private fun confirmDelete(position: Int) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Xác nhận xóa")
            .setMessage("Bạn có chắc chắn muốn xóa chặng đi này không?")
            .setPositiveButton("XÓA") { _, _ ->
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
                val jsonData = sharedPref.getString(PREF_PRICE_DATA, "[]")
                val dataArray = JSONArray(jsonData)
                
                val newList = JSONArray()
                for (i in 0 until dataArray.length()) {
                    if (i != position) newList.put(dataArray[i])
                }

                sharedPref.edit().putString(PREF_PRICE_DATA, newList.toString()).commit()
                loadPriceData()
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this, positiveColor = R.color.expense_red)
    }

    private fun exportAndSharePdf() {
        try {
            val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
            val jsonData = sharedPref.getString(PREF_PRICE_DATA, "[]")
            val dataArray = JSONArray(jsonData)

            if (dataArray.length() == 0) {
                Toast.makeText(this, "Không có dữ liệu để xuất", Toast.LENGTH_SHORT).show()
                return
            }

            val current = Calendar.getInstance()
            val month = current.get(Calendar.MONTH) + 1
            val year = current.get(Calendar.YEAR)
            val monthFolder = File(getExternalFilesDir(null), "thang_$month")
            if (!monthFolder.exists() && !monthFolder.mkdirs()) {
                throw IllegalStateException("Không thể tạo thư mục lưu báo cáo")
            }
            val fileName = "bang_gia_${month}_${year}.pdf"
            val file = File(monthFolder, fileName)
            buildPricePdf(
                file = file,
                dataArray = dataArray,
                kipRate = CurrencyUtils.getKipToVndRate(sharedPref),
                thbRate = CurrencyUtils.getThbToVndRate(sharedPref)
            )

            Toast.makeText(this, "Xuất PDF thành công!", Toast.LENGTH_LONG).show()

            val contentUri: Uri = FileProvider.getUriForFile(this, "com.example.manager.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Chia sẻ PDF thiết lập giá"))
        } catch (e: Exception) {
            Toast.makeText(this, "Lỗi: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildPricePdf(file: File, dataArray: JSONArray, kipRate: Double, thbRate: Double) {
        val document = PdfDocument()
        val pageWidth = 1240
        val pageHeight = 1754
        val margin = 56
        val rowHeight = 64
        val tableWidth = pageWidth - (margin * 2)

        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 36f
            isFakeBoldText = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(90, 90, 90)
            textSize = 18f
        }
        val headerPaint = Paint().apply {
            color = Color.rgb(32, 32, 32)
            textSize = 18f
            isFakeBoldText = true
        }
        val cellPaint = Paint().apply {
            color = Color.BLACK
            textSize = 17f
        }
        val amountPaint = Paint(cellPaint).apply {
            textAlign = Paint.Align.RIGHT
        }
        val linePaint = Paint().apply {
            color = Color.rgb(220, 220, 220)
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

        val columns = listOf("STT", "Chang di", "Phi tai xe (VND)", "Thu ve (VND)")
        val colWidths = intArrayOf(80, 560, 280, 320)

        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

        var pageNumber = 1
        var index = 0

        while (index < dataArray.length()) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            canvas.drawRoundRect(
                margin.toFloat(),
                44f,
                (pageWidth - margin).toFloat(),
                152f,
                18f,
                18f,
                sectionPaint
            )

            canvas.drawText("BANG PHI CHANG DI", (margin + 20).toFloat(), 92f, titlePaint)
            canvas.drawText(
                "Ngay xuat: $generatedAt",
                (margin + 20).toFloat(),
                126f,
                subtitlePaint
            )
            canvas.drawText(
                "Ty gia: 1 KIP = ${CurrencyUtils.formatRate(kipRate)} VND | 1 THB = ${CurrencyUtils.formatRate(thbRate)} VND",
                (margin + 20).toFloat(),
                152f,
                subtitlePaint
            )
            canvas.drawText("Trang $pageNumber", (pageWidth - margin - 120).toFloat(), 86f, subtitlePaint)

            var y = 214f
            canvas.drawRoundRect(
                margin.toFloat(),
                y,
                (margin + tableWidth).toFloat(),
                y + 40f,
                10f,
                10f,
                headerBgPaint
            )

            var x = margin.toFloat()
            val headerBaseline = y + 30f

            columns.forEachIndexed { i, col ->
                val textX = if (i == 2 || i == 3) x + colWidths[i] - 10f else x + 8f
                if (i == 2 || i == 3) {
                    val rightHeaderPaint = Paint(headerPaint).apply { textAlign = Paint.Align.RIGHT }
                    canvas.drawText(col, textX, headerBaseline, rightHeaderPaint)
                } else {
                    canvas.drawText(col, textX, headerBaseline, headerPaint)
                }
                x += colWidths[i]
            }

            y += 48f

            while (index < dataArray.length() && y + rowHeight < pageHeight - 80) {
                val obj = dataArray.getJSONObject(index)
                if (index % 2 == 0) {
                    canvas.drawRect(
                        margin.toFloat(),
                        y - 24f,
                        (pageWidth - margin).toFloat(),
                        y + 30f,
                        zebraPaint
                    )
                }

                val stt = (index + 1).toString()
                val routeName = obj.optString("name")
                val driverFee = obj.optString("price")
                val income = obj.optString("income")

                val sttX = margin + 8f
                val routeX = margin + colWidths[0] + 8f
                val driverFeeRight = (margin + colWidths[0] + colWidths[1] + colWidths[2] - 10).toFloat()
                val incomeRight = (margin + colWidths[0] + colWidths[1] + colWidths[2] + colWidths[3] - 10).toFloat()

                canvas.drawText(stt, sttX, y, cellPaint)
                val clippedName = if (routeName.length > 44) routeName.take(41) + "..." else routeName
                canvas.drawText(clippedName, routeX, y, cellPaint)
                canvas.drawText(driverFee, driverFeeRight, y, amountPaint)
                canvas.drawText(income, incomeRight, y, amountPaint)

                canvas.drawLine(margin.toFloat(), y + 18f, (pageWidth - margin).toFloat(), y + 18f, linePaint)
                y += rowHeight
                index++
            }

            canvas.drawText(
                "Quan Ly Doi Xe - Bang phi chang di xuat tu ung dung",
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
}