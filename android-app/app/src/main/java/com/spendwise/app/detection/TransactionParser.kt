package com.spendwise.app.detection

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ExtractedTransaction(
    val amountPaise: Long,
    val type: String,
    val category: String,
    val merchant: String,
    val paymentMethod: String,
    val bank: String,
    val currency: String = "INR",
    val transactionReference: String?,
    val fingerprint: String,
    val rawSender: String,
    val date: String // YYYY-MM-DD
)

object TransactionParser {

    private val AMOUNT_REGEX = Regex("(?i)(?:inr|rs\\.?|₹)\\s*([\\d,]+(?:\\.\\d{1,2})?)")
    private val REF_REGEX = Regex("(?i)(?:upi\\s*ref(?:erence)?(?:\\s*no)?|ref\\s*(?:no|num)?|utr|txn\\s*(?:id|no)?)[:\\s]*([A-Za-z0-9]{6,25})")

    private val MERCHANT_PATTERNS = listOf(
        Regex("(?i)\\b(?:paid|transferred|sent)?\\s*to\\s+([A-Za-z0-9\\s&.\\-_@]{2,35}?)(?:\\s+on|\\s+ref|\\s+via|\\s+avl|\\s+upi|\\.|,|$|\\n)"),
        Regex("(?i)\\bat\\s+([A-Za-z0-9\\s&.\\-_]{2,35}?)(?:\\s+on|\\s+ref|\\s+via|\\s+avl|\\s+upi|\\.|,|$|\\n)"),
        Regex("(?i)\\binfo[\\s:*]+([A-Za-z0-9\\s&.\\-_]{2,35}?)(?:\\s+on|\\s+ref|\\.|,|$)"),
        Regex("(?i)\\bvpa\\s+([A-Za-z0-9.\\-_]+@[A-Za-z0-9]+)")
    )

    private val DATE_PATTERNS = listOf(
        Pair(Regex("\\b(\\d{4})-(\\d{2})-(\\d{2})\\b"), "yyyy-MM-dd"),
        Pair(Regex("(?i)\\b(\\d{2})-(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)-(\\d{4})\\b"), "dd-MMM-yyyy"),
        Pair(Regex("(?i)\\b(\\d{2})-(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)-(\\d{2})\\b"), "dd-MMM-yy"),
        Pair(Regex("\\b(\\d{2})[-/](\\d{2})[-/](\\d{4})\\b"), "dd-MM-yyyy"),
        Pair(Regex("\\b(\\d{2})[-/](\\d{2})[-/](\\d{2})\\b"), "dd-MM-yy")
    )

    fun parse(
        sender: String,
        body: String,
        receivedTimestampMs: Long = System.currentTimeMillis()
    ): ExtractedTransaction? {
        if (!SmsFilter.passesTwoStageFilter(sender, body)) return null
        return parseVerifiedBody(sender, body, receivedTimestampMs)
    }

    /**
     * Play-Protect-safe entry point for user-shared or user-pasted bank/UPI alerts.
     * Still strictly drops OTPs, promos, failed/pending, and security alerts on-device.
     */
    fun parseSharedOrPastedText(
        body: String,
        receivedTimestampMs: Long = System.currentTimeMillis()
    ): ExtractedTransaction? {
        if (!SmsFilter.isCompletedFinancialTransaction(body)) return null
        return parseVerifiedBody("USER-SHARE", body, receivedTimestampMs)
    }

    private fun parseVerifiedBody(
        sender: String,
        body: String,
        receivedTimestampMs: Long
    ): ExtractedTransaction? {

        val amountMatch = AMOUNT_REGEX.find(body) ?: return null
        val amountDouble = amountMatch.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val amountPaise = Math.round(amountDouble * 100.0)
        if (amountPaise <= 0L) return null

        val lowerBody = body.lowercase()
        val type = when {
            lowerBody.contains("refunded") || lowerBody.contains("refund") -> "refund"
            lowerBody.contains("withdrawn") || lowerBody.contains("atm") -> "cash_withdrawal"
            lowerBody.contains("credited") || lowerBody.contains("received") -> "income"
            else -> "expense"
        }

        val paymentMethod = when {
            lowerBody.contains("upi") || lowerBody.contains("vpa") -> "UPI"
            lowerBody.contains("debit card") || lowerBody.contains("dc") -> "DEBIT_CARD"
            lowerBody.contains("credit card") || lowerBody.contains("cc") -> "CREDIT_CARD"
            lowerBody.contains("atm") || lowerBody.contains("cash wdl") -> "ATM"
            lowerBody.contains("netbanking") || lowerBody.contains("neft") || lowerBody.contains("imps") -> "NET_BANKING"
            else -> "OTHER"
        }

        val transactionReference = REF_REGEX.find(body)?.groupValues?.get(1)?.trim()

        var merchant = ""
        for (pattern in MERCHANT_PATTERNS) {
            val candidate = pattern.find(body)?.groupValues?.get(1)?.trim().orEmpty()
            if (isValidMerchantCandidate(candidate)) {
                merchant = candidate
                break
            }
        }
        if (merchant.isBlank()) {
            merchant = when {
                type == "cash_withdrawal" -> "ATM Cash Withdrawal"
                type == "refund" -> "Merchant Refund"
                paymentMethod == "UPI" -> "UPI Payment"
                else -> sender.replace(Regex("^[A-Z]{2}-"), "").ifBlank { "Bank Transfer" }
            }
        }

        val dateString = extractDateFromBody(body) ?: formatDateString(receivedTimestampMs)
        val category = guessCategory(merchant)
        val bank = resolveBankName(sender, body)
        val fingerprint = FingerprintGenerator.generate(
            amountPaise = amountPaise,
            type = type,
            merchant = merchant,
            paymentMethod = paymentMethod,
            date = dateString,
            rawSender = sender
        )

        return ExtractedTransaction(
            amountPaise = amountPaise,
            type = type,
            category = category,
            merchant = merchant,
            paymentMethod = paymentMethod,
            bank = bank,
            currency = "INR",
            transactionReference = transactionReference,
            fingerprint = fingerprint,
            rawSender = sender.trim().uppercase(),
            date = dateString
        )
    }

