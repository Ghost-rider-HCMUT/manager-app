package com.example.manager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

class InitialExpenseAdapter(
    private val items: MutableList<InitialExpenseDetailActivity.InitialExpenseItem>
) : RecyclerView.Adapter<InitialExpenseAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvDate: TextView = view.findViewById(R.id.tvExpenseDate)
        val tvTruck: TextView = view.findViewById(R.id.tvExpenseTruck)
        val tvDriver: TextView = view.findViewById(R.id.tvExpenseDriver)
        val tvAmount: TextView = view.findViewById(R.id.tvExpenseAmount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_initial_expense, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val dateFormat = SimpleDateFormat("dd/MM", Locale.getDefault())
        
        holder.tvDate.text = dateFormat.format(Date(item.date))
        holder.tvTruck.text = "Xe: ${item.truckName}"
        
        val driverInfo = if (!CurrencyUtils.isNullOrBlankOrNullString(item.driverName2)) {
            "TX1: ${item.driverName} | TX2: ${item.driverName2}"
        } else {
            "TX: ${item.driverName}"
        }
        holder.tvDriver.text = driverInfo
        holder.tvAmount.text = CurrencyUtils.formatAmount(item.amount)
    }

    override fun getItemCount() = items.size

    fun updateData(newItems: List<InitialExpenseDetailActivity.InitialExpenseItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
