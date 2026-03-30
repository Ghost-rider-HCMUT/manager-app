package com.example.manager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.DriverAdvance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DriverAdvanceAdapter(
    private var items: List<DriverAdvance>
) : RecyclerView.Adapter<DriverAdvanceAdapter.DriverAdvanceViewHolder>() {

    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    fun updateData(newItems: List<DriverAdvance>) {
        val diffResult = DiffUtil.calculateDiff(AdvanceDiffCallback(items, newItems))
        items = newItems
        diffResult.dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DriverAdvanceViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_driver_advance, parent, false)
        return DriverAdvanceViewHolder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: DriverAdvanceViewHolder, position: Int) {
        holder.bind(items[position])
    }

    inner class DriverAdvanceViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvDate: TextView = itemView.findViewById(R.id.tvAdvanceDate)
        private val tvAmount: TextView = itemView.findViewById(R.id.tvAdvanceAmount)
        private val tvNote: TextView = itemView.findViewById(R.id.tvAdvanceNote)

        fun bind(item: DriverAdvance) {
            tvDate.text = dateFormat.format(Date(item.date))
            tvAmount.text = "Ứng: ${CurrencyUtils.formatAmount(item.amount)} ${item.currency}"
            tvNote.text = if (item.note.isBlank()) "-" else item.note
        }
    }

    private inner class AdvanceDiffCallback(
        private val oldList: List<DriverAdvance>,
        private val newList: List<DriverAdvance>
    ) : DiffUtil.Callback() {
        override fun getOldListSize() = oldList.size
        override fun getNewListSize() = newList.size

        override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int) =
            oldList[oldItemPosition].date == newList[newItemPosition].date && 
            oldList[oldItemPosition].amount == newList[newItemPosition].amount

        override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int) =
            oldList[oldItemPosition] == newList[newItemPosition]
    }
}
