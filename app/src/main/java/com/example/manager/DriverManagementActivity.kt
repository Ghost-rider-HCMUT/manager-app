package com.example.manager

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.Driver
import com.example.manager.data.DriverStore
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

class DriverManagementActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_OPEN_ADD_DIALOG = "OPEN_ADD_DRIVER_DIALOG"
        const val EXTRA_TARGET_MONTH = "TARGET_MONTH"
        const val EXTRA_TARGET_YEAR = "TARGET_YEAR"
    }

    private lateinit var rvDrivers: RecyclerView
    private lateinit var tvDriverCount: TextView
    private lateinit var adapter: DriverAdapter
    private val drivers = mutableListOf<Driver>()
    private var targetMonth: Int? = null
    private var targetYear: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_driver_management)

        setSupportActionBar(findViewById(R.id.toolbarDriver))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbarDriver).setNavigationOnClickListener { finish() }

        targetMonth = intent.takeIf { it.hasExtra(EXTRA_TARGET_MONTH) }
            ?.getIntExtra(EXTRA_TARGET_MONTH, -1)
            ?.takeIf { it in 1..12 }
        targetYear = intent.takeIf { it.hasExtra(EXTRA_TARGET_YEAR) }
            ?.getIntExtra(EXTRA_TARGET_YEAR, -1)
            ?.takeIf { it >= 1900 }

        rvDrivers = findViewById(R.id.rvDrivers)
        tvDriverCount = findViewById(R.id.tvDriverCount)

        adapter = DriverAdapter(
            drivers = drivers.toList(),
            onClick = { openDriverDetail(it.name) },
            onEdit = { showEditDriverDialog(it) },
            onDelete = { confirmDelete(it) }
        )
        rvDrivers.layoutManager = LinearLayoutManager(this)
        rvDrivers.adapter = adapter

        findViewById<MaterialButton>(R.id.btnAddDriver).setOnClickListener {
            showEditDriverDialog(null)
        }

        loadDrivers()

        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_OPEN_ADD_DIALOG, false)) {
            rvDrivers.post { showEditDriverDialog(null) }
        }
    }

    private fun loadDrivers() {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        
        // Dọn dẹp drivers trước khi load
        DriverStore.cleanupDrivers(sharedPref)
        
        drivers.clear()
        drivers.addAll(DriverStore.getDrivers(sharedPref).sortedBy { it.name.lowercase(Locale.getDefault()) })
        // Pass immutable snapshot so DiffUtil can detect list changes correctly.
        adapter.updateData(drivers.toList())
        tvDriverCount.text = "Tổng tài xế: ${drivers.size}"
    }

    private fun showEditDriverDialog(driver: Driver?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_driver, null)
        val etName = view.findViewById<TextInputEditText>(R.id.etDriverName)
        val etBirthday = view.findViewById<TextInputEditText>(R.id.etDriverBirthday)
        val etPhone = view.findViewById<TextInputEditText>(R.id.etDriverPhone)
        val etHometown = view.findViewById<TextInputEditText>(R.id.etDriverHometown)

        etName.filters = arrayOf(InputFilter.AllCaps())

        if (driver != null) {
            etName.setText(driver.name)
            etBirthday.setText(driver.birthday)
            etPhone.setText(driver.phone)
            etHometown.setText(driver.hometown)
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (driver == null) "Thêm tài xế" else "Sửa tài xế")
            .setView(view)
            .setPositiveButton("LƯU") { _, _ ->
                val name = normalizeNameUppercase(etName.text?.toString())
                if (name.isBlank()) {
                    Toast.makeText(this, "Tên tài xế là bắt buộc", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val updated = Driver(
                    name = name,
                    birthday = etBirthday.text?.toString()?.trim().orEmpty(),
                    phone = etPhone.text?.toString()?.trim().orEmpty(),
                    hometown = etHometown.text?.toString()?.trim().orEmpty(),
                    debt = driver?.debt ?: 0.0,
                    advance = driver?.advance ?: 0.0
                )
                saveDriver(driver?.name, updated)
            }
            .setNegativeButton("HỦY", null)
            .create()
        dialog.show()
        DialogColorizer.apply(dialog, this)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun saveDriver(oldName: String?, updated: Driver) {
        val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        val list = DriverStore.getDrivers(sharedPref)

        val duplicate = list.any { it.name.equals(updated.name, ignoreCase = true) && it.name != oldName }
        if (duplicate) {
            Toast.makeText(this, "Tên tài xế đã tồn tại", Toast.LENGTH_SHORT).show()
            return
        }

        if (oldName == null) {
            list.add(updated)
        } else {
            val index = list.indexOfFirst { it.name == oldName }
            if (index >= 0) list[index] = updated else list.add(updated)
        }
        DriverStore.saveDrivers(sharedPref, list)
        loadDrivers()
    }

    private fun normalizeNameUppercase(raw: String?): String {
        return raw.orEmpty().trim().uppercase(Locale.getDefault())
    }

    private fun confirmDelete(driver: Driver) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Xóa tài xế")
            .setMessage("Bạn có chắc muốn xóa tài xế ${driver.name}?")
            .setPositiveButton("XÓA") { _, _ ->
                val sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
                val list = DriverStore.getDrivers(sharedPref)
                list.removeAll { it.name == driver.name }
                DriverStore.saveDrivers(sharedPref, list)
                // Xóa dữ liệu ứng lương (advances) của tài xế
                DriverStore.saveAdvances(sharedPref, driver.name, emptyList())
                loadDrivers()
            }
            .setNegativeButton("HỦY", null)
            .create()
        dialog.show()
        DialogColorizer.apply(dialog, this, positiveColor = R.color.expense_red)
    }

    private fun openDriverDetail(driverName: String) {
        startActivity(Intent(this, DriverDetailActivity::class.java).apply {
            putExtra(DriverDetailActivity.EXTRA_DRIVER_NAME, driverName)
            targetMonth?.let { putExtra(DriverDetailActivity.EXTRA_TARGET_MONTH, it) }
            targetYear?.let { putExtra(DriverDetailActivity.EXTRA_TARGET_YEAR, it) }
        })
    }
}
