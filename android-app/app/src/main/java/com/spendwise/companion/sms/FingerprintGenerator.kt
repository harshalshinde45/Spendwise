package com.spendwise.companion.sms

import java.security.MessageDigest

object FingerprintGenerator {

    /**
     * Generates a deterministic SHA-256 fingerprint for a transaction to prevent duplicates
     * when reference numbers (UTR) are omitted by the sending bank.
     */
    fun generate(
        amountPaise: Long,
        type: String,
        merchant: String,
        paymentMethod: String,
        date: String,
        rawSender: String
    ): String {
        val normalized = listOf(
            amountPaise.toString(),
            type.trim().lowercase(),
            merchant.trim().lowercase(),
            paymentMethod.trim().uppercase(),
            date.trim(),
            rawSender.trim().uppercase()
        ).joinToString("|")

        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(normalized.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }
}
