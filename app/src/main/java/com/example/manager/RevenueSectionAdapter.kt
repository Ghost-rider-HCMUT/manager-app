package com.example.manager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class RevenueSectionAdapter(
    private var items: List<RevenueReportActivity.RevenueListItem>
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private companion object {
        const val TYPE_HEADER = 1
        const val TYPE_ENTRY = 2
    }

    class HeaderViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvHeader: TextView = view.findViewById(R.id.tvRevenueSectionHeader)
    }

    class EntryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvPrimary: TextView = view.findViewById(R.id.tvRevenueEntryPrimary)
        val tvSecondary: TextView = view.findViewById(R.id.tvRevenueEntrySecondary)
        val tvAmount: TextView = view.findViewById(R.id.tvRevenueEntryAmount)
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is RevenueReportActivity.RevenueListItem.Header -> TYPE_HEADER
            is RevenueReportActivity.RevenueListItem.Entry -> TYPE_ENTRY
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderViewHolder(
                inflater.inflate(R.layout.item_revenue_section_header, parent, false)
            )
            else -> EntryViewHolder(
                inflater.inflate(R.layout.item_revenue_section_entry, parent, false)
            )
        }
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is RevenueReportActivity.RevenueListItem.Header -> {
                (holder as HeaderViewHolder).tvHeader.text = item.title
            }
            is RevenueReportActivity.RevenueListItem.Entry -> {
                val entryHolder = holder as EntryViewHolder
                entryHolder.tvPrimary.text = item.primary
                entryHolder.tvSecondary.text = item.secondary
                entryHolder.tvAmount.text = if (item.isExpense) {
                    "${item.amountLabel}: -${CurrencyUtils.formatAmount(item.amountVnd)} VND"
                } else {
                    "${item.amountLabel}: ${CurrencyUtils.formatAmount(item.amountVnd)} VND"
                }
                val colorRes = if (item.isExpense) R.color.expense_red else R.color.income_green
                entryHolder.tvAmount.setTextColor(ContextCompat.getColor(entryHolder.itemView.context, colorRes))
            }
        }
    }

    fun update(newItems: List<RevenueReportActivity.RevenueListItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