    private fun isValidMerchantCandidate(name: String): Boolean {
        val lower = name.lowercase()
        val invalid = listOf("your a/c", "acct", "balance", "bank", "rs", "inr", "upi ref")
        if (invalid.any { lower.contains(it) }) return false
        return name.length in 2..40
    }

    private fun resolveBankName(sender: String, body: String): String {
        val combined = "${sender.uppercase()} ${body.uppercase()}"
        return when {
            combined.contains("HDFC") -> "HDFC Bank"
            combined.contains("ICICI") -> "ICICI Bank"
            combined.contains("SBI") -> "SBI"
            combined.contains("AXIS") -> "Axis Bank"
            combined.contains("KOTAK") -> "Kotak Bank"
            combined.contains("PNB") || combined.contains("PUNJAB") -> "PNB"
            combined.contains("INDUS") -> "IndusInd Bank"
            combined.contains("YESB") -> "Yes Bank"
            combined.contains("UNION") -> "Union Bank"
            combined.contains("IDFC") -> "IDFC First Bank"
            combined.contains("PAYTM") -> "Paytm"
            combined.contains("GPAY") -> "Google Pay"
            combined.contains("PHONEPE") -> "PhonePe"
            combined.contains("CRED") -> "CRED"
            combined.contains("BHIM") -> "BHIM UPI"
            else -> sender.trim().uppercase().replace(Regex("^[A-Z]{2}-"), "").ifBlank { "Bank" }
        }
    }

    private fun guessCategory(merchant: String): String {
        val lower = merchant.lowercase()
        return when {
            lower.contains("swiggy") || lower.contains("zomato") || lower.contains("mcdonald") ||
                lower.contains("kfc") || lower.contains("starbucks") || lower.contains("cafe") ||
                lower.contains("blinkit") || lower.contains("zepto") || lower.contains("instamart") -> "Food"

            lower.contains("uber") || lower.contains("ola") || lower.contains("rapido") ||
                lower.contains("irctc") || lower.contains("metro") || lower.contains("petrol") ||
                lower.contains("fuel") -> "Transport"

            lower.contains("amazon") || lower.contains("flipkart") || lower.contains("myntra") ||
                lower.contains("ajio") || lower.contains("nykaa") || lower.contains("mart") -> "Shopping"

            lower.contains("netflix") || lower.contains("spotify") || lower.contains("prime") ||
                lower.contains("hotstar") || lower.contains("bookmyshow") || lower.contains("pvr") -> "Entertainment"

            lower.contains("electricity") || lower.contains("airtel") || lower.contains("jio") ||
                lower.contains("broadband") || lower.contains("gas") || lower.contains("bill") -> "Rent & Bills"

            lower.contains("pharmacy") || lower.contains("hospital") || lower.contains("apollo") ||
                lower.contains("1mg") || lower.contains("medplus") -> "Health"

            lower.contains("udemy") || lower.contains("coursera") || lower.contains("college") ||
                lower.contains("books") -> "Education"

            else -> "Other"
        }
    }

    private fun extractDateFromBody(body: String): String? {
        for ((regex, pattern) in DATE_PATTERNS) {
            val match = regex.find(body) ?: continue
            val rawDate = match.value.replace('/', '-')
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = parser.parse(rawDate) ?: continue
                return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parsed)
            } catch (_: Exception) {
                continue
            }
        }
        return null
    }

    private fun formatDateString(timeMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return sdf.format(Date(timeMs))
    }
}
