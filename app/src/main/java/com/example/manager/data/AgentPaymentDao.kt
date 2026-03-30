package com.example.manager.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query

@Dao
interface AgentPaymentDao {
    @Query("SELECT * FROM agent_payments WHERE agentName = :agentName ORDER BY date DESC")
    suspend fun getPaymentsByAgent(agentName: String): List<AgentPayment>

    @Insert
    suspend fun insertPayment(payment: AgentPayment)

    @Delete
    suspend fun deletePayment(payment: AgentPayment)

    @Query("SELECT SUM(amount) FROM agent_payments WHERE agentName = :agentName")
    suspend fun getTotalPaidByAgent(agentName: String): Double?
}
