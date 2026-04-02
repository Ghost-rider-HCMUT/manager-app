package com.example.manager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.Driver

class DriverAdapter(
    private var drivers: List<Driver>,
    private val onClick: (Driver) -> Unit,
    private val onEdit: (Driver) -> Unit,
    private val onDelete: (Driver) -> Unit
) : RecyclerView.Adapter<DriverAdapter.DriverViewHolder>() {

    fun updateData(newDrivers: List<Driver>) {
        val diffResult = DiffUtil.calculateDiff(DriverDiffCallback(drivers, newDrivers))
        // Keep adapter state isolated from external mutable lists.
        drivers = newDrivers.toList()
        diffResult.dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DriverViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_driver, parent, false)
        return DriverViewHolder(view)
    }

    override fun getItemCount(): Int = drivers.size

    override fun onBindViewHolder(holder: DriverViewHolder, position: Int) {
        holder.bind(drivers[position])
    }

    inner class DriverViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tvDriverName)
        private val tvMeta: TextView = itemView.findViewById(R.id.tvDriverMeta)
        private val btnEdit: ImageView = itemView.findViewById(R.id.btnEditDriver)
        private val btnDelete: ImageView = itemView.findViewById(R.id.btnDeleteDriver)

        fun bind(driver: Driver) {
            tvName.text = driver.name
            val phone = CurrencyUtils.safeString(driver.phone).ifBlank { "Chưa có SĐT" }
            val hometown = CurrencyUtils.safeString(driver.hometown).ifBlank { "Chưa có quê quán" }
            tvMeta.text = "$phone • $hometown"

            itemView.setOnClickListener { onClick(driver) }
            btnEdit.setOnClickListener { onEdit(driver) }
            btnDelete.setOnClickListener { onDelete(driver) }
        }
    }

    private class DriverDiffCallback(
        private val oldList: List<Driver>,
        private val newList: List<Driver>
    ) : DiffUtil.Callback() {
        override fun getOldListSize() = oldList.size
        override fun getNewListSize() = newList.size

        override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int) =
            oldList[oldItemPosition].name == newList[newItemPosition].name

        override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int) =
            oldList[oldItemPosition] == newList[newItemPosition]
    }
}
