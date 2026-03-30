package com.example.manager.data

data class Driver(
    val name: String,
    val birthday: String = "",
    val phone: String = "",
    val hometown: String = "",
    val debt: Double = 0.0,
    val advance: Double = 0.0
)
