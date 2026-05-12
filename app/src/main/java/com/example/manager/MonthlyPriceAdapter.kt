package com.example.manager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

class MonthlyPriceAdapter(
    private var routes: List<MonthlyPriceLookup.RoutePricing>,
    private val onEdit: (MonthlyPriceLookup.RoutePricing) -> Unit,
    private val onDelete: (MonthlyPriceLookup.RoutePricing) -> Unit
) : RecyclerView.Adapter<MonthlyPriceAdapter.ViewHolder>() {

    fun updateData(newRoutes: List<MonthlyPriceLookup.RoutePricing>) {
        val diffResult = DiffUtil.calculateDiff(RouteDiffCallback(routes, newRoutes))
        routes = newRoutes.toList()
        diffResult.dispatchUpdatesTo(this)
    }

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
        val route = routes[position]
        holder.tvName.text = route.name
        
        val displayFee = if (route.driverFee > 0) CurrencyUtils.formatAmount(route.driverFee) else "0"
        val displayIncome = if (route.income > 0) CurrencyUtils.formatAmount(route.income) else "0"
        holder.tvPrice.text = "TX: $displayFee VND\nThu: $displayIncome VND"

        holder.btnEdit.setOnClickListener {
            // Show context menu for edit/delete
            val context = holder.itemView.context
            androidx.appcompat.widget.PopupMenu(context, holder.btnEdit).apply {
                menuInflater.inflate(R.menu.menu_route_actions, menu)
                setOnMenuItemClickListener { menuItem ->
                    when (menuItem.itemId) {
                        R.id.action_edit -> {
                            onEdit(route)
                            true
                        }
                        R.id.action_delete -> {
                            onDelete(route)
                            true
                        }
                        else -> false
                    }
                }
                show()
            }
        }
    }

    override fun getItemCount() = routes.size

    private class RouteDiffCallback(
        private val oldList: List<MonthlyPriceLookup.RoutePricing>,
        private val newList: List<MonthlyPriceLookup.RoutePricing>
    ) : DiffUtil.Callback() {
        override fun getOldListSize() = oldList.size
        override fun getNewListSize() = newList.size

        override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int) =
            oldList[oldItemPosition].name == newList[newItemPosition].name

        override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int) =
            oldList[oldItemPosition] == newList[newItemPosition]
    }
}