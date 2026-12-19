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
    val date: String, // YYYY-MM-DD
    val confidenceScore: Double = 0.85
)

object TransactionParser {

    private val AMOUNT_REGEX = Regex("(?i)(?:inr|rs\\.?|₹)\\s*([\\d,]+(?:\\.\\d{1,2})?)")
    private val REF_REGEX = Regex("(?i)(?:upi\\s*ref(?:erence)?(?:\\s*no)?|ref\\s*(?:no|num)?|utr|txn\\s*(?:id|no)?)[:\\s]*([A-Za-z0-9]{6,25})")

    private val MERCHANT_PATTERNS = listOf(
        Regex("(?i)\\b(?:paid|transferred|sent|payment)\\s+to\\s+([A-Za-z0-9\\s&.\\-_@*/]{2,40}?)(?:\\s+on|\\s+ref|\\s+via|\\s+avl|\\s+upi|\\s+from|\\s+using|\\.|,|$|\\n)"),
        Regex("(?i)\\bto\\s+([A-Za-z0-9\\s&.\\-_@*/]{2,40}?)(?:\\s+on|\\s+ref|\\s+via|\\s+avl|\\s+upi|\\s+from|\\s+using|\\.|,|$|\\n)"),
        Regex("(?i)\\bfrom\\s+([A-Za-z0-9\\s&.\\-_@*/]{2,40}?)(?:\\s+on|\\s+ref|\\s+via|\\s+avl|\\s+upi|\\.|,|$|\\n)"),
        Regex("(?i)\\bat\\s+([A-Za-z0-9\\s&.\\-_*/]{2,40}?)(?:\\s+on|\\s+ref|\\s+via|\\s+avl|\\s+upi|\\.|,|$|\\n)"),
        Regex("(?i)\\binfo[\\s:*]+([A-Za-z0-9\\s&.\\-_*/]{2,40}?)(?:\\s+on|\\s+ref|\\.|,|$)"),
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
     * Direct Indian UPI & Banking app packages that emit legitimate transaction alerts.
     */
    val FINANCIAL_APP_PACKAGES: Map<String, Pair<String, String>> = mapOf(
        // PackageName -> Pair(SenderCode, DefaultPaymentMethod)
        "com.google.android.apps.nbu.paisa.user" to ("VM-GPAY" to "UPI"),
        "com.phonepe.app" to ("VM-PHONEPE" to "UPI"),
        "net.one97.paytm" to ("VM-PAYTM" to "UPI"),
        "in.org.npci.upiapp" to ("VM-BHIM" to "UPI"),
        "com.dreamplug.androidapp" to ("VM-CRED" to "UPI"),
        "in.amazon.mShop.android.shopping" to ("VM-AMZNPY" to "UPI"),
        "com.naviapp" to ("VM-NAVI" to "UPI"),
        "money.super.payments" to ("VM-SUPERMONEY" to "UPI"),
        "money.jupiter" to ("VM-JUPITER" to "UPI"),
        "com.epifi.paisa" to ("VM-FI" to "UPI"),
        "indwin.c3.shareapp" to ("VM-SLICE" to "UPI"),
        "com.myairtelapp" to ("VM-AIRTEL" to "UPI"),
        "com.snapwork.hdfc" to ("VM-HDFCBK" to "OTHER"),
        "com.csam.icici.bank.imobile" to ("AX-ICICIB" to "OTHER"),
        "com.sbi.lotusintouch" to ("AD-SBIINB" to "OTHER"),
        "com.sbi.SBIFreedomPlus" to ("AD-SBIINB" to "OTHER"),
        "com.axis.mobile" to ("AX-AXISBK" to "OTHER"),
        "com.msf.kbank.mobile" to ("VM-KOTAKB" to "OTHER"),
        "com.idfcfirstbank.optimus" to ("VM-IDFCFB" to "OTHER"),
        "com.fss.indus" to ("VM-INDUSI" to "OTHER"),
        "com.bankofbaroda.mconnect" to ("VM-BOBTXN" to "OTHER"),
        "com.Version1" to ("VM-PNBSMS" to "OTHER"),
        "com.canarabank.mobility" to ("VM-CANBNK" to "OTHER")
    )

    /**
     * SMS / Messaging app packages. For these, SpendWise strictly enforces two-stage
     * bank-sender + transaction-body validation so personal conversations & OTPs are ignored.
     */
    val SMS_APP_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.oneplus.mms",
        "com.miui.mms",
        "com.truecaller",
        "com.microsoft.android.smsorganizer"
    )

