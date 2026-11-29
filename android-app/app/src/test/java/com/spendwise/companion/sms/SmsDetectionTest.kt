package com.spendwise.companion.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsDetectionTest {

    // 1. Successful UPI payment
    @Test
    fun testSuccessfulUpiPayment() {
        val sender = "VM-HDFCBK"
        val body = "Dear Customer, INR 250.00 debited from A/C **1234 to Rahul via UPI. UPI Ref: 432190871234. Avl Bal: INR 12,450.00."

        val result = TransactionParser.parse(sender, body)

        assertNotNull("UPI payment must be parsed", result)
        assertEquals(25000L, result!!.amountPaise)
        assertEquals("expense", result.type)
        assertEquals("UPI", result.paymentMethod)
        assertEquals("432190871234", result.transactionReference)
        assertEquals("Rahul", result.merchant)
        assertEquals("VM-HDFCBK", result.rawSender)
        assertEquals("HDFC Bank", result.bank)
        assertEquals("INR", result.currency)
    }

    // 2. Incoming bank credit
    @Test
    fun testIncomingBankCredit() {
        val sender = "AD-SBIINB"
        val body = "Your A/c **5678 is credited by INR 5,000.00 on 29-Nov-26 by A/c linked to VPA sender@okaxis. Ref No 987654321012."

        val result = TransactionParser.parse(sender, body)

        assertNotNull("Credit must be parsed", result)
        assertEquals(500000L, result!!.amountPaise)
        assertEquals("income", result.type)
        assertEquals("987654321012", result.transactionReference)
    }

    // 3. Debit card transaction
    @Test
    fun testDebitCardTransaction() {
        val sender = "AX-ICICIB"
        val body = "Your ICICI Bank Debit Card ending 4321 has been charged for INR 1,450.00 at Swiggy on 29-Nov-26. Ref: IC12345678."

        val result = TransactionParser.parse(sender, body)

        assertNotNull(result)
        assertEquals(145000L, result!!.amountPaise)
        assertEquals("DEBIT_CARD", result.paymentMethod)
        assertEquals("Swiggy", result.merchant)
        assertEquals("Food", result.category)
        assertEquals("IC12345678", result.transactionReference)
    }

    // 4. Credit card transaction
    @Test
    fun testCreditCardTransaction() {
        val sender = "BP-KOTAKB"
        val body = "Alert: Rs. 3200 spent on Kotak Credit Card ending 8899 at Amazon India. Ref: CC987654."

        val result = TransactionParser.parse(sender, body)

        assertNotNull(result)
        assertEquals(320000L, result!!.amountPaise)
        assertEquals("CREDIT_CARD", result.paymentMethod)
        assertEquals("Amazon India", result.merchant)
        assertEquals("Shopping", result.category)
        assertEquals("CC987654", result.transactionReference)
    }

    // 5. ATM withdrawal
    @Test
    fun testAtmWithdrawal() {
        val sender = "JD-UNIONB"
        val body = "INR 2,000.00 withdrawn from ATM using card **1122. Avl Bal: INR 8,500.00. Txn ID: ATM556677."

        val result = TransactionParser.parse(sender, body)

        assertNotNull(result)
        assertEquals(200000L, result!!.amountPaise)
        assertEquals("cash_withdrawal", result.type)
        assertEquals("ATM", result.paymentMethod)
        assertEquals("ATM556677", result.transactionReference)
    }

    // 6. Refund
    @Test
    fun testRefund() {
        val sender = "VM-PAYTM"
        val body = "Refund of INR 350.00 has been credited to your account from Zomato. Ref: RF112233."

        val result = TransactionParser.parse(sender, body)

        assertNotNull(result)
        assertEquals(35000L, result!!.amountPaise)
        assertEquals("refund", result.type)
        assertEquals("RF112233", result.transactionReference)
    }

    // 7. Failed payment (Must be rejected)
    @Test
    fun testFailedPaymentIsRejected() {
        val sender = "VM-HDFCBK"
        val body = "Your transaction of INR 1,500.00 at Flipkart failed due to technical error. Your account has not been debited."

        val result = TransactionParser.parse(sender, body)
        assertNull("Failed transaction must be ignored", result)
    }

    // 8. OTP message (Must be strictly rejected)
    @Test
    fun testOtpMessageIsRejected() {
        val sender = "AD-HDFCBK"
        val body = "349120 is the OTP for your online transaction of INR 1,299.00 at Myntra. Do not share OTP with anyone for security."

        val result = TransactionParser.parse(sender, body)
        assertNull("OTP message must be dropped immediately", result)
    }

    // 9. Promotional SMS (Must be rejected)
    @Test
    fun testPromotionalSmsIsRejected() {
        val sender = "AX-SBIINB"
        val body = "Congratulations! You are pre-approved for a personal loan of INR 5,00,000 at low interest. Apply now."

        val result = TransactionParser.parse(sender, body)
        assertNull("Promotional message must be ignored", result)
    }

    // 10. Personal conversation (Must be rejected)
    @Test
    fun testPersonalConversationIsRejected() {
        val sender = "+919876543210"
        val body = "Hey Harshal, I sent you 500 rupees yesterday, did you receive it?"

        val result = TransactionParser.parse(sender, body)
        assertNull("Personal mobile number must be dropped in Stage A", result)
    }

    // 11. Duplicate transaction fingerprinting
    @Test
    fun testDuplicateFingerprintConsistency() {
        val fp1 = FingerprintGenerator.generate(
            amountPaise = 25000L,
            type = "expense",
            merchant = "Swiggy",
            paymentMethod = "UPI",
            date = "2026-11-29",
            rawSender = "VM-HDFCBK"
        )
        val fp2 = FingerprintGenerator.generate(
            amountPaise = 25000L,
            type = "expense",
            merchant = "Swiggy",
            paymentMethod = "UPI",
            date = "2026-11-29",
            rawSender = "VM-HDFCBK"
        )
        assertEquals("Fingerprints for identical transactions must be identical", fp1, fp2)
    }

    // 12. Invalid amount (Must be rejected)
    @Test
    fun testZeroOrMissingAmountRejected() {
        val sender = "VM-HDFCBK"
        val body = "Your account **1234 has been debited. Ref: 12345."

        val result = TransactionParser.parse(sender, body)
        assertNull("Missing amount must be rejected", result)
    }

    // 13. Missing transaction reference (Handles gracefully with fallback fingerprint)
    @Test
    fun testMissingTransactionReferenceHandled() {
        val sender = "VM-HDFCBK"
        val body = "INR 80.00 debited from A/C **1234 at Chai Point on 29-Nov-26. Avl Bal: INR 1,200.00."

        val result = TransactionParser.parse(sender, body)
        assertNotNull(result)
        assertEquals(8000L, result!!.amountPaise)
        assertNull(result.transactionReference)
        assertNotNull("Fingerprint must be present even when reference is missing", result.fingerprint)
        assertTrue(result.fingerprint.isNotBlank())
    }

    // 14. Non-financial sender (Must be rejected)
    @Test
    fun testNonFinancialSenderRejected() {
        assertFalse(SmsFilter.isFinancialSender("VK-DOMINO"))
        assertFalse(SmsFilter.isFinancialSender("9876543210"))
        assertTrue(SmsFilter.isFinancialSender("VM-HDFCBK"))
        assertTrue(SmsFilter.isFinancialSender("AD-SBIINB"))
        assertTrue(SmsFilter.isFinancialSender("VK-PAYTM"))
    }

    // 15. Pending transaction (Must be rejected)
    @Test
    fun testPendingTransactionIsRejected() {
        val sender = "VM-HDFCBK"
        val body = "Your UPI payment of INR 500.00 to Swiggy is pending and will be processed shortly."

        val result = TransactionParser.parse(sender, body)
        assertNull("Pending transaction must be ignored", result)
    }

    // 16. Login & Security alert (Must be rejected)
    @Test
    fun testLoginSecurityAlertIsRejected() {
        val sender = "AD-ICICIB"
        val body = "Security Alert: New login detected on your ICICI Bank account. If not you, call 1800-1080 immediately."

        val result = TransactionParser.parse(sender, body)
        assertNull("Login/security alerts must be ignored", result)
    }

    // 17. Loan advertisement (Must be rejected)
    @Test
    fun testLoanAdvertisementIsRejected() {
        val sender = "AX-HDFCBK"
        val body = "Your pre-approved Personal Loan of INR 5,00,000 is credited instantly on approval. Apply now!"

        val result = TransactionParser.parse(sender, body)
        assertNull("Loan advertisements must be ignored", result)
    }

    // 18. Parses transaction date directly from SMS body (not just receipt timestamp)
    @Test
    fun testDateExtractedFromSmsBody() {
        val sender = "AX-ICICIB"
        val body = "Your ICICI Bank Debit Card ending 4321 has been charged for INR 999.00 at Swiggy on 15-Nov-26. Ref: IC998877."

        val result = TransactionParser.parse(sender, body, smsReceivedTimestampMs = 0L)
        assertNotNull(result)
        assertEquals("2026-11-15", result!!.date)
    }

    // 19. Extracts UPI VPA recipient cleanly
    @Test
    fun testUpiVpaExtraction() {
        val sender = "AD-SBIINB"
        val body = "INR 500.00 debited from A/c **4321 on 20/11/2026 via UPI VPA rahul.sharma@okaxis. Ref No 432500991122."

        val result = TransactionParser.parse(sender, body)
        assertNotNull(result)
        assertEquals("2026-11-20", result!!.date)
        assertEquals("rahul.sharma@okaxis", result.merchant)
        assertEquals("UPI", result.paymentMethod)
        assertEquals("SBI", result.bank)
    }
}
