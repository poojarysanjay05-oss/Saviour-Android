package com.expensetracker.saviour.data.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Adversarial stress tests for [TransactionExtractor].
 *
 * These complement [SmsParserTest] with boundary conditions, tricky formats,
 * and real-world SMS patterns that are more likely to surface regression bugs.
 *
 * Categories:
 *   A — Amount disambiguation (balance vs. transaction)
 *   B — Merchant adversarial patterns
 *   C — Filter false-positive / false-negative defence
 *   D — Multi-bank formats not in the basic suite
 *   E — Account-number pattern variants
 *   F — Reference-number pattern variants
 *   G — Date-pattern variants
 *   H — SMS format quirks (newlines, whitespace, truncation)
 *   I — Confidence scoring exact values
 */
class SmsParserStressTest {

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers (mirror of SmsParserTest)
    // ─────────────────────────────────────────────────────────────────────────

    private fun assertAmount(expected: String, sms: String) {
        val amount = TransactionExtractor.extractAmount(sms)
        assertNotNull("Expected amount '$expected' in: $sms", amount)
        assertEquals(BigDecimal(expected), amount)
    }

    private fun assertMerchant(expected: String, sms: String) {
        val m = TransactionExtractor.extractMerchant(sms)
        assertEquals("merchant mismatch for: $sms", expected.lowercase(), m.lowercase())
    }

    private fun assertMerchantContains(substring: String, sms: String) {
        val m = TransactionExtractor.extractMerchant(sms)
        assertTrue("Expected '$substring' in merchant, got: '$m' for: $sms",
            m.lowercase().contains(substring.lowercase()))
    }

    private fun assertAccount(expected: String, sms: String) {
        val a = TransactionExtractor.extractAccount(sms)
        assertEquals("account mismatch for: $sms", expected, a)
    }

    private fun assertReference(expected: String, sms: String) {
        val r = TransactionExtractor.extractReference(sms)
        assertEquals("reference mismatch for: $sms", expected, r)
    }

