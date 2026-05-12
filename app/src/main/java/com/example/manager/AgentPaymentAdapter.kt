package com.example.manager

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.manager.data.AgentPayment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AgentPaymentAdapter(
    private var payments: List<AgentPayment>,
    private val onDelete: (AgentPayment) -> Unit
) : RecyclerView.Adapter<AgentPaymentAdapter.PaymentViewHolder>() {

    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    inner class PaymentViewHolder(itemView: android.view.View) : RecyclerView.ViewHolder(itemView) {
        private val tvDate: TextView = itemView.findViewById(R.id.tvPaymentDate)
        private val tvAmount: TextView = itemView.findViewById(R.id.tvPaymentAmount)
        private val tvNote: TextView = itemView.findViewById(R.id.tvPaymentNote)
        private val tvDebtMonth: TextView = itemView.findViewById(R.id.tvPaymentDebtMonth)
        private val btnDelete: android.widget.ImageButton = itemView.findViewById(R.id.btnDeletePayment)

        fun bind(payment: AgentPayment) {
            tvDate.text = dateFormat.format(Date(payment.date))
            tvAmount.text = CurrencyUtils.formatAmount(payment.amount)
            tvNote.text = if (payment.note.isBlank()) "(Không có ghi chú)" else payment.note
            tvDebtMonth.text = "Đóng cho: ${MonthContext.format(payment.debtMonth, payment.debtYear)}"
            btnDelete.setOnClickListener { onDelete(payment) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PaymentViewHolder {
        val itemView = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_agent_payment, parent, false)
        return PaymentViewHolder(itemView)
    }

    override fun onBindViewHolder(holder: PaymentViewHolder, position: Int) {
        holder.bind(payments[position])
    }

    override fun getItemCount() = payments.size

    fun updateData(newPayments: List<AgentPayment>) {
        payments = newPayments
        notifyDataSetChanged()
    }
}
