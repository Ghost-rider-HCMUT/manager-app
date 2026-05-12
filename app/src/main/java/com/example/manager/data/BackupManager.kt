package com.example.manager.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.example.manager.CurrencyUtils
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {
    private const val BACKUP_SCHEMA_VERSION = 1
    private const val PREFS_NAME = "AppPrefs"

    data class ExportStats(
        val tripCount: Int,
        val additionalExpenseCount: Int,
        val agentPaymentCount: Int,
        val prefCount: Int
    )

    data class ImportStats(
        val tripCount: Int,
        val additionalExpenseCount: Int,
        val agentPaymentCount: Int,
        val prefCount: Int
    )

    suspend fun hasAnyBusinessData(context: Context): Boolean {
        val db = AppDatabase.getDatabase(context)
        if (db.tripDao().getAllTrips().isNotEmpty()) return true
        if (db.additionalExpenseDao().getAll().isNotEmpty()) return true
        if (db.agentPaymentDao().getAllPayments().isNotEmpty()) return true

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trucks = prefs.getStringSet("TRUCK_LIST", emptySet()) ?: emptySet()
        if (trucks.any { it.isNotBlank() }) return true

        if (DriverStore.getDrivers(prefs).any { it.name.isNotBlank() }) return true

        val allPrefs = prefs.all
        if (allPrefs.keys.any { it.startsWith("DRIVER_ADVANCES_") }) return true
        if (allPrefs.keys.any { it.startsWith("TRUCK_CURRENCY_") }) return true

        return false
    }

    suspend fun exportToUri(context: Context, uri: Uri): ExportStats {
        val db = AppDatabase.getDatabase(context)
        val trips = db.tripDao().getAllTrips()
        val additionalExpenses = db.additionalExpenseDao().getAll()
        val agentPayments = db.agentPaymentDao().getAllPayments()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefMap = prefs.all

        val root = JSONObject().apply {
            put("schemaVersion", BACKUP_SCHEMA_VERSION)
            put("appPackage", context.packageName)
            put("exportedAt", System.currentTimeMillis())
            put("trips", JSONArray().apply {
                trips.forEach { trip ->
                    put(JSONObject().apply {
                        put("id", trip.id)
                        put("truckName", trip.truckName)
                        put("date", trip.date)
                        put("driverName", trip.driverName)
                        put("driverName2", trip.driverName2 ?: JSONObject.NULL)
                        put("route", trip.route)
                        put("income", trip.income)
                        put("revenue", trip.revenue)
                        put("initialExpense", trip.initialExpense)
                        put("fuelCost", trip.fuelCost)
                        put("repairCost", trip.repairCost)
                        put("otherCost", trip.otherCost)
                        put("currency", trip.currency)
                        put("incomeCurrency", trip.incomeCurrency)
                        put("driverFeeCurrency", trip.driverFeeCurrency)
                        put("initialExpenseCurrency", trip.initialExpenseCurrency)
                        put("fuelCurrency", trip.fuelCurrency)
                        put("repairCurrency", trip.repairCurrency)
                        put("otherCurrency", trip.otherCurrency)
                        put("repairNote", trip.repairNote ?: JSONObject.NULL)
                        put("month", trip.month)
                        put("year", trip.year)
                    })
                }
            })
            put("additionalExpenses", JSONArray().apply {
                additionalExpenses.forEach { expense ->
                    put(JSONObject().apply {
                        put("id", expense.id)
                        put("date", expense.date)
                        put("truckName", expense.truckName)
                        put("amount", expense.amount)
                        put("reason", expense.reason)
                        put("currency", expense.currency)
                        put("month", expense.month)
                        put("year", expense.year)
                        put("debtMonth", expense.debtMonth)
                        put("debtYear", expense.debtYear)
                    })
                }
            })
            put("agentPayments", JSONArray().apply {
                agentPayments.forEach { payment ->
                    put(JSONObject().apply {
                        put("id", payment.id)
                        put("agentName", payment.agentName)
                        put("date", payment.date)
                        put("amount", payment.amount)
                        put("note", payment.note)
                        put("debtMonth", payment.debtMonth)
                        put("debtYear", payment.debtYear)
                    })
                }
            })
            put("preferences", JSONArray().apply {
                prefMap.forEach { (key, value) ->
                    when (value) {
                        is String -> put(prefEntry(key, "string", value))
                        is Int -> put(prefEntry(key, "int", value))
                        is Long -> put(prefEntry(key, "long", value))
                        is Float -> put(prefEntry(key, "float", value))
                        is Boolean -> put(prefEntry(key, "boolean", value))
                        is Set<*> -> {
                            val stringSet = value.filterIsInstance<String>()
                            put(JSONObject().apply {
                                put("key", key)
                                put("type", "string_set")
                                put("value", JSONArray().apply { stringSet.forEach { add -> put(add) } })
                            })
                        }
                    }
                }
            })
        }

        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8).use { writer ->
            requireNotNull(writer) { "Không mở được file để ghi" }
            writer.write(root.toString(2))
            writer.flush()
        }

        return ExportStats(
            tripCount = trips.size,
            additionalExpenseCount = additionalExpenses.size,
            agentPaymentCount = agentPayments.size,
            prefCount = prefMap.size
        )
    }

    suspend fun importFromUri(context: Context, uri: Uri, overwriteExisting: Boolean): ImportStats {
        val content = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8).use { reader ->
            requireNotNull(reader) { "Không mở được file backup" }
            reader.readText()
        }

        val root = JSONObject(content)
        val schemaVersion = root.optInt("schemaVersion", -1)
        require(schemaVersion == BACKUP_SCHEMA_VERSION) {
            "File backup không tương thích (schemaVersion=$schemaVersion)"
        }

        val tripsArray = root.optJSONArray("trips") ?: JSONArray()
        val additionalArray = root.optJSONArray("additionalExpenses") ?: JSONArray()
        val agentPaymentsArray = root.optJSONArray("agentPayments") ?: JSONArray()
        val prefsArray = root.optJSONArray("preferences") ?: JSONArray()

        val db = AppDatabase.getDatabase(context)
        val tripDao = db.tripDao()
        val additionalDao = db.additionalExpenseDao()
        val agentPaymentDao = db.agentPaymentDao()

        if (overwriteExisting) {
            tripDao.deleteAllTrips()
            additionalDao.deleteAll()
            agentPaymentDao.deleteAllPayments()
        }

        for (i in 0 until tripsArray.length()) {
            val item = tripsArray.getJSONObject(i)
            tripDao.insertTrip(
                Trip(
                    id = if (overwriteExisting) 0 else item.optInt("id", 0),
                    truckName = item.optString("truckName", ""),
                    date = item.optLong("date", System.currentTimeMillis()),
                    driverName = CurrencyUtils.safeString(item.optString("driverName", "")),
                    driverName2 = if (item.isNull("driverName2")) null else CurrencyUtils.safeString(item.optString("driverName2", "")).ifBlank { null },
                    route = item.optString("route", ""),
                    income = item.optDouble("income", 0.0),
                    revenue = item.optDouble("revenue", 0.0),
                    initialExpense = item.optDouble("initialExpense", 0.0),
                    fuelCost = item.optDouble("fuelCost", 0.0),
                    repairCost = item.optDouble("repairCost", 0.0),
                    otherCost = item.optDouble("otherCost", 0.0),
                    currency = item.optString("currency", "VND"),
                    incomeCurrency = item.optString("incomeCurrency", "VND"),
                    driverFeeCurrency = item.optString("driverFeeCurrency", "VND"),
                    initialExpenseCurrency = item.optString("initialExpenseCurrency", "VND"),
                    fuelCurrency = item.optString("fuelCurrency", "VND"),
                    repairCurrency = item.optString("repairCurrency", "VND"),
                    otherCurrency = item.optString("otherCurrency", "VND"),
                    repairNote = item.optString("repairNote", "").ifBlank { null },
                    month = item.optInt("month", 1),
                    year = item.optInt("year", 1970)
                )
            )
        }

        for (i in 0 until additionalArray.length()) {
            val item = additionalArray.getJSONObject(i)
            additionalDao.insert(
                AdditionalExpense(
                    id = if (overwriteExisting) 0 else item.optInt("id", 0),
                    date = item.optLong("date", System.currentTimeMillis()),
                    truckName = item.optString("truckName", ""),
                    amount = item.optDouble("amount", 0.0),
                    reason = item.optString("reason", ""),
                    currency = item.optString("currency", "VND"),
                    month = item.optInt("month", 1),
                    year = item.optInt("year", 1970),
                    debtMonth = item.optInt("debtMonth", item.optInt("month", 1)),
                    debtYear = item.optInt("debtYear", item.optInt("year", 1970))
                )
            )
        }

        for (i in 0 until agentPaymentsArray.length()) {
            val item = agentPaymentsArray.getJSONObject(i)
            agentPaymentDao.insertPayment(
                AgentPayment(
                    id = if (overwriteExisting) 0 else item.optInt("id", 0),
                    agentName = item.optString("agentName", ""),
                    date = item.optLong("date", System.currentTimeMillis()),
                    amount = item.optDouble("amount", 0.0),
                    note = item.optString("note", ""),
                    debtMonth = item.optInt("debtMonth", 1),
                    debtYear = item.optInt("debtYear", 2024)
                )
            )
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hadKipRate = prefs.contains(CurrencyUtils.PREF_RATE_KIP_TO_VND)
        val hadThbRate = prefs.contains(CurrencyUtils.PREF_RATE_THB_TO_VND)
        prefs.edit(commit = true) {
            if (overwriteExisting) {
                clear()
            }
            for (i in 0 until prefsArray.length()) {
                val item = prefsArray.getJSONObject(i)
                val key = item.optString("key", "")
                val type = item.optString("type", "")
                if (key.isBlank()) continue

                when (type) {
                    "string" -> putString(key, item.optString("value", ""))
                    "int" -> putInt(key, item.optInt("value", 0))
                    "long" -> putLong(key, item.optLong("value", 0L))
                    "float" -> putFloat(key, item.optDouble("value", 0.0).toFloat())
                    "boolean" -> putBoolean(key, item.optBoolean("value", false))
                    "string_set" -> {
                        val arr = item.optJSONArray("value") ?: JSONArray()
                        val set = mutableSetOf<String>()
                        for (j in 0 until arr.length()) {
                            set.add(arr.optString(j, ""))
                        }
                        putStringSet(key, set)
                    }
                }
            }

            // Ensure currency rates still have sane values after import.
            if (!hadKipRate && !prefsArrayContainsKey(prefsArray, CurrencyUtils.PREF_RATE_KIP_TO_VND)) {
                putFloat(CurrencyUtils.PREF_RATE_KIP_TO_VND, 1.2f)
            }
            if (!hadThbRate && !prefsArrayContainsKey(prefsArray, CurrencyUtils.PREF_RATE_THB_TO_VND)) {
                putFloat(CurrencyUtils.PREF_RATE_THB_TO_VND, 750f)
            }
        }

        // Dọn dẹp danh sách tài xế sau khi import
        DriverStore.cleanupDrivers(prefs)

        return ImportStats(
            tripCount = tripsArray.length(),
            additionalExpenseCount = additionalArray.length(),
            agentPaymentCount = agentPaymentsArray.length(),
            prefCount = prefsArray.length()
        )
    }

    private fun prefEntry(key: String, type: String, value: Any): JSONObject {
        return JSONObject().apply {
            put("key", key)
            put("type", type)
            put("value", value)
        }
    }

    private fun prefsArrayContainsKey(array: JSONArray, key: String): Boolean {
        for (i in 0 until array.length()) {
            if (array.optJSONObject(i)?.optString("key") == key) {
                return true
            }
        }
        return false
    }
}