    private fun assertDate(expected: String, sms: String) {
        val d = TransactionExtractor.extractDate(sms)
        assertEquals("date mismatch for: $sms", expected, d)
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
    // A — Amount disambiguation
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun A1_amount_avl_lmt_after_transaction_ignored() {
        // "Avl Lmt" (available credit limit) must not override the real amount
        val sms = "₹2,000.00 debited from HDFC A/C **3456 at Myntra on 10-Jun-26. Avl Lmt:₹48,000. UPI Ref 111222333444."
        assertAmount("2000.00", sms)
    }

    @Test fun A2_amount_avl_bal_before_transaction_ignored() {
        // Balance listed before the debit — debit-contextual pattern wins
        val sms = "Rs.12,500.00 is your A/C XX1234 balance. Rs.500.00 debited for payment. -SBI"
        assertAmount("500.00", sms)
    }

    @Test fun A3_amount_no_decimal() {
        val sms = "₹1000 debited from HDFC A/C **9999 via UPI on 10-Jun-26. Ref 202606101234."
        assertAmount("1000", sms)
    }

    @Test fun A4_amount_one_decimal_place() {
        val sms = "INR 750.5 debited from A/C XX5555 for electricity bill. Ref 808080808080."
        assertAmount("750.5", sms)
    }

    @Test fun A5_amount_lakh_format() {
        val sms = "₹1,00,000.00 debited from A/C XX1111 via NEFT on 10-Jun-26. Ref 909090909090."
        assertAmount("100000.00", sms)
    }

    @Test fun A6_amount_minimum_one_rupee() {
        val sms = "₹1.00 debited from A/C XX2222 via UPI on 10-Jun-26. Ref 111111111111."
        assertAmount("1.00", sms)
    }

    @Test fun A7_amount_inr_prefix_with_space() {
        val sms = "INR 3,500.00 debited from Axis Bank A/c XX7777 to BigBasket on 10-Jun-26. UPI Ref 121212121212."
        assertAmount("3500.00", sms)
    }

    @Test fun A8_amount_rs_no_dot() {
        // "Rs 500" — dot after Rs is optional
        val sms = "Rs 500 debited from A/C XX8888 via UPI. Ref 131313131313. ICICI Bank."
        assertAmount("500", sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // B — Merchant adversarial patterns
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun B1_merchant_apostrophe_in_name() {
        // McDonald's has an apostrophe — W token includes \'
        val sms = "₹450.00 debited from A/C **3456 at McDonald's on 10-Jun-26. UPI Ref 222222222222."
        assertMerchantContains("mcdonald", sms)
    }

    @Test fun B2_merchant_ampersand_in_name() {
        // H&M — W token includes &
        val sms = "₹1,200.00 debited from A/C **7890 at H&M on 10-Jun-26. UPI Ref 333333333333."
        val m = TransactionExtractor.extractMerchant(sms)
        assertTrue("Expected non-blank merchant for H&M SMS, got: '$m'", m.isNotBlank())
    }

    @Test fun B3_merchant_vpa_bank_suffix_stripped() {
        // swiggy@okhdfcbank → "Swiggy" (not "Okhdfcbank" or "Swiggy@okhdfcbank")
        val sms = "₹350.00 debited from A/C **1234 via UPI to swiggy@okhdfcbank on 10-Jun-26. Ref 444444444444."
        assertMerchantContains("swiggy", sms)
        val m = TransactionExtractor.extractMerchant(sms)
        assertTrue("Bank suffix should be stripped, got: '$m'", !m.lowercase().contains("hdfc"))
    }

    @Test fun B4_merchant_bank_name_in_sender_not_extracted() {
        // "from HDFC Bank" should not make HDFC the merchant when a real payee is present
        val sms = "₹999.00 debited from HDFC Bank A/C **5678 at Swiggy on 10-Jun-26. Ref 555555555555."
        assertMerchant("Swiggy", sms)
    }

    @Test fun B5_merchant_explicit_label() {
        // "Merchant: NAME" format used by some processors
        val sms = "₹3,500.00 charged. Merchant: Cleartrip. A/C XX9012. Txn ID AB12345678. 10-Jun-26"
        assertMerchantContains("cleartrip", sms)
    }

    @Test fun B6_merchant_via_platform_to_payee() {
        // "via Google Pay to Sharma Store" — multi-word payee after platform
        val sms = "₹200.00 debited from A/C XX1234. Paid via Google Pay to Sharma Store on 10-Jun-26. Ref 666666666666."
        assertMerchantContains("sharma", sms)
    }

    @Test fun B7_merchant_jio_subscription() {
        // "for Jio recharge" — subscription/recharge keyword captures payee
        val sms = "₹239.00 debited from A/C **9876 for Jio recharge on 01-Jun-26. UPI Ref 777777777777. ICICI Bank."
        assertMerchantContains("jio", sms)
    }

    @Test fun B8_merchant_hotstar_vpa() {
        // VPA with Paytm domain — strip domain, keep merchant
        val sms = "Kotak Bank: INR 1,299.00 debited from A/c XX4321 via UPI to hotstar@paytm on 10-Jun-26. UPI Ref 888888888888."
        assertMerchantContains("hotstar", sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // C — Filter adversarial
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun C1_filter_otp_containing_amount() {
        // OTP SMS that mentions a transaction amount must still be blocked
        val sms = "Your OTP for transaction of ₹5,000 at HDFC Bank is 382910. Valid 10 min. Do not share."
        assertTrue("OTP with amount must be filtered", TransactionExtractor.isOtp(sms))
    }

    @Test fun C2_filter_promo_with_currency() {
        // Promo SMS with ₹ in it — needs ≥2 promo keywords
        val sms = "Save ₹500! Click here to redeem this exclusive offer. Hurry, limited time!"
        assertTrue("Promo with ₹ must be filtered", TransactionExtractor.isPromotional(sms))
    }

    @Test fun C3_filter_balance_enquiry() {
        // Pure balance enquiry — no debit/UPI signal
        val sms = "Your SBI account balance is ₹8,200.50 as on 01-Jun-26. -SBI"
        assertNotTransactional(sms)
    }

    @Test fun C4_filter_low_balance_alert() {
        val sms = "Alert: Your HDFC A/C **1234 balance is below ₹1,000. Current balance: ₹750. Please add funds."
        assertNotTransactional(sms)
    }

    @Test fun C5_filter_credit_card_bill_due() {
        // Statement alert — amount mentioned but no debit/UPI signal
        val sms = "Your HDFC Credit Card bill of ₹8,432.00 is due by 20-Jun-26. Pay now to avoid late fees."
        assertNotTransactional(sms)
    }

    @Test fun C6_filter_salary_credit() {
        val sms = "₹45,000.00 credited to your SBI A/C XX3456 on 01-Jun-26. Ref SAL0001234567."
        assertTrue("Salary credit must be detected as credit", TransactionExtractor.isCredit(sms))
    }

    @Test fun C7_filter_atm_withdrawal_is_transactional() {
        // "withdrawn" added to DEBIT_SIGNALS — ATM debits must not be silently dropped
        val sms = "₹5,000.00 withdrawn from ATM. HDFC Bank A/C **7890. Avl Bal ₹3,200.50. 10-Jun-26."
        assertIsTransactional(sms)
        assertAmount("5000.00", sms)
    }

    @Test fun C8_filter_ecs_auto_debit_is_transactional() {
        val sms = "ECS debit of ₹2,100.00 from SBI A/C XX5678 for HDFC Life Insurance on 01-Jun-26. Ref 121212121212."
        assertIsTransactional(sms)
        assertAmount("2100.00", sms)
    }

    @Test fun C9_filter_cancelled_transaction() {
        val sms = "Your UPI payment of ₹1,500 has been cancelled. No amount debited from A/C XX1234."
        assertTrue("Cancelled transaction must be filtered", TransactionExtractor.isFailedTransaction(sms))
    }

    @Test fun C10_filter_timed_out_transaction() {
        val sms = "Your transaction of ₹800 timed out. Amount not debited from A/C XX5678. Please retry."
        assertTrue("Timed out transaction must be filtered", TransactionExtractor.isFailedTransaction(sms))
    }

    @Test fun C11_filter_unsuccessful_payment() {
        val sms = "Payment of ₹3,200 was unsuccessful. Please try again. ICICI Bank."
        assertTrue("Unsuccessful payment must be filtered", TransactionExtractor.isFailedTransaction(sms))
    }

    // ─────────────────────────────────────────────────────────────────────────
    // D — Bank formats not in the basic suite
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun D1_kotak_inr_upi() {
        val sms = "Kotak Bank: INR 1,299.00 debited from A/c XX4321 via UPI on 10-Jun-26. UPI Ref 131313131313."
        assertIsTransactional(sms)
        assertAmount("1299.00", sms)
        assertAccount("4321", sms)
    }

    @Test fun D2_yes_bank_format() {
        val sms = "YES BANK: A/c XX7654 debited Rs.3,200.00 on 10-Jun-26 for UPI transfer to retailer@oksbi. Ref 141414141414."
        assertIsTransactional(sms)
        assertAmount("3200.00", sms)
        assertAccount("7654", sms)
    }

    @Test fun D3_pnb_neft_format() {
        val sms = "Rs.15,000.00 transferred via NEFT from PNB A/C XX8888. Date 10-Jun-26."
        assertIsTransactional(sms)
        assertAmount("15000.00", sms)
        assertAccount("8888", sms)
    }

    @Test fun D4_paytm_bank_upi() {
        val sms = "Paytm Bank: ₹500.00 paid to grocery@paytm on 10-Jun-26. UPI Ref 151515151515. A/C XX2468."
        assertIsTransactional(sms)
        assertAmount("500.00", sms)
        assertAccount("2468", sms)
    }

    @Test fun D5_credit_card_charged_at_merchant() {
        // "charged ₹N for MERCHANT on DATE" — credit card format
        val sms = "Your Axis Bank Credit Card XX3579 has been charged ₹4,999.00 for Amazon on 10-Jun-26. Ref 161616161616."
        assertIsTransactional(sms)
        assertAmount("4999.00", sms)
        assertMerchantContains("amazon", sms)
        assertAccount("3579", sms)
    }

    @Test fun D6_indusind_imps_format() {
        val sms = "IndusInd Bank: Rs.8,000.00 debited from A/C XX5432 via IMPS. Ref 171717171717. 10-Jun-26."
        assertIsTransactional(sms)
        assertAmount("8000.00", sms)
        assertAccount("5432", sms)
        assertReference("171717171717", sms)
    }

    @Test fun D7_bob_format() {
        val sms = "BOB Alert: A/C XX6789 Debited INR 2,750.00 on 10-Jun-26 via UPI. UTR 181818181818."
        assertIsTransactional(sms)
        assertAmount("2750.00", sms)
        assertAccount("6789", sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // E — Account-number pattern variants
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun E1_account_double_star_masking() {
        val sms = "₹500 debited from A/C **1234 via UPI on 10-Jun-26. Ref 191919191919."
        assertAccount("1234", sms)
    }

    @Test fun E2_account_six_digits() {
        val sms = "₹500 debited from A/C XX123456 via UPI on 10-Jun-26. Ref 202020202020."
        assertAccount("123456", sms)
    }

    @Test fun E3_account_card_ending_keyword() {
        // "card ending NNNN" — added "(?:ending\s+)?" to the card pattern
        val sms = "Your HDFC card ending 5678 was charged ₹1,200.00 at MakeMyTrip on 10-Jun-26. Ref 212121212121."
        assertAccount("5678", sms)
    }

    @Test fun E4_account_ac_dot_format() {
        // "A.C 4065" — some banks use dot instead of slash
        val sms = "Dear UPI user A.C 4065 debited by 100.00 on date 10Jun26 trf to TEST Refno 222222222222 -SBI"
        assertAccount("4065", sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // F — Reference-number pattern variants
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun F1_reference_rrn_format() {
        val sms = "₹750 debited from A/C XX3456. RRN: 220220220220. Merchant: Blinkit. HDFC Bank"
        assertReference("220220220220", sms)
    }

    @Test fun F2_reference_txn_id_alphanumeric() {
        val sms = "₹1,500 debited. Txn ID: TXN2026AB1234. A/C XX7890. 10-Jun-26."
        val ref = TransactionExtractor.extractReference(sms)
        assertNotNull("Expected alphanumeric txn ID to be extracted", ref)
        assertTrue("txn ref length should be ≥ 8, got: $ref", ref!!.length >= 8)
    }

    @Test fun F3_reference_upi_ref_no_with_colon() {
        val sms = "₹300 debited from A/C **5555. UPI Ref No.: 232323232323. HDFC Bank."
        assertReference("232323232323", sms)
    }

    @Test fun F4_reference_refno_sbi_compact() {
        val sms = "Dear UPI user A/C X1234 debited by 200.00 on date 10Jun26 trf to VENDOR Refno 242424242424 -SBI"
        assertReference("242424242424", sms)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // G — Date-pattern variants
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun G1_date_compact_no_separator() {
        val sms = "Dear UPI user A/C X1234 debited by 100.00 on date 15Jun26 trf to Test -SBI"
        assertDate("15Jun26", sms)
    }

    @Test fun G2_date_slash_separator() {
        val sms = "₹200 debited from A/C XX5678. UPI Ref 252525252525. Date: 15/06/2026."
        assertDate("15/06/2026", sms)
    }

    @Test fun G3_date_spaced_month_name() {
        val sms = "₹300 debited from A/C XX9012 via UPI. Transaction on 15 Jun 2026. UPI Ref 262626262626."
        assertDate("15 Jun 2026", sms)
    }

    @Test fun G4_date_missing_returns_null() {
        val sms = "₹400 debited from A/C XX3456 via UPI. Ref 272727272727. ICICI Bank."
        assertNull("No date should be extracted", TransactionExtractor.extractDate(sms))
    }

    // ─────────────────────────────────────────────────────────────────────────
    // H — SMS format quirks
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun H1_sms_with_newlines() {
        val sms = "₹2,000.00 debited from\nHDFC A/C **4567\nvia UPI to Swiggy on 10-Jun-26.\nUPI Ref 282828282828."
        assertIsTransactional(sms)
        assertAmount("2000.00", sms)
        assertMerchantContains("swiggy", sms)
    }

    @Test fun H2_sms_truncated_mid_sentence() {
        // SMS was cut off before reference/date — must still extract what's there
        val sms = "₹500 debited from HDFC A/C **1234 at Zomato on 10-Jun-26. UPI Ref..."
        assertIsTransactional(sms)
        assertAmount("500", sms)
        assertMerchant("Zomato", sms)
    }

    @Test fun H3_sms_extra_whitespace() {
        val sms = "₹300.00   debited  from  A/C  XX5678  via  UPI.  Ref  292929292929."
        assertIsTransactional(sms)
        assertAmount("300.00", sms)
    }

    @Test fun H4_sms_multi_part_concatenated() {
        // SMSReceiver joins multi-part messages with a space
        val part1 = "₹5,000.00 debited from HDFC Bank A/C **7777 "
        val part2 = "via UPI to seller@oksbi on 10-Jun-26. UPI Ref 303030303030."
        val full = part1 + part2
        assertIsTransactional(full)
        assertAmount("5000.00", full)
        assertAccount("7777", full)
        assertReference("303030303030", full)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // I — Confidence scoring exact values
    // ─────────────────────────────────────────────────────────────────────────

    @Test fun I1_confidence_exact_100() {
        // amount(30) + merchant(30) + debit(20) + account(10) + reference(10) = 100
        val sms = "Dear UPI user A/C X4065 debited by 56.00 on date 01Jun26 trf to VIKRAM NANHELAL Refno 615250276067 -SBI"
        assertEquals("Full SBI SMS should score 100", 100, confidence(sms))
    }

    @Test fun I2_confidence_amount_debit_account_reference_no_merchant() {
        // No merchant → 30 + 20 + 10 + 10 = 70
        val sms = "₹500 debited from A/C XX1234. UPI Ref 282828282828."
        assertEquals("No-merchant SMS should score 70", 70, confidence(sms))
    }

    @Test fun I3_confidence_amount_and_debit_only() {
        // 30 + 20 = 50 — still above MIN_CONFIDENCE=30 so engine would surface it
        val sms = "₹100 debited from your account."
        assertEquals("Minimal SMS should score 50", 50, confidence(sms))
    }

    @Test fun I4_confidence_below_threshold_needs_gemini() {
        // Amount only (no debit word, no account, no ref) → <70
        val sms = "Amount ₹75 transferred."
        val c = confidence(sms)
        assertTrue("Low-info SMS should score <70 (Gemini threshold), got $c", c < 70)
    }
}
