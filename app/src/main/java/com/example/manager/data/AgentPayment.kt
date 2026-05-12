package com.example.manager.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "agent_payments")
data class AgentPayment(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val agentName: String,
    val date: Long,
    val amount: Double,
    val note: String = "",
    val debtMonth: Int = 1, // Tháng bị trừ nợ
    val debtYear: Int = 2024 // Năm bị trừ nợ
)
