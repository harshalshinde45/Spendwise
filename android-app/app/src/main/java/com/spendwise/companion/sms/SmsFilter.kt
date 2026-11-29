package com.spendwise.companion.sms

object SmsFilter {

    // Stage A: Known Indian Bank & UPI Service Sender Codes
    private val KNOWN_BANK_IDENTIFIERS = setOf(
        "HDFCBK", "HDFC", "SBIINB", "SBIPSG", "SBIUPI", "ICICIB", "ICICI",
        "AXISBK", "AXIS", "KOTAKB", "KOTAK", "PUNJAB", "PNBSMS", "INDUSI",
        "YESBNK", "UNIONB", "BOIIND", "BOBTXN", "IDFCFB", "CANBNK", "FEDBNK",
        "RBLBNK", "AUFINB", "SCBLNK", "PAYTM", "GPAY", "BHIM", "AMZNPY", "PHONEPE", "CRED"
    )

    // Stage B: Transaction Action Indicators
    private val TRANSACTION_ACTION_KEYWORDS = listOf(
        "debited", "spent", "paid", "transferred", "withdrawn",
        "purchase", "charged", "credited", "received", "refunded"
    )

    // Immediate Exclusion: Security OTPs & Verification Codes
    private val OTP_EXCLUSION_KEYWORDS = listOf(
        "otp", "one time password", "verification code", "secret code",
        "do not share", "security code", "auth code", "login code", "valid for", "is your code"
    )

    // Immediate Exclusion: Marketing, Loan Ads & Promotional Alerts
    private val PROMOTIONAL_KEYWORDS = listOf(
        "apply now", "pre-approved", "pre approved", "cashback of up to",
        "congratulations", "hurry", "discount", "limited period offer",
        "click here to avail", "claim reward", "upgrade your card",
        "personal loan", "home loan", "car loan", "instant loan",
        "loan approved", "credit limit increase", "interest rate",
        "complete your kyc", "update kyc", "emi reminder", "due date"
    )

    // Immediate Exclusion: Failed, Declined, or Pending Transactions
    private val FAILED_OR_PENDING_KEYWORDS = listOf(
        "failed", "declined", "unsuccessful", "cancelled", "reversed",
        "insufficient balance", "could not be processed", "inoperative",
        "pending", "under process", "is being processed", "will be processed"
    )

    // Immediate Exclusion: Login & Security Alerts
    private val SECURITY_ALERT_KEYWORDS = listOf(
        "login alert", "logged in", "new login", "security alert",
        "unusual activity", "password changed", "pin changed",
        "mpin", "blocked your card", "unblock", "new device"
    )

    // Immediate Exclusion: Pure Balance & Account Inquiry Alerts
    private val BALANCE_ONLY_PATTERNS = listOf(
        Regex("(?i)^.*(?:available|avl|ledger)\\s*bal(?:ance)?\\s*(?:is|:)?\\s*(?:inr|rs\\.?|₹)?\\s*[\\d,.]+\\s*$"),
        Regex("(?i)^.*statement\\s*(?:for|has been generated).*$")
    )

    /**
     * Stage A: Validate whether the sender is a recognized financial institution or UPI gateway.
     * Rejects personal phone numbers and non-financial sender IDs.
     */
    fun isFinancialSender(sender: String?): Boolean {
        if (sender.isNullOrBlank()) return false
        val cleanSender = sender.trim().uppercase()

        // Reject standard phone numbers (+91..., 10 digits, etc.)
        if (cleanSender.matches(Regex("^[+]?[0-9]{10,13}$"))) {
            return false
        }

        // Check if any recognized bank code is present in the alphanumeric sender string
        // Indian TRAI formats: XX-BANKID (e.g. AD-HDFCBK, VM-SBIINB)
        for (bank in KNOWN_BANK_IDENTIFIERS) {
            if (cleanSender.contains(bank)) return true
        }

        // Generic TRAI alphanumeric header validation: 2 alpha chars, hyphen, 4-8 alpha chars
        val traiPattern = Regex("^[A-Z]{2}-[A-Z0-9]{4,8}$")
        return traiPattern.matches(cleanSender)
    }

    /**
     * Stage B: Validate that the message represents a completed financial transaction.
     * Drops OTPs, promotions, failed attempts, and balance-only inquiries.
     */
    fun isCompletedFinancialTransaction(body: String?): Boolean {
        if (body.isNullOrBlank()) return false
        val lower = body.lowercase()

        // 1. Mandatory exclusion check: OTPs & Verification Codes
        for (otpWord in OTP_EXCLUSION_KEYWORDS) {
            if (lower.contains(otpWord)) return false
        }

        // 2. Mandatory exclusion check: Promotional & Marketing
        for (promoWord in PROMOTIONAL_KEYWORDS) {
            if (lower.contains(promoWord)) return false
        }

        // 3. Mandatory exclusion check: Failed, Declined, or Pending alerts
        for (failedWord in FAILED_OR_PENDING_KEYWORDS) {
            if (lower.contains(failedWord)) return false
        }

        // 4. Mandatory exclusion check: Login & Security alerts
        for (secWord in SECURITY_ALERT_KEYWORDS) {
            if (lower.contains(secWord)) return false
        }

        // 5. Mandatory exclusion check: Pure balance notifications without debit/credit action
        for (pattern in BALANCE_ONLY_PATTERNS) {
            if (pattern.matches(body.trim())) return false
        }

        // 5. Must contain at least one positive transaction action verb
        val hasActionVerb = TRANSACTION_ACTION_KEYWORDS.any { lower.contains(it) }
        if (!hasActionVerb) return false

        // 6. Must contain currency indicator (INR, Rs, ₹)
        val hasCurrency = lower.contains("inr") || lower.contains("rs") || lower.contains("₹")
        if (!hasCurrency) return false

        return true
    }

    /**
     * Combined Two-Stage Filter Verification.
     * Returns true ONLY if both sender and message body pass strict financial validation.
     */
    fun passesTwoStageFilter(sender: String?, body: String?): Boolean {
        return isFinancialSender(sender) && isCompletedFinancialTransaction(body)
    }
}
