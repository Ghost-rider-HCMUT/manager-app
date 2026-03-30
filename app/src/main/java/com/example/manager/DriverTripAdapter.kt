package com.example.manager

import android.content.SharedPreferences
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.Trip
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DriverTripAdapter(
    private var trips: List<Trip>,
    private val sharedPref: SharedPreferences
) : RecyclerView.Adapter<DriverTripAdapter.DriverTripViewHolder>() {

    private val dateFormatter = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    fun updateData(newTrips: List<Trip>) {
        val diffResult = DiffUtil.calculateDiff(TripDiffCallback(trips, newTrips))
        trips = newTrips
        diffResult.dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DriverTripViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_driver_trip, parent, false)
        return DriverTripViewHolder(view)
    }

    override fun getItemCount(): Int = trips.size

    override fun onBindViewHolder(holder: DriverTripViewHolder, position: Int) {
        holder.bind(trips[position], position)
    }

    inner class DriverTripViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvDate: TextView = itemView.findViewById(R.id.tvDriverTripDate)
        private val tvTruckRoute: TextView = itemView.findViewById(R.id.tvDriverTripTruckRoute)
        private val tvAmount: TextView = itemView.findViewById(R.id.tvDriverTripAmount)

        fun bind(trip: Trip, position: Int) {
            // Hiển thị số tiền THỰC NHẬN của tài xế này (1 phần nếu đi 2 người, 2 phần nếu đi 1 mình)
            val perDriverIncomeVnd = PriceLookup.resolvePerDriverFeeVnd(trip, sharedPref)

            tvDate.text = dateFormatter.format(Date(trip.date))
            val route = trip.route.takeIf { it.isNotBlank() } ?: "Không rõ lộ trình"
            tvTruckRoute.text = "Chuyến ${position + 1}: $route\nXe: ${trip.truckName}"
            tvAmount.text = "Tiền nhận: ${CurrencyUtils.formatAmount(perDriverIncomeVnd)} VND"
        }
    }

    private inner class TripDiffCallback(
        private val oldList: List<Trip>,
        private val newList: List<Trip>
    ) : DiffUtil.Callback() {
        override fun getOldListSize() = oldList.size
        override fun getNewListSize() = newList.size

        override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int) =
            oldList[oldItemPosition].id == newList[newItemPosition].id

        override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int) =
            oldList[oldItemPosition] == newList[newItemPosition]
    }
}
