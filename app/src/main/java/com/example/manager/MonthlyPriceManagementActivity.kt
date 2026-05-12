package com.example.manager

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import java.util.Calendar
import java.util.Locale

/**
 * Quản lý giá theo tháng riêng biệt
 * Mỗi tháng có bảng giá riêng, không ảnh hưởng lẫn nhau
 */
class MonthlyPriceManagementActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private var selectedMonth = Calendar.getInstance().get(Calendar.MONTH) + 1
    private var selectedYear = Calendar.getInstance().get(Calendar.YEAR)

    private lateinit var tvMonthTitle: TextView
    private lateinit var rvPriceList: RecyclerView
    private lateinit var etKipRate: TextInputEditText
    private lateinit var etThbRate: TextInputEditText
    private lateinit var btnPrevMonth: MaterialButton
    private lateinit var btnNextMonth: MaterialButton
    private lateinit var btnAddRoute: MaterialButton
    private lateinit var btnCopyFromPrevious: MaterialButton
    private lateinit var btnEditCurrencyRates: MaterialButton
    private lateinit var priceAdapter: MonthlyPriceAdapter

    private lateinit var sharedPref: android.content.SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_monthly_price_management)

        // Lấy tháng từ intent hoặc sử dụng tháng hiện tại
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

        sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)

        setupToolbar()
        initViews()
        setupActions()
        loadData()
    }

    private fun setupToolbar() {
        setSupportActionBar(findViewById(R.id.toolbarMonthlyPrice))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Bảng giá theo tháng"
        findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbarMonthlyPrice)
            .setNavigationOnClickListener { finish() }
    }

    private fun initViews() {
        tvMonthTitle = findViewById(R.id.tvMonthlyPriceTitle)
        rvPriceList = findViewById(R.id.rvMonthlyPriceList)
        etKipRate = findViewById(R.id.etMonthlyKipRate)
        etThbRate = findViewById(R.id.etMonthlyThbRate)
        btnPrevMonth = findViewById(R.id.btnMonthlyPricePrev)
        btnNextMonth = findViewById(R.id.btnMonthlyPriceNext)
        btnAddRoute = findViewById(R.id.btnAddMonthlyRoute)
        btnCopyFromPrevious = findViewById(R.id.btnCopyFromPrevious)
        btnEditCurrencyRates = findViewById(R.id.btnEditCurrencyRates)

        rvPriceList.layoutManager = LinearLayoutManager(this)
        priceAdapter = MonthlyPriceAdapter(
            routes = emptyList(),
            onEdit = { showEditRouteDialog(it) },
            onDelete = { confirmDeleteRoute(it) }
        )
        rvPriceList.adapter = priceAdapter
    }

    private fun setupActions() {
        btnPrevMonth.setOnClickListener {
            if (selectedMonth == 1) {
                selectedMonth = 12
                selectedYear -= 1
            } else {
                selectedMonth -= 1
            }
            loadData()
        }

        btnNextMonth.setOnClickListener {
            val currentMonth = Calendar.getInstance().get(Calendar.MONTH) + 1
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            
            val nextMonth = if (selectedMonth == 12) 1 else selectedMonth + 1
            val nextYear = if (selectedMonth == 12) selectedYear + 1 else selectedYear
            
            // Không cho phép vào tháng tương lai
            if (nextYear > currentYear || (nextYear == currentYear && nextMonth > currentMonth)) {
                Toast.makeText(this, "Không thể xem tháng tương lai", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            
            selectedMonth = nextMonth
            selectedYear = nextYear
            loadData()
        }

        btnAddRoute.setOnClickListener {
            showEditRouteDialog(null)
        }

        btnCopyFromPrevious.setOnClickListener {
            copyFromPreviousMonth()
        }

        btnEditCurrencyRates.setOnClickListener {
            showEditCurrencyRatesDialog()
        }
    }

    private fun loadData() {
        tvMonthTitle.text = "Bảng giá tháng ${MonthContext.format(selectedMonth, selectedYear)}"
        
        // Load routes for this month
        val routes = MonthlyPriceLookup.loadRoutesForMonth(sharedPref, selectedMonth, selectedYear)
        priceAdapter.updateData(routes)

        // Load currency rates for this month
        val kipRate = MonthlyPriceLookup.getKipRateForMonth(sharedPref, selectedMonth, selectedYear)
        val thbRate = MonthlyPriceLookup.getThbRateForMonth(sharedPref, selectedMonth, selectedYear)
        
        etKipRate.setText(if (kipRate > 0) CurrencyUtils.formatRateWithSpaces(kipRate) else "")
        etThbRate.setText(if (thbRate > 0) CurrencyUtils.formatRateWithSpaces(thbRate) else "")

        // Update navigation buttons
        updateNavigationButtons()
    }

    private fun updateNavigationButtons() {
        val currentMonth = Calendar.getInstance().get(Calendar.MONTH) + 1
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        
        val nextMonth = if (selectedMonth == 12) 1 else selectedMonth + 1
        val nextYear = if (selectedMonth == 12) selectedYear + 1 else selectedYear
        
        val canGoNext = !(nextYear > currentYear || (nextYear == currentYear && nextMonth > currentMonth))
        btnNextMonth.isEnabled = canGoNext
        btnNextMonth.alpha = if (canGoNext) 1f else 0.4f
    }

    private fun saveCurrencyRates() {
        val kipRateText = etKipRate.text?.toString()?.trim().orEmpty()
        val thbRateText = etThbRate.text?.toString()?.trim().orEmpty()
        
        val kipRate = CurrencyUtils.parseRateInput(kipRateText)
        val thbRate = CurrencyUtils.parseRateInput(thbRateText)
        
        MonthlyPriceLookup.saveCurrencyRatesForMonth(sharedPref, selectedMonth, selectedYear, kipRate, thbRate)
    }

    private fun showEditCurrencyRatesDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_currency_rates, null)
        val etKipRateDialog = dialogView.findViewById<TextInputEditText>(R.id.etKipRateDialog)
        val etThbRateDialog = dialogView.findViewById<TextInputEditText>(R.id.etThbRateDialog)

        // Apply rate formatting to input fields
        CurrencyUtils.applyRateFormatWatcher(etKipRateDialog)
        CurrencyUtils.applyRateFormatWatcher(etThbRateDialog)

        // Load current rates
        val kipRate = MonthlyPriceLookup.getKipRateForMonth(sharedPref, selectedMonth, selectedYear)
        val thbRate = MonthlyPriceLookup.getThbRateForMonth(sharedPref, selectedMonth, selectedYear)
        
        etKipRateDialog.setText(if (kipRate > 0) CurrencyUtils.formatRateWithSpaces(kipRate) else "")
        etThbRateDialog.setText(if (thbRate > 0) CurrencyUtils.formatRateWithSpaces(thbRate) else "")

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Chỉnh sửa tỷ giá tháng ${MonthContext.format(selectedMonth, selectedYear)}")
            .setView(dialogView)
            .setPositiveButton("LƯU") { _, _ ->
                val newKipRate = CurrencyUtils.parseRateInput(etKipRateDialog.text?.toString().orEmpty())
                val newThbRate = CurrencyUtils.parseRateInput(etThbRateDialog.text?.toString().orEmpty())
                
                MonthlyPriceLookup.saveCurrencyRatesForMonth(sharedPref, selectedMonth, selectedYear, newKipRate, newThbRate)
                loadData()
                Toast.makeText(this, "Đã lưu tỷ giá", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun showEditRouteDialog(route: MonthlyPriceLookup.RoutePricing?) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_route, null)
        val etName = dialogView.findViewById<TextInputEditText>(R.id.etRouteName)
        val etDriverFee = dialogView.findViewById<TextInputEditText>(R.id.etDriverFee)
        val etIncome = dialogView.findViewById<TextInputEditText>(R.id.etRouteIncome)

        // Apply amount formatting to input fields (for VND amounts)
        CurrencyUtils.applyAmountFormatWatcher(etDriverFee)
        CurrencyUtils.applyAmountFormatWatcher(etIncome)

        if (route != null) {
            etName.setText(route.name)
            etDriverFee.setText(if (route.driverFee > 0) CurrencyUtils.formatAmount(route.driverFee) else "")
            etIncome.setText(if (route.income > 0) CurrencyUtils.formatAmount(route.income) else "")
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (route == null) "Thêm tuyến đường" else "Sửa tuyến đường")
            .setView(dialogView)
            .setPositiveButton("LƯU") { _, _ ->
                val name = etName.text?.toString()?.trim().orEmpty()
                val driverFee = CurrencyUtils.parseAmountInput(etDriverFee.text?.toString().orEmpty())
                val income = CurrencyUtils.parseAmountInput(etIncome.text?.toString().orEmpty())

                if (name.isBlank()) {
                    Toast.makeText(this, "Vui lòng nhập tên tuyến đường", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                saveRoute(route?.name, MonthlyPriceLookup.RoutePricing(name, driverFee, income))
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun saveRoute(oldName: String?, newRoute: MonthlyPriceLookup.RoutePricing) {
        val routes = MonthlyPriceLookup.loadRoutesForMonth(sharedPref, selectedMonth, selectedYear).toMutableList()
        
        // Check for duplicates
        val duplicate = routes.any { 
            it.name.equals(newRoute.name, ignoreCase = true) && it.name != oldName 
        }
        if (duplicate) {
            Toast.makeText(this, "Tên tuyến đường đã tồn tại", Toast.LENGTH_SHORT).show()
            return
        }

        if (oldName == null) {
            routes.add(newRoute)
        } else {
            val index = routes.indexOfFirst { it.name == oldName }
            if (index >= 0) {
                routes[index] = newRoute
            } else {
                routes.add(newRoute)
            }
        }

        MonthlyPriceLookup.saveRoutesForMonth(sharedPref, selectedMonth, selectedYear, routes)
        loadData()
    }

    private fun confirmDeleteRoute(route: MonthlyPriceLookup.RoutePricing) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Xóa tuyến đường")
            .setMessage("Bạn có chắc muốn xóa tuyến đường \"${route.name}\"?")
            .setPositiveButton("XÓA") { _, _ ->
                val routes = MonthlyPriceLookup.loadRoutesForMonth(sharedPref, selectedMonth, selectedYear).toMutableList()
                routes.removeAll { it.name == route.name }
                MonthlyPriceLookup.saveRoutesForMonth(sharedPref, selectedMonth, selectedYear, routes)
                loadData()
            }
            .setNegativeButton("HỦY", null)
            .show()
            .also { DialogColorizer.apply(it, this, positiveColor = R.color.expense_red) }
    }

    private fun copyFromPreviousMonth() {
        val prevMonth = if (selectedMonth == 1) 12 else selectedMonth - 1
        val prevYear = if (selectedMonth == 1) selectedYear - 1 else selectedYear

        val prevRoutes = MonthlyPriceLookup.loadRoutesForMonth(sharedPref, prevMonth, prevYear)
        if (prevRoutes.isEmpty()) {
            Toast.makeText(this, "Tháng trước không có dữ liệu để copy", Toast.LENGTH_SHORT).show()
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Copy từ tháng trước")
            .setMessage("Bạn có muốn copy bảng giá từ tháng ${MonthContext.format(prevMonth, prevYear)}?")
            .setPositiveButton("COPY") { _, _ ->
                MonthlyPriceLookup.copyPricesFromMonth(sharedPref, prevMonth, prevYear, selectedMonth, selectedYear)
                
                // Copy currency rates too
                val prevKipRate = MonthlyPriceLookup.getKipRateForMonth(sharedPref, prevMonth, prevYear)
                val prevThbRate = MonthlyPriceLookup.getThbRateForMonth(sharedPref, prevMonth, prevYear)
                MonthlyPriceLookup.saveCurrencyRatesForMonth(sharedPref, selectedMonth, selectedYear, prevKipRate, prevThbRate)
                
                loadData()
                Toast.makeText(this, "Đã copy thành công", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("HỦY", null)
            .show()
            .also { DialogColorizer.apply(it, this) }
    }
}