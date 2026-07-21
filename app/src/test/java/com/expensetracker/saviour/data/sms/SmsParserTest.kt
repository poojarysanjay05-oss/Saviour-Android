package com.expensetracker.saviour.data.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Unit tests for [TransactionExtractor] covering the major Indian bank and UPI
 * SMS formats. These run on the JVM — no Android dependencies required.
 *
 * Bank formats covered:
 *   SBI     — "Dear UPI user A/C X… debited by … trf to … Refno …"
 *   HDFC    — "₹… debited from A/C …XXXX via UPI … Merchant … on …"
 *   ICICI   — "ICICI Bank Ac XX… debited Rs … UPI … to … on …"
 *   Axis    — "Rs.… debited from Axis Bank A/c …XXXX to … UPI Ref …"
 *   UPI     — generic VPA / PhonePe / GPay style
 *   Failure — OTP, promo, credit, non-transactional
 */
class SmsParserTest {

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private fun assertAmount(expected: String, sms: String) {
        val amount = TransactionExtractor.extractAmount(sms)
        assertNotNull("Expected amount '$expected' in: $sms", amount)
        assertEquals(BigDecimal(expected), amount)
    }

    private fun assertMerchant(expected: String, sms: String) {
        val merchant = TransactionExtractor.extractMerchant(sms)
        assertEquals("merchant mismatch for: $sms", expected.lowercase(), merchant.lowercase())
    }

    private fun assertAccount(expected: String, sms: String) {
        val account = TransactionExtractor.extractAccount(sms)
        assertEquals("account mismatch for: $sms", expected, account)
    }

    private fun assertReference(expected: String, sms: String) {
        val ref = TransactionExtractor.extractReference(sms)
        assertEquals("reference mismatch for: $sms", expected, ref)
    }

    private fun assertDate(expected: String, sms: String) {
        val date = TransactionExtractor.extractDate(sms)
        assertEquals("date mismatch for: $sms", expected, date)
    }

    private fun assertIsTransactional(sms: String) =
        assertTrue("Expected transactional: $sms", TransactionExtractor.isTransactional(sms))

    private fun assertNotTransactional(sms: String) =
        assertTrue("Expected NOT transactional: $sms", !TransactionExtractor.isTransactional(sms))

