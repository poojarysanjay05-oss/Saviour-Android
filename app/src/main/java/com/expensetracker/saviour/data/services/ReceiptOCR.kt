package com.expensetracker.saviour.data.services

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.parsers.MerchantMapping
import kotlinx.coroutines.suspendCancellableCoroutine
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ScannedExpenseData(
    val title: String = "",
    val amount: BigDecimal? = null,
    val date: Date? = null,
    val merchantName: String? = null,
    val category: Category? = null,
)

/**
 * ML Kit Text Recognition (latin) — replaces VisionKit on iOS.
 * Heuristics mirror ReceiptOCRProcessor in iOS code.
 */
object ReceiptOCR {

    suspend fun process(bitmap: Bitmap): ScannedExpenseData {
        val lines = recognizeLines(bitmap)
        return parse(lines)
    }

    private suspend fun recognizeLines(bitmap: Bitmap): List<String> =
        suspendCancellableCoroutine { cont ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val input = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(input)
                .addOnSuccessListener { result ->
                    val all = result.textBlocks.flatMap { it.lines }.map { it.text }
                    cont.resume(all)
                }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }

    private fun parse(lines: List<String>): ScannedExpenseData {
        if (lines.isEmpty()) return ScannedExpenseData(title = "Receipt")

        val amount = extractTotal(lines)
        val merchant = lines.firstOrNull { it.isNotBlank() && it.length > 2 }
        val date = lines.firstNotNullOfOrNull { extractDate(it) }
        val category = merchant?.let { MerchantMapping.inferCategory(it.lowercase()) }

        return ScannedExpenseData(
            title = merchant ?: "Receipt",
            amount = amount,
            date = date,
            merchantName = merchant,
            category = category,
        )
    }

    private fun extractTotal(lines: List<String>): BigDecimal? {
        val priority = listOf(
            "grand total", "amount paid", "net payable", "total amount",
            "bill amount", "balance due", "total due", "total"
        )
        val prioritized = lines.mapIndexedNotNull { i, line ->
            val lower = line.lowercase()
            if (priority.any { lower.contains(it) }) extractAmount(line)?.let { i to it } else null
        }
        prioritized.lastOrNull()?.let { return it.second }

        // Fallback: largest plausible number that isn't a date or GST id
        return lines.mapNotNull { l ->
            if (looksLikeDateOrTaxId(l)) null else extractAmount(l)
        }.maxOrNull()
    }

    private fun extractAmount(text: String): BigDecimal? {
        val cleaned = text
            .replace("₹", "").replace(",", "")
            .replace(Regex("(?i)rs\\.?"), "")
            .replace(Regex("(?i)inr"), "").trim()
        val m = Regex("\\d+(?:\\.\\d+)?").find(cleaned) ?: return null
        return runCatching { BigDecimal(m.value) }.getOrNull()
    }

    private fun looksLikeDateOrTaxId(text: String): Boolean {
        val lower = text.lowercase()
        if (lower.contains("gstin") || lower.contains("invoice") || lower.contains("bill no")) return true
        return Regex("\\b\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}\\b").containsMatchIn(text) ||
                Regex("\\b\\d{4}[/-]\\d{1,2}[/-]\\d{1,2}\\b").containsMatchIn(text)
    }

    private fun extractDate(text: String): Date? {
        val formats = listOf(
            "dd/MM/yyyy", "dd-MM-yyyy", "dd.MM.yyyy",
            "MM/dd/yyyy", "yyyy-MM-dd", "dd MMM yyyy", "dd MMMM yyyy",
        )
        for (f in formats) {
            runCatching {
                val d = SimpleDateFormat(f, Locale.US).parse(text)
                if (d != null) return d
            }
        }
        return null
    }
}
