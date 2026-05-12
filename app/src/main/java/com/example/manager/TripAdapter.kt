package com.example.manager

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.Trip
import java.text.SimpleDateFormat
import java.util.*

class TripAdapter(
    private var trips: List<Trip>,
    private val appSharedPref: android.content.SharedPreferences,
    private val onEdit: (Trip) -> Unit,
    private val onDelete: (Trip) -> Unit
) : RecyclerView.Adapter<TripAdapter.TripViewHolder>() {

    fun updateData(newTrips: List<Trip>) {
        val diffResult = DiffUtil.calculateDiff(TripDiffCallback(trips, newTrips))
        trips = newTrips
        diffResult.dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TripViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_trip, parent, false)
        return TripViewHolder(view)
    }

    override fun onBindViewHolder(holder: TripViewHolder, position: Int) {
        holder.bind(trips[position])
    }

    override fun getItemCount() = trips.size

    inner class TripViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvDate: TextView = view.findViewById(R.id.tvTripItemDate)
        private val tvRoute: TextView = view.findViewById(R.id.tvTripItemRoute)
        private val tvDriver: TextView = view.findViewById(R.id.tvTripItemDriver)
        private val tvRevenue: TextView = view.findViewById(R.id.tvTripItemRevenue)
        private val tvExpense: TextView = view.findViewById(R.id.tvTripItemExpense)
        private val tvCostBreakdown: TextView = view.findViewById(R.id.tvTripItemCostBreakdown)
        private val tvProfit: TextView = view.findViewById(R.id.tvTripItemProfit)

        fun bind(trip: Trip) {
            val sdf = SimpleDateFormat("dd/MM", Locale.getDefault())
            tvDate.text = sdf.format(Date(trip.date))
            tvRoute.text = trip.route
            tvDriver.text = "Tài xế: ${trip.driverName}"

            // Dùng PriceLookup: income/driverFee tham chiếu bảng giá hiện tại
            val resolvedIncome = PriceLookup.resolveIncome(trip, appSharedPref)
            val resolvedDriverFee = PriceLookup.resolveDriverFee(trip, appSharedPref)

            tvRevenue.text = "Thu về: ${CurrencyUtils.formatAmount(resolvedIncome)} ${trip.incomeCurrency}"

            val totalCostVnd =
                CurrencyUtils.convertToVndWithMonthlyRate(resolvedDriverFee, trip.driverFeeCurrency, appSharedPref, trip.month, trip.year) +
                CurrencyUtils.convertToVndWithMonthlyRate(trip.fuelCost, trip.fuelCurrency, appSharedPref, trip.month, trip.year) +
                CurrencyUtils.convertToVndWithMonthlyRate(trip.repairCost, trip.repairCurrency, appSharedPref, trip.month, trip.year) +
                CurrencyUtils.convertToVndWithMonthlyRate(trip.otherCost, trip.otherCurrency, appSharedPref, trip.month, trip.year)
            tvExpense.text = "Tổng chi: ${CurrencyUtils.formatAmount(totalCostVnd)} VND"

            val driverFee = "TX: ${CurrencyUtils.formatAmount(resolvedDriverFee)} ${trip.driverFeeCurrency}"
            val initialExpense = "Ban đầu: ${CurrencyUtils.formatAmount(trip.initialExpense)} ${trip.initialExpenseCurrency}"
            val fuel = "Dầu: ${CurrencyUtils.formatAmount(trip.fuelCost)} ${trip.fuelCurrency}"
            val repair = "Sửa: ${CurrencyUtils.formatAmount(trip.repairCost)} ${trip.repairCurrency}"
            val other = "Khác: ${CurrencyUtils.formatAmount(trip.otherCost)} ${trip.otherCurrency}"
            tvCostBreakdown.text = "$driverFee | $initialExpense\n$fuel | $repair | $other"

            tvProfit.visibility = View.GONE

            itemView.setOnClickListener {
                onEdit(trip)
            }

            itemView.setOnLongClickListener {
                onDelete(trip)
                true
            }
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