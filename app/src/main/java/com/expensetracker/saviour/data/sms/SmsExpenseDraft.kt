package com.expensetracker.saviour.data.sms

import com.expensetracker.saviour.data.models.BigDecimalAsStringSerializer
import com.expensetracker.saviour.data.models.Category
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.util.UUID

/**
 * A pending SMS-detected transaction waiting for the user to review in-app.
 *
 * Created by [SMSReceiver] / [SmsParser] and held in [SaviourApplication.smsReviewFlow]
 * until the user accepts or skips it in [SmsReviewScreen].
 *
 * Annotated with [@Serializable] so the queue can be persisted to SharedPreferences
 * and survive process kill / app restart.
 */
@Serializable
data class SmsExpenseDraft(
    val id: String = UUID.randomUUID().toString(),
    /** Merchant / payee name, title-cased. */
    val title: String,
    val category: Category,
    @Serializable(with = BigDecimalAsStringSerializer::class)
    val amount: BigDecimal,
    /** Human-readable date, e.g. "Jun 16, 2026". */
    val dateLabel: String,
    val rawSms: String = "",
)
