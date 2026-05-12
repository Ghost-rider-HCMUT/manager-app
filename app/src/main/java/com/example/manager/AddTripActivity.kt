package com.example.manager

import android.app.DatePickerDialog
import android.content.Intent
import android.content.Context
import android.os.Bundle
import android.text.InputFilter
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.TextView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.lifecycle.lifecycleScope
import com.example.manager.data.AppDatabase
import com.example.manager.data.DriverStore
import com.example.manager.data.Trip
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class AddTripActivity : AppCompatActivity() {

    private lateinit var etDate: TextInputEditText
    private lateinit var etDriver: MaterialAutoCompleteTextView
    private lateinit var etDriver2: MaterialAutoCompleteTextView
    private lateinit var etRoute: MaterialAutoCompleteTextView
    private lateinit var etIncomeCurrency: MaterialAutoCompleteTextView
    private lateinit var etDriverFeeCurrency: MaterialAutoCompleteTextView
    private lateinit var etInitialExpenseCurrency: MaterialAutoCompleteTextView
    private lateinit var etFuelCurrency: MaterialAutoCompleteTextView
    private lateinit var etRepairCurrency: MaterialAutoCompleteTextView
    private lateinit var etOtherCurrency: MaterialAutoCompleteTextView
    private lateinit var etIncome: TextInputEditText
    private lateinit var etDriverFee: TextInputEditText
    private lateinit var etInitialExpense: TextInputEditText
    private lateinit var etFuel: TextInputEditText
    private lateinit var etFuelAgent: MaterialAutoCompleteTextView
    private lateinit var tilDriver2: TextInputLayout
    private lateinit var tilIncome: TextInputLayout
    private lateinit var tilFuelAgent: TextInputLayout
    private lateinit var etRepair: TextInputEditText
    private lateinit var etRepairNote: TextInputEditText
    private lateinit var etOther: TextInputEditText
    private lateinit var btnSaveTrip: MaterialButton
    
    private var selectedCalendar = Calendar.getInstance()
    private lateinit var truckName: String
    private var editingTripId: Int = -1
    private var targetMonth: Int? = null
    private var targetYear: Int? = null
    private lateinit var appSharedPref: android.content.SharedPreferences
    
    // Computed properties for current month/year context
    private val selectedMonth: Int
        get() = targetMonth ?: (selectedCalendar.get(Calendar.MONTH) + 1)
    private val selectedYear: Int
        get() = targetYear ?: selectedCalendar.get(Calendar.YEAR)

    companion object {
        private const val PREF_ROUTE_FEE_DATA = "PRICE_DATA_JSON"
        private const val PREF_GLOBAL_CURRENCY = "APP_DEFAULT_CURRENCY"
        private const val OTHER_ROUTE_OPTION = "Khác"
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private data class RoutePricing(
        val name: String,
        val driverFee: Double,
        val income: Double
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_trip)

        appSharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        truckName = intent.getStringExtra("TRUCK_NAME") ?: ""
        editingTripId = intent.getIntExtra("TRIP_ID", -1)
        targetMonth = intent.takeIf { it.hasExtra(EXTRA_TARGET_MONTH) }?.getIntExtra(EXTRA_TARGET_MONTH, -1)?.takeIf { it in 1..12 }
        targetYear = intent.takeIf { it.hasExtra(EXTRA_TARGET_YEAR) }?.getIntExtra(EXTRA_TARGET_YEAR, -1)?.takeIf { it >= 1900 }

        if (targetMonth != null && targetYear != null && editingTripId == -1) {
            selectedCalendar.set(Calendar.YEAR, targetYear!!)
            selectedCalendar.set(Calendar.MONTH, targetMonth!! - 1)
        }

        if (truckName.isBlank()) {
            handleMissingTruckContext()
            return
        }
        
        setupToolbar()
        initViews()
        setupDatePicker()
        setupDriverSelector()
        setupDriverSelector2()
        setupRouteSelector()
        setupFuelAgentSelector()
        setupLineCurrencySelectors()
        configureOptionalHintBehavior()

        btnSaveTrip.setOnClickListener {
            saveTrip()
        }

        if (editingTripId != -1) {
            loadTripForEdit()
        }
    }

    private fun handleMissingTruckContext() {
        if (isTaskRoot) {
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
    }

    private fun setupToolbar() {
        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbarAddTrip)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
    }

    private fun initViews() {
        etDate = findViewById(R.id.etTripDate)
        etDriver = findViewById(R.id.etDriverName)
        etDriver2 = findViewById(R.id.etDriverName2)
        etRoute = findViewById(R.id.etRoute)
        tilDriver2 = findViewById(R.id.tilDriver2)
        tilIncome = findViewById(R.id.tilIncome)
        tilFuelAgent = findViewById(R.id.tilFuelAgent)
        etIncomeCurrency = findViewById(R.id.etIncomeCurrency)
        etDriverFeeCurrency = findViewById(R.id.etDriverFeeCurrency)
        etInitialExpenseCurrency = findViewById(R.id.etInitialExpenseCurrency)
        etFuelCurrency = findViewById(R.id.etFuelCurrency)
        etRepairCurrency = findViewById(R.id.etRepairCurrency)
        etOtherCurrency = findViewById(R.id.etOtherCurrency)
        etIncome = findViewById(R.id.etIncome)
        etDriverFee = findViewById(R.id.etRevenue)
        etInitialExpense = findViewById(R.id.etInitialExpenseCost)
        etFuel = findViewById(R.id.etFuelCost)
        etFuelAgent = findViewById(R.id.etFuelAgent)
        etRepair = findViewById(R.id.etRepairCost)
        etRepairNote = findViewById(R.id.etRepairNote)
        etOther = findViewById(R.id.etOtherCost)
        btnSaveTrip = findViewById(R.id.btnSaveTrip)
        etRoute.filters = arrayOf(InputFilter.AllCaps())

        updateDateLabel()
        setupAmountFormatters()
    }

    private fun setupRouteSelector() {
        // Load routes từ cả global và monthly pricing cho tháng hiện tại
        val globalRoutes = PriceLookup.loadAllRoutes(appSharedPref)
        val monthlyRoutes = MonthlyPriceLookup.loadRoutesForMonth(appSharedPref, selectedMonth, selectedYear)
        
        // Combine và loại bỏ duplicate, ưu tiên monthly routes
        val allRouteNames = mutableSetOf<String>()
        monthlyRoutes.forEach { allRouteNames.add(it.name) }
        globalRoutes.forEach { allRouteNames.add(it.name) }
        
        val options = (allRouteNames.toList() + OTHER_ROUTE_OPTION).distinct()

        val adapter = ArrayAdapter(this, R.layout.item_driver_dropdown, options)
        etRoute.setAdapter(adapter)
        etRoute.setDropDownBackgroundDrawable(
            AppCompatResources.getDrawable(this, R.drawable.bg_currency_dropdown_popup)
        )
        etRoute.threshold = 0
        etRoute.setOnClickListener { etRoute.showDropDown() }
        etRoute.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) etRoute.showDropDown() }

        etRoute.setOnItemClickListener { _, _, position, _ ->
            val picked = options.getOrNull(position).orEmpty()
            if (picked == OTHER_ROUTE_OPTION) {
                etRoute.setText("", false)
                etDriverFee.setText("")
                etIncome.setText("")
                etRoute.requestFocus()
                return@setOnItemClickListener
            }

            applyPricingForSelectedRoute(updateIncome = true)
        }
    }

    private fun setupFuelAgentSelector() {
        // Auto-uppercase when typing
        etFuelAgent.addTextChangedListener(object : android.text.TextWatcher {
            private var isUpdating = false
            
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (isUpdating) return
                
                val text = s.toString()
                val upperText = text.uppercase(Locale.getDefault())
                
                if (text != upperText) {
                    isUpdating = true
                    s?.replace(0, s.length, upperText)
                    isUpdating = false
                }
            }
        })
        
        lifecycleScope.launch(Dispatchers.IO) {
            val agents = AppDatabase.getDatabase(this@AddTripActivity).fuelAgentDao().getAll().map { it.name }
            withContext(Dispatchers.Main) {
                val adapter = ArrayAdapter(this@AddTripActivity, R.layout.item_driver_dropdown, agents)
                etFuelAgent.setAdapter(adapter)
                etFuelAgent.threshold = 0
                etFuelAgent.setOnClickListener { etFuelAgent.showDropDown() }
                etFuelAgent.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) etFuelAgent.showDropDown() }
            }
        }
    }

    private fun setupAmountFormatters() {
        listOf(etIncome, etDriverFee, etInitialExpense, etFuel, etRepair, etOther).forEach { CurrencyUtils.applyAmountFormatWatcher(it) }
    }

    private fun configureOptionalHintBehavior() {
        configureOptionalHintForField(etDriver2, tilDriver2, "Tài xế 2")
        configureOptionalHintForField(etFuelAgent, tilFuelAgent, "Đại lý dầu")
        configureOptionalHintForField(etIncome, tilIncome, "Thu về")
    }

    private fun configureOptionalHintForField(field: MaterialAutoCompleteTextView, layout: TextInputLayout, baseHint: String) {
        val optionalHint = "$baseHint (không bắt buộc)"
        layout.hint = optionalHint

        field.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            layout.hint = if (hasFocus) baseHint else if (field.text.isNullOrBlank()) optionalHint else baseHint
            if (hasFocus) {
                field.showDropDown()
            }
        }
    }

    private fun configureOptionalHintForField(field: TextInputEditText, layout: TextInputLayout, baseHint: String) {
        val optionalHint = "$baseHint (không bắt buộc)"
        layout.hint = optionalHint

        field.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            layout.hint = if (hasFocus) baseHint else if (field.text.isNullOrBlank()) optionalHint else baseHint
        }
    }

    private fun setupDriverSelector() {
        val drivers = DriverStore.getDrivers(appSharedPref)
            .map { it.name }
            .filter { !CurrencyUtils.isNullOrBlankOrNullString(it) }
            .distinct()
            .sorted()

        if (drivers.isEmpty()) {
            etDriver.setText("", false)
            etDriver.isEnabled = false
            showMissingDriverDialog()
            return
        }

        etDriver.isEnabled = true
        etDriver.hint = "Chọn tài xế"

        etDriver.setAdapter(
            ArrayAdapter(
                this,
                R.layout.item_driver_dropdown,
                drivers
            )
        )
        etDriver.setDropDownBackgroundDrawable(
            AppCompatResources.getDrawable(this, R.drawable.bg_currency_dropdown_popup)
        )
        etDriver.threshold = 0
        etDriver.keyListener = null
        etDriver.setOnClickListener { etDriver.showDropDown() }
        etDriver.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) etDriver.showDropDown() }

        if (etDriver.text.isNullOrBlank()) {
            etDriver.setText(drivers.first(), false)
        }
    }

    private fun setupDriverSelector2() {
        val drivers = DriverStore.getDrivers(appSharedPref)
            .map { it.name }
            .filter { !CurrencyUtils.isNullOrBlankOrNullString(it) }
            .distinct()
            .sorted()

        val optionsWithEmpty = listOf("") + drivers

        etDriver2.isEnabled = true

        etDriver2.setAdapter(
            ArrayAdapter(
                this,
                R.layout.item_driver_dropdown,
                optionsWithEmpty
            )
        )
        etDriver2.setDropDownBackgroundDrawable(
            AppCompatResources.getDrawable(this, R.drawable.bg_currency_dropdown_popup)
        )
        etDriver2.threshold = 0
        etDriver2.setOnClickListener { etDriver2.showDropDown() }

        etDriver2.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                recalculateDriverFeeBasedOnDriverCount()
            }
        })
    }

    private fun recalculateDriverFeeBasedOnDriverCount() {
        applyPricingForSelectedRoute(updateIncome = false)
    }

    private fun applyPricingForSelectedRoute(updateIncome: Boolean) {
        val currentRoute = etRoute.text.toString().trim()
        if (currentRoute.isEmpty()) return

        // Ưu tiên tìm trong monthly pricing trước
        val monthlyPricing = MonthlyPriceLookup.findRouteForMonth(currentRoute, appSharedPref, selectedMonth, selectedYear)
        val globalPricing = PriceLookup.loadAllRoutes(appSharedPref).firstOrNull { it.name == currentRoute }
        
        val pricing = monthlyPricing ?: globalPricing?.let { 
            // Convert global pricing to monthly pricing format
            MonthlyPriceLookup.RoutePricing(it.name, it.driverFee, it.income)
        } ?: return

        // MỖI CHUYẾN LUÔN TRẢ 2 PHẦN TIỀN TÀI XẾ (BẤT KỂ 1 HAY 2 TÀI)
        val finalFee = pricing.driverFee * 2

        if (finalFee > 0.0) {
            etDriverFee.setText(CurrencyUtils.formatAmount(finalFee))
            etDriverFee.setSelection(etDriverFee.text?.length ?: 0)
        }

        if (updateIncome) {
            if (pricing.income > 0.0) {
                etIncome.setText(CurrencyUtils.formatAmount(pricing.income))
                etIncome.setSelection(etIncome.text?.length ?: 0)
            } else {
                etIncome.setText("")
            }
        }
    }

    private fun setupLineCurrencySelectors() {
        val adapter = ArrayAdapter(this, R.layout.item_currency_dropdown, CurrencyUtils.CURRENCIES)
        bindCurrencyDropdown(etIncomeCurrency, adapter)
        bindCurrencyDropdown(etDriverFeeCurrency, adapter)
        bindCurrencyDropdown(etInitialExpenseCurrency, adapter)
        bindCurrencyDropdown(etFuelCurrency, adapter)
        bindCurrencyDropdown(etRepairCurrency, adapter)
        bindCurrencyDropdown(etOtherCurrency, adapter)

        // Click vào bất kỳ đâu trên TextInputLayout parent cũng mở dropdown
        bindParentClickToDropdown(R.id.tilIncomeCurrency, etIncomeCurrency)
        bindParentClickToDropdown(R.id.tilDriverFeeCurrency, etDriverFeeCurrency)
        bindParentClickToDropdown(R.id.tilInitialExpenseCurrency, etInitialExpenseCurrency)
        bindParentClickToDropdown(R.id.tilFuelCurrency, etFuelCurrency)
        bindParentClickToDropdown(R.id.tilRepairCurrency, etRepairCurrency)
        bindParentClickToDropdown(R.id.tilOtherCurrency, etOtherCurrency)

        // Lấy đơn vị mặc định từ thiết lập hệ thống (PREF_GLOBAL_CURRENCY)
        val defaultGlobalCurrency = appSharedPref.getString(PREF_GLOBAL_CURRENCY, "VND") ?: "VND"
        
        // Ưu tiên lấy đơn vị đã dùng gần nhất cho xe này, nếu không có thì lấy mặc định hệ thống
        val savedCurrencyRaw = appSharedPref.getString("TRUCK_CURRENCY_$truckName", defaultGlobalCurrency)
        val savedCurrency = if (CurrencyUtils.CURRENCIES.contains(savedCurrencyRaw)) savedCurrencyRaw else "VND"

        etIncomeCurrency.setText(savedCurrency, false)
        etDriverFeeCurrency.setText(savedCurrency, false)
        etInitialExpenseCurrency.setText(savedCurrency, false)
        etFuelCurrency.setText(savedCurrency, false)
        etRepairCurrency.setText(savedCurrency, false)
        etOtherCurrency.setText(savedCurrency, false)
    }

    private fun bindParentClickToDropdown(tilId: Int, dropdown: MaterialAutoCompleteTextView) {
        findViewById<com.google.android.material.textfield.TextInputLayout>(tilId).setOnClickListener {
            dropdown.showDropDown()
        }
    }

    private fun bindCurrencyDropdown(
        view: MaterialAutoCompleteTextView,
        adapter: ArrayAdapter<String>
    ) {
        view.setAdapter(adapter)
        view.setDropDownBackgroundDrawable(
            AppCompatResources.getDrawable(this, R.drawable.bg_currency_dropdown_popup)
        )
        view.threshold = 0
        view.setOnClickListener { view.showDropDown() }
        view.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) view.showDropDown() }
    }

    private fun loadTripForEdit() {
        btnSaveTrip.text = "CẬP NHẬT CHUYẾN"
        lifecycleScope.launch(Dispatchers.IO) {
            val trip = AppDatabase.getDatabase(this@AddTripActivity).tripDao().getTripById(editingTripId)
            if (trip == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@AddTripActivity, "Không tìm thấy chuyến để sửa", Toast.LENGTH_SHORT).show()
                    finish()
                }
                return@launch
            }

            withContext(Dispatchers.Main) {
                selectedCalendar.timeInMillis = trip.date
                updateDateLabel()
                etDriver.setText(trip.driverName, false)
                if (!CurrencyUtils.isNullOrBlankOrNullString(trip.driverName2)) {
                    etDriver2.setText(trip.driverName2, false)
                }
                etRoute.setText(trip.route)
                etIncomeCurrency.setText(trip.incomeCurrency, false)
                etDriverFeeCurrency.setText(trip.driverFeeCurrency, false)
                etInitialExpenseCurrency.setText(trip.initialExpenseCurrency, false)
                etFuelCurrency.setText(trip.fuelCurrency, false)
                etRepairCurrency.setText(trip.repairCurrency, false)
                etOtherCurrency.setText(trip.otherCurrency, false)

                etIncome.setText(CurrencyUtils.formatAmount(trip.income))
                etDriverFee.setText(CurrencyUtils.formatAmount(trip.revenue))
                etInitialExpense.setText(CurrencyUtils.formatAmount(trip.initialExpense))
                etFuel.setText(CurrencyUtils.formatAmount(trip.fuelCost))
                etFuelAgent.setText(trip.fuelAgent ?: "", false)
                etRepair.setText(CurrencyUtils.formatAmount(trip.repairCost))
                etRepairNote.setText(trip.repairNote)
                etOther.setText(CurrencyUtils.formatAmount(trip.otherCost))
            }
        }
    }

    private fun saveTrip() {
        val date = selectedCalendar.timeInMillis
        val driverName = etDriver.text.toString().trim()
        val driverName2 = etDriver2.text.toString().trim()
        val route = etRoute.text.toString().trim()
        
        val incomeCurrency = etIncomeCurrency.text.toString()
        val driverFeeCurrency = etDriverFeeCurrency.text.toString()
        val initialExpenseCurrency = etInitialExpenseCurrency.text.toString()
        val fuelCurrency = etFuelCurrency.text.toString()
        val repairCurrency = etRepairCurrency.text.toString()
        val otherCurrency = etOtherCurrency.text.toString()

        val income = CurrencyUtils.parseAmountInput(etIncome.text.toString())
        val driverFee = CurrencyUtils.parseAmountInput(etDriverFee.text.toString())
        val initialExpense = CurrencyUtils.parseAmountInput(etInitialExpense.text.toString())
        val fuelCost = CurrencyUtils.parseAmountInput(etFuel.text.toString())
        val fuelAgent = etFuelAgent.text.toString().trim().uppercase(Locale.getDefault())
        val repairCost = CurrencyUtils.parseAmountInput(etRepair.text.toString())
        val repairNote = etRepairNote.text.toString().trim()
        val otherCost = CurrencyUtils.parseAmountInput(etOther.text.toString())

        if (driverName.isEmpty()) {
            Toast.makeText(this, "Vui lòng chọn tài xế", Toast.LENGTH_SHORT).show()
            return
        }

        val cal = Calendar.getInstance()
        cal.timeInMillis = date
        val tripMonth = cal.get(Calendar.MONTH) + 1
        val tripYear = cal.get(Calendar.YEAR)

        if (targetMonth != null && targetYear != null && (tripMonth != targetMonth || tripYear != targetYear)) {
            Toast.makeText(
                this,
                "Bạn đang ở tháng ${MonthContext.format(targetMonth!!, targetYear!!)}. Vui lòng chọn đúng tháng.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val trip = Trip(
            id = if (editingTripId == -1) 0 else editingTripId,
            truckName = truckName,
            date = date,
            driverName = driverName,
            driverName2 = if (driverName2.isEmpty()) null else driverName2,
            route = route,
            income = income,
            incomeCurrency = incomeCurrency,
            revenue = driverFee,
            driverFeeCurrency = driverFeeCurrency,
            initialExpense = initialExpense,
            initialExpenseCurrency = initialExpenseCurrency,
            fuelCost = fuelCost,
            fuelCurrency = fuelCurrency,
            fuelAgent = if (fuelAgent.isEmpty()) null else fuelAgent,
            repairCost = repairCost,
            repairCurrency = repairCurrency,
            repairNote = repairNote,
            otherCost = otherCost,
            otherCurrency = otherCurrency,
            month = tripMonth,
            year = tripYear
        )

        lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(this@AddTripActivity)
            if (editingTripId == -1) {
                db.tripDao().insertTrip(trip)
            } else {
                db.tripDao().updateTrip(trip)
            }

            // Save the last used currency for this truck
            appSharedPref.edit().putString("TRUCK_CURRENCY_$truckName", incomeCurrency).apply()

            withContext(Dispatchers.Main) {
                Toast.makeText(this@AddTripActivity, "Đã lưu chuyến đi", Toast.LENGTH_SHORT).show()
                setResult(RESULT_OK)
                finish()
            }
        }
    }

    private fun setupDatePicker() {
        etDate.setOnClickListener {
            val dpd = DatePickerDialog(
                this,
                R.style.CustomDatePickerDialog,
                { _, year, month, dayOfMonth ->
                    selectedCalendar.set(year, month, dayOfMonth)
                    updateDateLabel()
                },
                selectedCalendar.get(Calendar.YEAR),
                selectedCalendar.get(Calendar.MONTH),
                selectedCalendar.get(Calendar.DAY_OF_MONTH)
            )
            dpd.show()
            dpd.getButton(DatePickerDialog.BUTTON_POSITIVE).setTextColor(getColor(R.color.income_green))
            dpd.getButton(DatePickerDialog.BUTTON_NEGATIVE).setTextColor(getColor(R.color.expense_red))
        }
    }

    private fun updateDateLabel() {
        val myFormat = "dd/MM/yyyy"
        val sdf = SimpleDateFormat(myFormat, Locale.getDefault())
        etDate.setText(sdf.format(selectedCalendar.time))
    }

    private fun showMissingDriverDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Thiếu thông tin tài xế")
            .setMessage("Bạn cần thêm ít nhất một tài xế trong phần Cài đặt trước khi tạo chuyến đi.")
            .setPositiveButton("Đi tới Cài đặt") { _, _ ->
                // Navigate to settings or driver management if applicable
            }
            .setNegativeButton("Đóng", null)
            .show()
    }
}
