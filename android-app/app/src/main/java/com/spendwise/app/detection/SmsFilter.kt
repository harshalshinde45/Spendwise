package com.spendwise.app.detection

object SmsFilter {

    private val KNOWN_BANK_IDENTIFIERS = setOf(
        "HDFCBK", "HDFC", "SBIINB", "SBIPSG", "SBIUPI", "SBI", "ICICIB", "ICICI",
        "AXISBK", "AXIS", "KOTAKB", "KOTAK", "PUNJAB", "PNBSMS", "PNB", "INDUSI", "INDUS",
        "YESBNK", "YESB", "UNIONB", "UNION", "BOIIND", "BOBTXN", "BOB", "IDFCFB", "IDFC",
        "CANBNK", "CANARA", "FEDBNK", "FEDERAL", "RBLBNK", "RBL", "AUFINB", "SCBLNK",
        "HSBC", "CITI", "AMEX", "PAYTM", "GPAY", "GOOGLE PAY", "BHIM", "AMZNPY",
        "AMAZON PAY", "PHONEPE", "CRED", "NAVI", "JUPITER", "SLICE", "AIRTEL", "JIO",
        "SUPERMONEY", "FAMPAY"
    )

    private val TRANSACTION_ACTION_KEYWORDS = listOf(
        "debited", "spent", "paid", "sent", "transferred", "withdrawn",
        "purchase", "charged", "deducted", "autopay", "billed",
        "credited", "received", "refunded", "payment of", "payment to",
        "money sent", "money received"
    )

    private val OTP_EXCLUSION_KEYWORDS = listOf(
        "otp", "one time password", "verification code", "secret code",
        "do not share", "security code", "auth code", "login code", "valid for", "is your code"
    )

    private val PROMOTIONAL_KEYWORDS = listOf(
        "apply now", "pre-approved", "pre approved", "cashback of up to",
        "earn cashback", "get cashback", "congratulations", "hurry", "discount",
        "limited period offer", "click here to avail", "claim reward", "upgrade your card",
        "personal loan", "home loan", "car loan", "instant loan",
        "loan approved", "credit limit increase", "interest rate",
        "complete your kyc", "update kyc", "emi reminder", "due date",
        "collect request", "has requested", "requested money", "request for",
        "split bill", "scratch card", "voucher", "coupon"
    )

    private val FAILED_OR_PENDING_KEYWORDS = listOf(
        "failed", "declined", "unsuccessful", "cancelled", "canceled", "reversed",
        "insufficient balance", "could not be processed", "inoperative",
        "pending", "under process", "is being processed", "will be processed", "expired"
    )

    private val SECURITY_ALERT_KEYWORDS = listOf(
        "login alert", "logged in", "new login", "security alert",
        "unusual activity", "password changed", "pin changed",
        "mpin", "blocked your card", "unblock", "new device"
    )

    private val STATEMENT_ONLY_PATTERNS = listOf(
        Regex("(?i)^.*statement\\s*(?:for|has been generated).*$"),
        Regex("(?i)^(?:your\\s*)?(?:available|avl|ledger)\\s*bal(?:ance)?\\s*(?:is|:).*$")
    )

    fun isFinancialSender(sender: String?): Boolean {
        if (sender.isNullOrBlank()) return false
        val cleanSender = sender.trim().uppercase()

        // Reject plain phone numbers (personal chats)
        val digitsOnly = cleanSender.replace(Regex("[\\s\\-()]"), "")
        if (digitsOnly.matches(Regex("^[+]?[0-9]{7,15}$"))) {
            return false
        }

        for (bank in KNOWN_BANK_IDENTIFIERS) {
            if (cleanSender.contains(bank)) return true
        }

        // Indian TRAI DLT commercial header pattern: e.g. VM-HDFCBK, AD-SBIINB-S, AX-ICICIB-T
        val traiPattern = Regex("^[A-Z]{2}-[A-Z0-9]{4,9}(?:-[A-Z])?$")
        return traiPattern.matches(cleanSender)
    }

    fun isCompletedFinancialTransaction(body: String?): Boolean {
        if (body.isNullOrBlank()) return false
        val lower = body.lowercase()

        if (OTP_EXCLUSION_KEYWORDS.any { lower.contains(it) }) return false
        if (PROMOTIONAL_KEYWORDS.any { lower.contains(it) }) return false
        if (FAILED_OR_PENDING_KEYWORDS.any { lower.contains(it) }) return false
        if (SECURITY_ALERT_KEYWORDS.any { lower.contains(it) }) return false
        if (STATEMENT_ONLY_PATTERNS.any { it.matches(body.trim()) }) return false

        val hasActionVerb = TRANSACTION_ACTION_KEYWORDS.any { lower.contains(it) }
        if (!hasActionVerb) return false

        val hasCurrency = lower.contains("inr") ||
            Regex("(?i)\\brs\\.?\\s*\\d").containsMatchIn(body) ||
            lower.contains("₹")
        return hasCurrency
    }

    fun passesTwoStageFilter(sender: String?, body: String?): Boolean {
        return isFinancialSender(sender) && isCompletedFinancialTransaction(body)
    }
}
