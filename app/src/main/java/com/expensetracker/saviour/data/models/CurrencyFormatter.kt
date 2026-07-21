package com.expensetracker.saviour.data.models

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

object CurrencyFormatter {
    private val inr: NumberFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }
    fun string(amount: BigDecimal): String = inr.format(amount)
    fun string(amount: Double): String = inr.format(amount)
}
