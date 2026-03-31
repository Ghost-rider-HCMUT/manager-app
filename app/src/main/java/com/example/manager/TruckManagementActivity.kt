package com.example.manager

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.text.InputFilter
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import java.util.Locale

class TruckManagementActivity : AppCompatActivity() {

    private lateinit var truckListContainer: LinearLayout
    private lateinit var sharedPref: SharedPreferences
    private val truckPrefKey = "TRUCK_LIST"
    private var targetMonth: Int? = null
    private var targetYear: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_truck_management)

        setSupportActionBar(findViewById<Toolbar>(R.id.toolbarTruckManagement))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        findViewById<Toolbar>(R.id.toolbarTruckManagement).setNavigationOnClickListener { finish() }

        sharedPref = getSharedPreferences(CurrencyUtils.PREFS_NAME, Context.MODE_PRIVATE)
        truckListContainer = findViewById(R.id.truckListContainer)
        
        targetMonth = intent.takeIf { it.hasExtra(TruckDetailActivity.EXTRA_TARGET_MONTH) }
            ?.getIntExtra(TruckDetailActivity.EXTRA_TARGET_MONTH, -1)
            ?.takeIf { it in 1..12 }
        targetYear = intent.takeIf { it.hasExtra(TruckDetailActivity.EXTRA_TARGET_YEAR) }
            ?.getIntExtra(TruckDetailActivity.EXTRA_TARGET_YEAR, -1)
            ?.takeIf { it >= 1900 }

        findViewById<MaterialButton>(R.id.btnAddTruckManual).setOnClickListener {
            showAddTruckDialog()
        }
    }

    override fun onResume() {
        super.onResume()
        loadTrucks()
    }

    private fun showAddTruckDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_add_truck, null)
        val input = view.findViewById<TextInputEditText>(R.id.etTruckName)
        input.filters = arrayOf(InputFilter.AllCaps())

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Thêm xe mới")
            .setView(view)
            .setPositiveButton("THÊM") { _, _ ->
                val truckName = normalizeTruckName(input.text?.toString())
                if (truckName.isBlank()) {
                    showToast("Vui lòng nhập tên xe")
                    return@setPositiveButton
                }

                val currentTrucks = sharedPref.getStringSet(truckPrefKey, emptySet()) ?: emptySet()
                if (currentTrucks.any { it.equals(truckName, ignoreCase = true) }) {
                    showToast("Tên xe đã tồn tại")
                    return@setPositiveButton
                }

                addTruck(truckName)
                openTruckDetail(truckName)
            }
            .setNegativeButton("HỦY", null)
            .create()

        dialog.show()
        DialogColorizer.apply(dialog, this)
    }

    private fun normalizeTruckName(raw: String?): String {
        return raw.orEmpty().trim().uppercase(Locale.getDefault())
    }

    private fun showToast(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun addTruck(name: String) {
        val currentTrucks = sharedPref.getStringSet(truckPrefKey, mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        currentTrucks.add(name)
        sharedPref.edit().putStringSet(truckPrefKey, currentTrucks).apply()
        loadTrucks()
    }

    private fun loadTrucks() {
        truckListContainer.removeAllViews()
        val currentTrucks = sharedPref.getStringSet(truckPrefKey, mutableSetOf()) ?: setOf()

        if (currentTrucks.isEmpty()) {
            val emptyTv = TextView(this)
            emptyTv.text = "Chưa có xe nào. Hãy thêm xe mới!"
            emptyTv.setTextColor(getColor(R.color.text_secondary))
            emptyTv.textAlignment = View.TEXT_ALIGNMENT_CENTER
            emptyTv.setPadding(0, 40, 0, 40)
            truckListContainer.addView(emptyTv)
        }

        for (truckName in currentTrucks) {
            val truckCard = createTruckCard(truckName)
            truckListContainer.addView(truckCard)
        }
    }

    private fun createTruckCard(name: String): View {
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

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.HORIZONTAL
        layout.setPadding(50, 50, 50, 50)

        val icon = TextView(this)
        icon.text = "🚚"
        icon.textSize = 24f

        val textView = TextView(this)
        textView.text = name
        textView.setTextColor(getColor(R.color.white))
        textView.textSize = 18f
        textView.setPadding(30, 0, 0, 0)
        textView.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        val arrow = TextView(this)
        arrow.text = "❯"
        arrow.setTextColor(getColor(R.color.text_secondary))

        layout.addView(icon)
        layout.addView(textView)
        layout.addView(arrow)

        card.addView(layout)

        card.setOnClickListener {
            openTruckDetail(name)
        }

        return card
    }

    private fun openTruckDetail(name: String) {
        val intent = Intent(this, TruckDetailActivity::class.java)
        intent.putExtra("TRUCK_NAME", name)
        targetMonth?.let { intent.putExtra(TruckDetailActivity.EXTRA_TARGET_MONTH, it) }
        targetYear?.let { intent.putExtra(TruckDetailActivity.EXTRA_TARGET_YEAR, it) }
        startActivity(intent)
    }
}
