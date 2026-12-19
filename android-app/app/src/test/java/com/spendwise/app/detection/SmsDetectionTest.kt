package com.spendwise.app.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsDetectionTest {

    @Test
    fun parsesSuccessfulUpiPayment() {
        val res = TransactionParser.parse(
            "VM-HDFCBK",
            "Dear Customer, INR 250.00 debited from A/C **1234 to Rahul via UPI. UPI Ref: 432190871234. Avl Bal: INR 12,450.00."
        )
        assertNotNull(res)
        assertEquals(25000L, res!!.amountPaise)
        assertEquals("expense", res.type)
        assertEquals("UPI", res.paymentMethod)
        assertEquals("432190871234", res.transactionReference)
        assertEquals("Rahul", res.merchant)
        assertEquals("HDFC Bank", res.bank)
        assertEquals("INR", res.currency)
    }

    @Test
    fun parsesIncomingBankCredit() {
        val res = TransactionParser.parse(
            "AD-SBIINB",
            "Your A/c **5678 is credited by INR 5,000.00 on 19-Dec-26 by A/c linked to VPA sender@okaxis. Ref No 987654321012."
        )
        assertNotNull(res)
        assertEquals(500000L, res!!.amountPaise)
        assertEquals("income", res.type)
        assertEquals("2026-12-19", res.date)
    }

    @Test
    fun parsesDebitAndCreditCardsAndAtmAndRefund() {
        val dc = TransactionParser.parse(
            "AX-ICICIB",
            "Your ICICI Bank Debit Card ending 4321 has been charged for INR 1,450.00 at Swiggy on 15-Dec-26. Ref: IC12345678."
        )
        assertEquals("DEBIT_CARD", dc!!.paymentMethod)
        assertEquals("Food", dc.category)
        assertEquals("2026-12-15", dc.date)

        val atm = TransactionParser.parse(
            "JD-UNIONB",
            "INR 2,000.00 withdrawn from ATM using card **1122. Txn ID: ATM556677."
        )
        assertEquals("cash_withdrawal", atm!!.type)
        assertEquals("ATM", atm.paymentMethod)

        val refund = TransactionParser.parse(
            "VM-PAYTM",
            "Refund of INR 350.00 has been credited to your account from Zomato. Ref: RF112233."
        )
        assertEquals(35000L, refund!!.amountPaise)
        assertEquals("refund", refund.type)
    }

    @Test
    fun rejectsOtpPromoFailedPendingSecurityLoanAndPersonalMessages() {
        assertNull(TransactionParser.parse("AD-HDFCBK", "349120 is the OTP for your online transaction of INR 1,299.00 at Myntra. Do not share OTP."))
        assertNull(TransactionParser.parse("VM-HDFCBK", "Your transaction of INR 1,500.00 at Flipkart failed due to technical error."))
        assertNull(TransactionParser.parse("VM-HDFCBK", "Your UPI payment of INR 500.00 to Swiggy is pending and will be processed shortly."))
        assertNull(TransactionParser.parse("AD-ICICIB", "Security Alert: New login detected on your ICICI Bank account."))
        assertNull(TransactionParser.parse("AX-HDFCBK", "Your pre-approved Personal Loan of INR 5,00,000 is credited instantly. Apply now!"))
        assertNull(TransactionParser.parse("+919876543210", "Hey I just paid INR 500 to you via UPI"))
        assertFalse(SmsFilter.isFinancialSender("9876543210"))
    }

    @Test
    fun extractsUpiVpaAndGeneratesDeterministicFingerprint() {
        val body = "INR 500.00 debited from A/c **4321 on 18/12/2026 via UPI VPA rahul.sharma@okaxis. Ref No 432500991122."
        val a = TransactionParser.parse("AD-SBIINB", body)!!
        val b = TransactionParser.parse("AD-SBIINB", body)!!
        assertEquals("2026-12-18", a.date)
        assertEquals("rahul.sharma@okaxis", a.merchant)
        assertEquals(a.fingerprint, b.fingerprint)
        assertTrue(a.fingerprint.isNotBlank())
    }

    @Test
    fun parsesSharedOrPastedUpiTextWhileDroppingOtpsAndFailedAlerts() {
        val valid = TransactionParser.parseSharedOrPastedText(
            "Paid Rs. 340.00 to Zomato via UPI from HDFC Bank A/c **4321 on 19-Dec-26. UPI Ref 512345678901."
        )
        assertNotNull(valid)
        assertEquals(34000L, valid!!.amountPaise)
        assertEquals("expense", valid.type)
        assertEquals("Food", valid.category)
        assertEquals("UPI", valid.paymentMethod)
        assertEquals("HDFC Bank", valid.bank)
        assertEquals("512345678901", valid.transactionReference)
        assertEquals("2026-12-19", valid.date)

        // Must still strictly block OTPs, failed transactions, and non-financial text
        assertNull(TransactionParser.parseSharedOrPastedText("Your OTP is 884210 for INR 500 payment. Do not share."))
        assertNull(TransactionParser.parseSharedOrPastedText("Payment of Rs. 999 to Amazon failed due to network error."))
        assertNull(TransactionParser.parseSharedOrPastedText("Hey, let's catch up for dinner tonight!"))
    }

    @Test
    fun parsesRealWorldUpiAndBankSmsNotificationsWhileIgnoringChatsOtpsAndRequests() {
        // 1. Google Pay notification with merchant in title & short body
        val gpay = TransactionParser.parseNotification(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Swiggy",
            text = "You paid ₹249.00"
        )
        assertNotNull(gpay)
        assertEquals(24900L, gpay!!.amountPaise)
        assertEquals("expense", gpay.type)
        assertEquals("Swiggy", gpay.merchant)
        assertEquals("Food", gpay.category)
        assertEquals("UPI", gpay.paymentMethod)
        assertEquals("Google Pay", gpay.bank)

        // 2. PhonePe "Sent" notification
        val phonePe = TransactionParser.parseNotification(
            packageName = "com.phonepe.app",
            title = "Payment Successful",
            text = "Sent ₹150 to Rahul Sharma via UPI"
        )
        assertNotNull(phonePe)
        assertEquals(15000L, phonePe!!.amountPaise)
        assertEquals("expense", phonePe.type)
        assertEquals("Rahul Sharma", phonePe.merchant)
        assertEquals("UPI", phonePe.paymentMethod)

        // 3. Google Messages bank SMS notification (without RECEIVE_SMS)
        val bankSmsNotif = TransactionParser.parseNotification(
            packageName = "com.google.android.apps.messaging",
            title = "VM-HDFCBK",
            text = "INR 850.00 debited from A/c **1234 to Blinkit via UPI Ref 554433221100."
        )
        assertNotNull(bankSmsNotif)
        assertEquals(85000L, bankSmsNotif!!.amountPaise)
        assertEquals("Blinkit", bankSmsNotif.merchant)
        assertEquals("Food", bankSmsNotif.category)
        assertEquals("554433221100", bankSmsNotif.transactionReference)

        // 4. Personal chat in Google Messages must be REJECTED
        assertNull(
            TransactionParser.parseNotification(
                packageName = "com.google.android.apps.messaging",
                title = "Mom",
                text = "Hey I sent ₹500 to Swiggy"
            )
        )

        // 5. UPI Collect Request must be REJECTED
        assertNull(
            TransactionParser.parseNotification(
                packageName = "com.google.android.apps.nbu.paisa.user",
                title = "Rahul",
                text = "Rahul has requested ₹500 on Google Pay"
            )
        )

        // 6. Bank OTP notification must be REJECTED
        assertNull(
            TransactionParser.parseNotification(
                packageName = "com.google.android.apps.messaging",
                title = "AD-HDFCBK",
                text = "458912 is your OTP for payment of INR 999.00. Do not share."
            )
        )

        // 7. Unrelated apps like WhatsApp must be REJECTED
        assertNull(
            TransactionParser.parseNotification(
                packageName = "com.whatsapp",
                title = "Friend",
                text = "Paid ₹400 to Zomato"
            )
        )
    }

    @Test
    fun normalizesGatewayMerchantNamesAndComputesBoundedConfidenceScore() {
        assertEquals("Swiggy Instamart", TransactionParser.normalizeMerchant("RAZORPAY*SWIGGY*INSTAMART"))
        assertEquals("Amazon", TransactionParser.normalizeMerchant("PAYU/AMZN MKTP INDIA"))
        assertEquals("Netflix", TransactionParser.normalizeMerchant("BILLDESK*NETFLIX.COM"))

        val highConf = TransactionParser.parse(
            "VM-HDFCBK",
            "INR 649.00 debited from A/c **4321 to RAZORPAY*NETFLIX.COM on 19-Dec-26 via UPI. Ref: 9988776655."
        )
        assertNotNull(highConf)
        assertEquals("Netflix", highConf!!.merchant)
        assertEquals("Entertainment", highConf.category)
        assertTrue(highConf.confidenceScore in 0.85..0.99)
    }
}
