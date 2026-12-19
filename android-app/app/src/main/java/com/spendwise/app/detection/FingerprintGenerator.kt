package com.spendwise.app.detection

import java.security.MessageDigest

object FingerprintGenerator {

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