    private val GENERIC_NOTIFICATION_TITLES = setOf(
        "google pay", "gpay", "phonepe", "paytm", "bhim", "cred", "amazon pay",
        "payment successful", "transaction alert", "upi payment", "money sent",
        "money received", "bank alert", "debit alert", "credit alert", "spendwise"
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
     * Entry point for live Android NotificationListenerService events.
     * Supports both direct UPI/Bank apps and bank SMS notifications arriving in Messages apps.
     */
    fun parseNotification(
        packageName: String,
        title: String,
        text: String,
        bigText: String = "",
        receivedTimestampMs: Long = System.currentTimeMillis()
    ): ExtractedTransaction? {
        val cleanTitle = title.trim()
        val effectiveBody = bigText.trim().ifBlank { text.trim() }
        if (cleanTitle.isBlank() && effectiveBody.isBlank()) return null

        // Case 1: Direct UPI or Banking application notification
        val financialApp = FINANCIAL_APP_PACKAGES[packageName]
        if (financialApp != null) {
            val (providerCode, defaultMethod) = financialApp
            val combined = listOf(cleanTitle, effectiveBody).filter { it.isNotBlank() }.joinToString(" ")
            if (!SmsFilter.isCompletedFinancialTransaction(combined)) return null

            val titleMerchantHint = if (
                cleanTitle.length in 2..40 &&
                !GENERIC_NOTIFICATION_TITLES.contains(cleanTitle.lowercase()) &&
                !AMOUNT_REGEX.containsMatchIn(cleanTitle) &&
                !cleanTitle.lowercase().contains("paid") &&
                !cleanTitle.lowercase().contains("sent") &&
                !cleanTitle.lowercase().contains("debited") &&
                !cleanTitle.lowercase().contains("credited") &&
                !cleanTitle.lowercase().contains("received")
            ) cleanTitle else null

            return parseVerifiedBody(
                sender = providerCode,
                body = combined,
                receivedTimestampMs = receivedTimestampMs,
                defaultPaymentMethod = defaultMethod,
                merchantHint = titleMerchantHint
            )
        }

        // Case 2: Bank SMS alert shown as a notification from Google Messages / Samsung Messages / etc.
        if (SMS_APP_PACKAGES.contains(packageName)) {
            if (!SmsFilter.passesTwoStageFilter(cleanTitle, effectiveBody)) return null
            return parseVerifiedBody(
                sender = cleanTitle,
                body = effectiveBody,
                receivedTimestampMs = receivedTimestampMs
            )
        }

        return null
    }

    /**
     * On-device entry point for user-shared or user-pasted bank/UPI alerts.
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
        receivedTimestampMs: Long,
        defaultPaymentMethod: String = "OTHER",
        merchantHint: String? = null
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
            else -> defaultPaymentMethod
        }

        val transactionReference = REF_REGEX.find(body)?.groupValues?.get(1)?.trim()

        var merchant = ""
        var usedGenericMerchantFallback = false
        for (pattern in MERCHANT_PATTERNS) {
            val candidate = pattern.find(body)?.groupValues?.get(1)?.trim().orEmpty()
            if (isValidMerchantCandidate(candidate)) {
                merchant = candidate
                break
            }
        }
        if (merchant.isBlank() && !merchantHint.isNullOrBlank() && isValidMerchantCandidate(merchantHint)) {
            merchant = merchantHint.trim()
        }
        if (merchant.isBlank()) {
            usedGenericMerchantFallback = true
            merchant = when {
                type == "cash_withdrawal" -> "ATM Cash Withdrawal"
                type == "refund" -> "Merchant Refund"
                paymentMethod == "UPI" -> "UPI Payment"
                else -> sender.replace(Regex("^[A-Z]{2}-"), "").ifBlank { "Bank Transfer" }
            }
        } else {
            merchant = normalizeMerchant(merchant)
        }

        val extractedDate = extractDateFromBody(body)
        val dateString = extractedDate ?: formatDateString(receivedTimestampMs)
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

        var confidence = 0.50
        if (!transactionReference.isNullOrBlank()) confidence += 0.20
        if (!usedGenericMerchantFallback) confidence += 0.15
        if (bank != "Bank" && bank != "USER-SHARE") confidence += 0.08
        if (extractedDate != null) confidence += 0.06
        confidence = confidence.coerceIn(0.50, 0.99)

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
            rawSender = sender.trim().uppercase().take(20),
            date = dateString,
            confidenceScore = confidence
        )
    }

    /**
     * Normalizes raw bank gateway merchant strings into clean commercial names.
     */
    fun normalizeMerchant(raw: String): String {
        val cleaned = raw
            .replace(Regex("(?i)^(?:razorpay|rzp|payu|billdesk|cashfree|ccavenue|upi|imps|neft)[\\s/*\\-:]+"), "")
            .replace(Regex("[*#]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val lower = cleaned.lowercase()
        return when {
            lower.contains("swiggy") && lower.contains("instamart") -> "Swiggy Instamart"
            lower.contains("swiggy") -> "Swiggy"
            lower.contains("zomato") -> "Zomato"
            lower.contains("blinkit") -> "Blinkit"
            lower.contains("zepto") -> "Zepto"
            lower.contains("amzn") || lower.contains("amazon") -> "Amazon"
            lower.contains("flipkart") -> "Flipkart"
            lower.contains("uber") -> "Uber"
            lower.contains("ola") && !lower.contains("chocolate") -> "Ola"
            lower.contains("netflix") -> "Netflix"
            lower.contains("spotify") -> "Spotify"
            lower.contains("jiofiber") -> "JioFiber"
            lower.contains("airtel") -> "Airtel"
            lower.contains("starbucks") -> "Starbucks"
            lower.contains("bookmyshow") -> "BookMyShow"
            else -> cleaned.ifBlank { raw.trim() }
        }
    }

    private fun isValidMerchantCandidate(name: String): Boolean {
        val lower = name.lowercase()
        val invalid = listOf(
            "your a/c", "a/c", "acct", "account", "balance", "bank", "rs", "inr",
            "upi ref", "successfully", "your card"
        )
        if (invalid.any { lower == it || lower.startsWith("$it ") || lower.contains("a/c") }) return false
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
            combined.contains("BOB") || combined.contains("BARODA") -> "Bank of Baroda"
            combined.contains("CANARA") || combined.contains("CANBNK") -> "Canara Bank"
            combined.contains("PAYTM") -> "Paytm"
            combined.contains("GPAY") || combined.contains("GOOGLE PAY") -> "Google Pay"
            combined.contains("PHONEPE") -> "PhonePe"
            combined.contains("CRED") -> "CRED"
            combined.contains("BHIM") -> "BHIM UPI"
            combined.contains("AMZNPY") || combined.contains("AMAZON") -> "Amazon Pay"
            combined.contains("NAVI") -> "Navi UPI"
            combined.contains("SUPERMONEY") -> "Super.money"
            combined.contains("JUPITER") -> "Jupiter"
            combined.contains("SLICE") -> "Slice"
            combined.contains("AIRTEL") -> "Airtel Payments"
            else -> sender.trim().uppercase().replace(Regex("^[A-Z]{2}-"), "").ifBlank { "Bank" }
        }
    }

    private fun guessCategory(merchant: String): String {
        val lower = merchant.lowercase()
        return when {
            lower.contains("swiggy") || lower.contains("zomato") || lower.contains("mcdonald") ||
                lower.contains("kfc") || lower.contains("starbucks") || lower.contains("cafe") ||
                lower.contains("blinkit") || lower.contains("zepto") || lower.contains("instamart") ||
                lower.contains("domino") || lower.contains("burger") || lower.contains("restaurant") ||
                lower.contains("chai") || lower.contains("bakery") -> "Food"

            lower.contains("uber") || lower.contains("ola") || lower.contains("rapido") ||
                lower.contains("irctc") || lower.contains("metro") || lower.contains("petrol") ||
                lower.contains("fuel") || lower.contains("hpcl") || lower.contains("bpcl") ||
                lower.contains("iocl") || lower.contains("fastag") -> "Transport"

            lower.contains("amazon") || lower.contains("flipkart") || lower.contains("myntra") ||
                lower.contains("ajio") || lower.contains("nykaa") || lower.contains("mart") ||
                lower.contains("dmart") || lower.contains("reliance") || lower.contains("meesho") -> "Shopping"

            lower.contains("netflix") || lower.contains("spotify") || lower.contains("prime") ||
                lower.contains("hotstar") || lower.contains("bookmyshow") || lower.contains("pvr") ||
                lower.contains("inox") || lower.contains("youtube") -> "Entertainment"

            lower.contains("electricity") || lower.contains("airtel") || lower.contains("jio") ||
                lower.contains("broadband") || lower.contains("gas") || lower.contains("bill") ||
                lower.contains("rent") || lower.contains("water") || lower.contains("bescom") ||
                lower.contains("mahavitaran") -> "Rent & Bills"

            lower.contains("pharmacy") || lower.contains("hospital") || lower.contains("apollo") ||
                lower.contains("1mg") || lower.contains("medplus") || lower.contains("clinic") ||
                lower.contains("pharmeasy") -> "Health"

            lower.contains("udemy") || lower.contains("coursera") || lower.contains("college") ||
                lower.contains("books") || lower.contains("university") -> "Education"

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
