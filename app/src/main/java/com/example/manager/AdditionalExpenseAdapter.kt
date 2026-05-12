package com.example.manager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.AdditionalExpense
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdditionalExpenseAdapter(
    private val items: MutableList<AdditionalExpense>,
    private val onEdit: (AdditionalExpense) -> Unit,
    private val onDelete: (AdditionalExpense) -> Unit
) : RecyclerView.Adapter<AdditionalExpenseAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvDate: TextView = view.findViewById(R.id.tvAdditionalExpenseDate)
        val tvTruck: TextView = view.findViewById(R.id.tvAdditionalExpenseTruck)
        val tvReason: TextView = view.findViewById(R.id.tvAdditionalExpenseReason)
        val tvAmount: TextView = view.findViewById(R.id.tvAdditionalExpenseAmount)
        val ivEdit: ImageView = view.findViewById(R.id.ivEditAdditionalExpense)
        val ivDelete: ImageView = view.findViewById(R.id.ivDeleteAdditionalExpense)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_additional_expense, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val dateFormat = SimpleDateFormat("dd/MM", Locale.getDefault())

        holder.tvDate.text = dateFormat.format(Date(item.date))
        holder.tvTruck.text = "Xe: ${item.truckName}"
        
        // Hiển thị cả lý do và tháng đóng nợ
        val debtMonthText = MonthContext.format(item.debtMonth, item.debtYear)
        holder.tvReason.text = "${item.reason}\n(Đóng cho: $debtMonthText)"
        
        holder.tvAmount.text = CurrencyUtils.formatAmount(item.amount)

        holder.ivEdit.setOnClickListener { onEdit(item) }
        holder.ivDelete.setOnClickListener { onDelete(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<AdditionalExpense>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
