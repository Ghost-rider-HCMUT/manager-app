package com.example.manager.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query

@Dao
interface AgentPaymentDao {
    @Query("SELECT * FROM agent_payments WHERE agentName = :agentName ORDER BY date DESC")
    suspend fun getPaymentsByAgent(agentName: String): List<AgentPayment>

    @Query("SELECT * FROM agent_payments ORDER BY date DESC")
    suspend fun getAllPayments(): List<AgentPayment>

    @Query("SELECT * FROM agent_payments WHERE agentName = :agentName AND debtMonth = :debtMonth AND debtYear = :debtYear ORDER BY date DESC")
    suspend fun getPaymentsByAgentAndDebtMonth(agentName: String, debtMonth: Int, debtYear: Int): List<AgentPayment>

    @Insert
    suspend fun insertPayment(payment: AgentPayment)

    @Delete
    suspend fun deletePayment(payment: AgentPayment)

    @Query("SELECT SUM(amount) FROM agent_payments WHERE agentName = :agentName")
    suspend fun getTotalPaidByAgent(agentName: String): Double?

    @Query("SELECT SUM(amount) FROM agent_payments WHERE agentName = :agentName AND debtMonth = :debtMonth AND debtYear = :debtYear")
    suspend fun getTotalPaidByAgentAndDebtMonth(agentName: String, debtMonth: Int, debtYear: Int): Double?

    @Query("DELETE FROM agent_payments")
    suspend fun deleteAllPayments()
}
