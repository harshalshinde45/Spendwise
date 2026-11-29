package com.spendwise.companion.sms

import com.spendwise.companion.data.model.ParsedTransaction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object TransactionParser {

    private val AMOUNT_REGEX = Regex("(?i)(?:inr|rs\\.?|₹)\\s*([\\d,]+(?:\\.\\d{1,2})?)")
    private val REF_REGEX = Regex("(?i)(?:upi\\s*ref(?:erence)?(?:\\s*no)?|ref\\s*(?:no|num)?|utr|txn\\s*(?:id|no)?)[:\\s]*([A-Za-z0-9]{6,25})")

    private val MERCHANT_TO_PATTERNS = listOf(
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

    /**
     * Parses an incoming SMS message into a structured ParsedTransaction.
     * Returns null if mandatory details (such as amount) cannot be reliably resolved.
     */
    fun parse(
        sender: String,
        body: String,
        smsReceivedTimestampMs: Long = System.currentTimeMillis()
    ): ParsedTransaction? {
        // 1. Two-stage gatekeeper filter
        if (!SmsFilter.passesTwoStageFilter(sender, body)) {
            return null
        }

        // 2. Extract Amount
        val amountMatch = AMOUNT_REGEX.find(body) ?: return null
        val amountStr = amountMatch.groupValues[1].replace(",", "")
        val amountDouble = amountStr.toDoubleOrNull() ?: return null
        val amountPaise = (amountDouble * 100).toLong()
        if (amountPaise <= 0) return null

        val lowerBody = body.lowercase()

        // 3. Determine Transaction Type
        val type = when {
            lowerBody.contains("refunded") || lowerBody.contains("refund") -> "refund"
            lowerBody.contains("withdrawn") || lowerBody.contains("atm") -> "cash_withdrawal"
            lowerBody.contains("credited") || lowerBody.contains("received") -> "income"
            else -> "expense"
        }

        // 4. Determine Payment Method
        val paymentMethod = when {
            lowerBody.contains("upi") || lowerBody.contains("vpa") -> "UPI"
            lowerBody.contains("debit card") || lowerBody.contains("dc") -> "DEBIT_CARD"
            lowerBody.contains("credit card") || lowerBody.contains("cc") -> "CREDIT_CARD"
            lowerBody.contains("atm") || lowerBody.contains("cash wdl") -> "ATM"
            lowerBody.contains("netbanking") || lowerBody.contains("neft") || lowerBody.contains("imps") -> "NET_BANKING"
            else -> "OTHER"
        }

        // 5. Extract Reference / UTR Number
        val refMatch = REF_REGEX.find(body)
        val transactionReference = refMatch?.groupValues?.get(1)?.trim()

        // 6. Extract Merchant or Recipient
        var merchant = ""
        for (pattern in MERCHANT_TO_PATTERNS) {
            val match = pattern.find(body)
            if (match != null) {
                val candidate = match.groupValues[1].trim()
                if (isValidMerchantCandidate(candidate)) {
                    merchant = candidate
                    break
                }
            }
        }
        if (merchant.isBlank()) {
            merchant = extractFallbackMerchant(sender, paymentMethod, type)
        }

        // 7. Extract Date from SMS body (fallback to received timestamp if absent)
        val dateString = extractDateFromBody(body) ?: formatDateString(smsReceivedTimestampMs)
        val isoTimestamp = formatIsoTimestamp(smsReceivedTimestampMs)

        // 8. Initial Category Suggestion & Bank/Provider Identification
        val category = guessCategory(merchant)
        val bank = resolveBankName(sender, body)

        // 9. Generate Deterministic Fingerprint
        val fingerprint = FingerprintGenerator.generate(
            amountPaise = amountPaise,
            type = type,
            merchant = merchant,
            paymentMethod = paymentMethod,
            date = dateString,
            rawSender = sender
        )

        return ParsedTransaction(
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
            date = dateString,
            timestamp = isoTimestamp
        )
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
            combined.contains("YESB") || combined.contains("YES BANK") -> "Yes Bank"
            combined.contains("UNION") -> "Union Bank"
            combined.contains("IDFC") -> "IDFC First Bank"
            combined.contains("CANARA") || combined.contains("CANBNK") -> "Canara Bank"
            combined.contains("FEDBNK") || combined.contains("FEDERAL") -> "Federal Bank"
            combined.contains("PAYTM") -> "Paytm"
            combined.contains("GPAY") -> "Google Pay"
            combined.contains("PHONEPE") -> "PhonePe"
            combined.contains("CRED") -> "CRED"
            combined.contains("AMZNPY") -> "Amazon Pay"
            combined.contains("BHIM") -> "BHIM UPI"
            else -> sender.trim().uppercase().replace(Regex("^[A-Z]{2}-"), "").ifBlank { "Bank" }
        }
    }

    private fun isValidMerchantCandidate(name: String): Boolean {
        val lower = name.lowercase()
        val invalidTokens = listOf("your a/c", "acct", "balance", "bank", "rs", "inr", "upi ref")
        if (invalidTokens.any { lower.contains(it) }) return false
        return name.length in 2..40
    }

    private fun extractFallbackMerchant(sender: String, paymentMethod: String, type: String): String {
        return when {
            type == "cash_withdrawal" -> "ATM Cash Withdrawal"
            type == "refund" -> "Merchant Refund"
            paymentMethod == "UPI" -> "UPI Payment"
            else -> sender.replace(Regex("^[A-Z]{2}-"), "").ifBlank { "Bank Transfer" }
        }
    }

    private fun guessCategory(merchant: String): String {
        val lower = merchant.lowercase()
        return when {
            lower.contains("swiggy") || lower.contains("zomato") || lower.contains("mcdonald") ||
                    lower.contains("kfc") || lower.contains("starbucks") || lower.contains("restaurant") ||
                    lower.contains("cafe") || lower.contains("blinkit") || lower.contains("zepto") ||
                    lower.contains("instamart") -> "Food"

            lower.contains("uber") || lower.contains("ola") || lower.contains("rapido") ||
                    lower.contains("irctc") || lower.contains("metro") || lower.contains("petrol") ||
                    lower.contains("fuel") || lower.contains("hpcl") || lower.contains("bpcl") ||
                    lower.contains("indianoil") -> "Transport"

            lower.contains("amazon") || lower.contains("flipkart") || lower.contains("myntra") ||
                    lower.contains("ajio") || lower.contains("nykaa") || lower.contains("tata cliq") ||
                    lower.contains("retail") || lower.contains("mart") -> "Shopping"

            lower.contains("netflix") || lower.contains("spotify") || lower.contains("prime") ||
                    lower.contains("hotstar") || lower.contains("bookmyshow") || lower.contains("cinema") ||
                    lower.contains("pvr") || lower.contains("inox") -> "Entertainment"

            lower.contains("electricity") || lower.contains("bescom") || lower.contains("airtel") ||
                    lower.contains("jio") || lower.contains("vodafone") || lower.contains("broadband") ||
                    lower.contains("gas") || lower.contains("water") || lower.contains("bill") -> "Rent & Bills"

            lower.contains("pharmacy") || lower.contains("hospital") || lower.contains("apollo") ||
                    lower.contains("1mg") || lower.contains("medplus") || lower.contains("doctor") ||
                    lower.contains("clinic") -> "Health"

            lower.contains("coursera") || lower.contains("udemy") || lower.contains("school") ||
                    lower.contains("college") || lower.contains("university") || lower.contains("books") -> "Education"

            else -> "Other"
        }
    }

    private fun extractDateFromBody(body: String): String? {
        for ((regex, pattern) in DATE_PATTERNS) {
            val match = regex.find(body) ?: continue
            val rawDate = match.value.replace('/', '-')
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                }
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

    private fun formatIsoTimestamp(timeMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(timeMs))
    }
}