    private fun confidence(sms: String): Int {
        val amount    = TransactionExtractor.extractAmount(sms)
        val merchant  = TransactionExtractor.extractMerchant(sms)
        val type      = TransactionExtractor.extractTransactionType(sms)
        val account   = TransactionExtractor.extractAccount(sms)
        val reference = TransactionExtractor.extractReference(sms)
        return TransactionExtractor.computeConfidence(amount, merchant, type, account, reference, sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SBI messages
    // ─────────────────────────────────────────────────────────────────────────

    private val SBI_VIKRAM =
        "Dear UPI user A/C X4065 debited by 56.00 on date 01Jun26 trf to VIKRAM NANHELAL Refno 615250276067 If not u? call-1800111109 for other services-18001234-SBI"

    @Test fun sbi_isTransactional() = assertIsTransactional(SBI_VIKRAM)

    @Test fun sbi_amount() = assertAmount("56.00", SBI_VIKRAM)

    @Test fun sbi_account() = assertAccount("4065", SBI_VIKRAM)

    @Test fun sbi_merchant() = assertMerchant("Vikram Nanhelal", SBI_VIKRAM)

    @Test fun sbi_reference() = assertReference("615250276067", SBI_VIKRAM)

    @Test fun sbi_date() = assertDate("01Jun26", SBI_VIKRAM)

    @Test fun sbi_type() =
        assertEquals(SmsTransactionType.debit, TransactionExtractor.extractTransactionType(SBI_VIKRAM))

    @Test fun sbi_confidence_atLeast70() =
        assertTrue("confidence should be ≥70 for SBI", confidence(SBI_VIKRAM) >= 70)

    @Test fun sbi_swiggy() {
        val sms = "Dear UPI user A/C X1234 debited by 250.00 on date 10Jun26 trf to SWIGGY Refno 700000000001 -SBI"
        assertAmount("250.00", sms)
        assertMerchant("Swiggy", sms)
        assertAccount("1234", sms)
    }

    @Test fun sbi_three_word_merchant() {
        // Regression: "Groww Invest Tec" is 3 words — old pattern only captured 2 and fell through to "Unknown"
        val sms = "Dear UPI user A/C X4065 debited by 5000.00 on date 04Jun26 trf to Groww Invest Tec Refno 109947878270 If not u? call-1800111109 for other services-18001234-SBI"
        assertAmount("5000.00", sms)
        assertAccount("4065", sms)
        assertReference("109947878270", sms)
        val merchant = TransactionExtractor.extractMerchant(sms)
        assertTrue("Expected 'Groww' in merchant, got: '$merchant'",
            merchant.lowercase().contains("groww"))
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HDFC messages
    // ─────────────────────────────────────────────────────────────────────────

    private val HDFC_AMAZON =
        "Rs.1,499.00 debited from HDFC Bank A/C **1234 at Amazon on 10-Jun-26. UPI Ref 123456789012. Not you? Call 18002586161"

    @Test fun hdfc_isTransactional() = assertIsTransactional(HDFC_AMAZON)

    @Test fun hdfc_amount() = assertAmount("1499.00", HDFC_AMAZON)

    @Test fun hdfc_account() = assertAccount("1234", HDFC_AMAZON)

    @Test fun hdfc_merchant() = assertMerchant("Amazon", HDFC_AMAZON)

    @Test fun hdfc_reference() = assertReference("123456789012", HDFC_AMAZON)

    @Test fun hdfc_date() = assertDate("10-Jun-26", HDFC_AMAZON)

    @Test fun hdfc_type() =
        assertEquals(SmsTransactionType.debit, TransactionExtractor.extractTransactionType(HDFC_AMAZON))

    @Test fun hdfc_zomato() {
        // "for MERCHANT on DATE" pattern
        val sms = "₹320.00 debited from A/C **5678 for Zomato on 09-Jun-26. UPI Ref 987654321098. HDFC Bank"
        assertAmount("320.00", sms)
        assertMerchant("Zomato", sms)
        assertAccount("5678", sms)
        assertReference("987654321098", sms)
    }

    @Test fun hdfc_upi_vpa() {
        val sms = "₹500.00 debited from HDFC Bank A/C **9012 via UPI to merchant@okicici on 08-Jun-26. UPI Ref 111222333444."
        assertAmount("500.00", sms)
        // VPA host stripped → "Merchant"
        val merchant = TransactionExtractor.extractMerchant(sms)
        assertTrue("Expected non-empty merchant from VPA: $merchant", merchant.isNotBlank())
        assertAccount("9012", sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ICICI messages
    // ─────────────────────────────────────────────────────────────────────────

    private val ICICI_SWIGGY =
        "ICICI Bank Acct XX3456 debited for Rs 340.00. Info: UPI/Swiggy/ORDER123. Avl Bal:Rs 8,200.50 on 10-Jun-26"

    @Test fun icici_isTransactional() = assertIsTransactional(ICICI_SWIGGY)

    @Test fun icici_amount() = assertAmount("340.00", ICICI_SWIGGY)

    @Test fun icici_account() = assertAccount("3456", ICICI_SWIGGY)

    @Test fun icici_date() = assertDate("10-Jun-26", ICICI_SWIGGY)

    @Test fun icici_type() =
        assertEquals(SmsTransactionType.debit, TransactionExtractor.extractTransactionType(ICICI_SWIGGY))

    @Test fun icici_upi_transfer() {
        val sms = "ICICI Bank Acct XX7890 debited for Rs 1200.00. Info: UPI/john@okaxis/Transfer. on 09-Jun-26"
        assertAmount("1200.00", sms)
        assertAccount("7890", sms)
        assertIsTransactional(sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Axis Bank messages
    // ─────────────────────────────────────────────────────────────────────────

    private val AXIS_PHONEPE =
        "Rs.799.00 debited from Axis Bank A/c XX2345 to PhonePe on 10/06/26. UPI Ref No. 202606101234567890. Call 18004195959 for dispute."

    @Test fun axis_isTransactional() = assertIsTransactional(AXIS_PHONEPE)

    @Test fun axis_amount() = assertAmount("799.00", AXIS_PHONEPE)

    @Test fun axis_account() = assertAccount("2345", AXIS_PHONEPE)

    @Test fun axis_merchant() = assertMerchant("Phonepe", AXIS_PHONEPE)

    @Test fun axis_reference() {
        val ref = TransactionExtractor.extractReference(AXIS_PHONEPE)
        assertNotNull("Expected reference", ref)
        assertTrue("Reference should be ≥12 digits", ref!!.length >= 12)
    }

    @Test fun axis_date() = assertDate("10/06/26", AXIS_PHONEPE)

    @Test fun axis_grocery() {
        val sms = "Rs.1,650.00 debited from Axis Bank A/c XX6789 at BigBasket on 09-Jun-26. UPI Ref No. 202606091234567891."
        assertAmount("1650.00", sms)
        assertMerchant("Bigbasket", sms)
        assertAccount("6789", sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Generic UPI / GPay / PhonePe messages
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun upi_gpay_paid_to() {
        val sms = "You have paid Rs.150.00 to Sharma Store via Google Pay. UPI Ref: 303101010101. -HDFC Bank"
        assertIsTransactional(sms)
        assertAmount("150.00", sms)
        assertMerchant("Sharma Store", sms)
        assertReference("303101010101", sms)
    }

    @Test fun upi_inr_prefix() {
        val sms = "INR 2,500.00 debited from A/C X8888. Paid to amazon@okaxis on 01-Jun-26. Ref 404020202020"
        assertIsTransactional(sms)
        assertAmount("2500.00", sms)
        assertAccount("8888", sms)
        val merchant = TransactionExtractor.extractMerchant(sms)
        assertTrue("Expected 'Amazon' in merchant, got: $merchant",
            merchant.lowercase().contains("amazon"))
    }

    @Test fun upi_multi_word_merchant() {
        val sms = "₹89.00 debited. Paid to Big Bazaar via UPI on 10-Jun-26. Ref 505050505050. ICICI Bank"
        assertIsTransactional(sms)
        assertAmount("89.00", sms)
        val merchant = TransactionExtractor.extractMerchant(sms)
        assertTrue("Expected multi-word merchant, got: $merchant", merchant.isNotBlank())
    }

    @Test fun upi_vpa_handle_stripped() {
        val sms = "₹500 debited. Sent to flipkart@ybl via UPI. Ref 606060606060. HDFC Bank"
        assertIsTransactional(sms)
        assertAmount("500", sms)
        val merchant = TransactionExtractor.extractMerchant(sms)
        // Bank suffix (@ybl) should be stripped, leaving "Flipkart"
        assertTrue("Expected 'flipkart' in merchant, got: $merchant",
            merchant.lowercase().contains("flipkart"))
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Confidence scoring
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun confidence_full_score() {
        // Has amount(30) + merchant(30) + debit(20) + account(10) + reference(10) = 100
        val c = confidence(SBI_VIKRAM)
        assertTrue("Expected confidence ≥ 90 for fully-parsed SBI SMS, got $c", c >= 90)
    }

    @Test fun confidence_amount_only() {
        // Only amount can be extracted — no merchant, no account, no ref
        val sms = "₹100.00 debited from your account."
        val c = confidence(sms)
        assertEquals("Amount-only should score exactly 50 (amount+debit)", 50, c)
    }

    @Test fun confidence_below_threshold_triggers_gemini() {
        val sms = "Amount 75 debited"
        val c = confidence(sms)
        assertTrue("Low-info SMS should score <70 (needs Gemini), got $c", c < 70)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Filter — messages that should be rejected
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun filter_otp() {
        val sms = "Your OTP for HDFC Bank is 482910. Valid for 10 minutes. Do not share with anyone."
        assertTrue("OTP should be detected", TransactionExtractor.isOtp(sms))
    }

    @Test fun filter_otp_format2() {
        val sms = "482910 is your One Time Password for login. Do not share."
        assertTrue("OTP (do not share) should be detected", TransactionExtractor.isOtp(sms))
    }

    @Test fun filter_promotional() {
        val sms = "Congratulations! You've won a special cashback offer. Click here to redeem now. Hurry, limited offer!"
        assertTrue("Promo should be detected", TransactionExtractor.isPromotional(sms))
        assertNotTransactional(sms)
    }

    @Test fun filter_credit_refund() {
        val sms = "₹250.00 refunded to your HDFC Bank A/C **1234. UPI Ref 707070707070."
        assertTrue("Refund should be detected as credit", TransactionExtractor.isCredit(sms))
    }

    @Test fun filter_credit_cashback() {
        val sms = "Cashback received: ₹50 credited to your Axis Bank A/c XX2345."
        assertTrue("Cashback should be detected as credit", TransactionExtractor.isCredit(sms))
    }

    @Test fun filter_non_financial() {
        val sms = "Hi there! Your package from Flipkart has been shipped. Track at fl.krt/abc123"
        assertNotTransactional(sms)
    }

    @Test fun filter_personal_message() {
        val sms = "Hey, are you coming to the party tonight? Let me know!"
        assertNotTransactional(sms)
    }

    @Test fun filter_failed_transaction() {
        val sms = "Transaction failed. ₹500 not debited from A/C XX1234. Please retry."
        assertTrue("Failed transaction should be detected", TransactionExtractor.isFailedTransaction(sms))
    }

    @Test fun filter_declined_transaction() {
        val sms = "Your payment of ₹1,200 was declined. Please check your account balance."
        assertTrue("Declined transaction should be detected", TransactionExtractor.isFailedTransaction(sms))
    }

    @Test fun filter_reversed_transaction() {
        val sms = "₹800 debited from A/C XX5678 has been reversed. Refno 999888777666"
        assertTrue("Reversal should be detected", TransactionExtractor.isFailedTransaction(sms))
    }

    @Test fun filter_balance_before_amount() {
        // Balance appears first — debit-contextual patterns should still pick the right amount
        val sms = "Avl Bal: ₹8,200.00. Rs.500 debited from HDFC A/C XX1234 via UPI on 10-Jun-26."
        assertAmount("500", sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Edge cases
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun edge_rupee_symbol_with_commas() {
        val sms = "₹1,23,456.78 debited from A/C XX1111 for Jio Bill. Ref 808080808080"
        assertAmount("123456.78", sms)
    }

    @Test fun edge_amount_zero_rejected() {
        val amount = TransactionExtractor.extractAmount("₹0.00 debited")
        // Parser finds 0.00 — it's the engine that rejects zero amounts
        assertNotNull(amount)
        assertTrue(amount!! <= BigDecimal.ZERO)
    }

    @Test fun edge_missing_amount_returns_null() {
        val sms = "Your account was debited. Please check your passbook."
        val amount = TransactionExtractor.extractAmount(sms)
        assertNull("No amount should be extracted from vague SMS", amount)
    }

    @Test fun edge_sbi_no_merchant_still_transactional() {
        val sms = "Dear UPI user A/C X9999 debited by 999.00 on date 10Jun26 If not u? call-1800111109 -SBI"
        assertIsTransactional(sms)
        assertAmount("999.00", sms)
        assertAccount("9999", sms)
    }

    @Test fun edge_kotak_inr_format() {
        val sms = "INR 3500 debited from Kotak A/c XX4321 for Netflix subscription on 10-Jun-26. UPI Ref 909090909090."
        assertIsTransactional(sms)
        assertAmount("3500", sms)
        assertAccount("4321", sms)
        val merchant = TransactionExtractor.extractMerchant(sms)
        assertTrue("Expected 'Netflix' in merchant, got: $merchant",
            merchant.lowercase().contains("netflix"))
    }

    @Test fun edge_multi_part_sms_concatenated() {
        // Simulates two SmsMessage parts joined by SMSReceiver
        val part1 = "₹5,000.00 debited from HDFC Bank A/C **7777 "
        val part2 = "via UPI to seller@oksbi on 10-Jun-26. UPI Ref 101010101010."
        val full = part1 + part2
        assertIsTransactional(full)
        assertAmount("5000.00", full)
        assertAccount("7777", full)
        assertReference("101010101010", full)
    }
}
