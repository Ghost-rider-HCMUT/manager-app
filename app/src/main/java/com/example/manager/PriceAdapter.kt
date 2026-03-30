package com.example.manager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject

class PriceAdapter(
    private val items: List<JSONObject>,
    private val onActionClick: (Int, String) -> Unit
) : RecyclerView.Adapter<PriceAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvProductName)
        val tvPrice: TextView = view.findViewById(R.id.tvUnitPrice)
        val btnEdit: ImageView = view.findViewById(R.id.btnEditRow)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_price_row, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvName.text = item.optString("name")
        val fee = item.optString("price")
        val income = item.optString("income")
        val displayFee = if (fee.isBlank()) "0" else fee
        val displayIncome = if (income.isBlank()) "0" else income
        holder.tvPrice.text = "TX: $displayFee VND\nThu: $displayIncome VND"

        holder.btnEdit.setOnClickListener {
            onActionClick(position, "MORE")
        }
    }

    override fun getItemCount() = items.size
}