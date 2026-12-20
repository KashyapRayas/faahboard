package com.upiaudio

import com.upiaudio.UpiParser.Direction.RECEIVED
import com.upiaudio.UpiParser.Direction.SENT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiParserTest {

    private fun match(body: String, sender: String = "VM-BANKXX") =
        UpiParser.parse(sender, body) as? UpiParser.Result.Match
            ?: throw AssertionError("Expected a match for: $body\nGot: ${UpiParser.parse(sender, body)}")

    private fun noMatch(body: String, sender: String = "VM-BANKXX") =
        assertTrue("Expected no match for: $body", UpiParser.parse(sender, body) is UpiParser.Result.NoMatch)

    // Message shapes modelled on common Indian bank alerts (names and numbers made up).

    @Test fun hdfcSent() {
        val t = match("Sent Rs.150.00 From HDFC Bank A/C *1234 To CHAI POINT On 20/12/26 Ref 634512345678 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808").txn
        assertEquals(SENT, t.direction); assertEquals("150.00", t.amount); assertEquals("634512345678", t.ref)
    }

    @Test fun phoneNumberUpiIdIsNotAReference() {
        val t = match("Rs.50.00 sent via UPI 9876543210@ybl from A/c XX1234 on 20-12-26").txn
        assertEquals(SENT, t.direction); assertEquals(null, t.ref)
    }

    @Test fun hdfcReceived() {
        val t = match("Money Received - INR 2,500.00 in A/c XX1234 on 20-12-26 by A/c linked to VPA friend@okaxis (UPI Ref No 634500001111)").txn
        assertEquals(RECEIVED, t.direction); assertEquals("2,500.00", t.amount); assertEquals("634500001111", t.ref)
    }

    @Test fun sbiDebitWithoutCurrencySymbol() {
        val t = match("Dear UPI user A/C X5678 debited by 20.0 on date 20Dec26 trf to RAMESH K Refno 634599998888. If not u? call 1800111109. -SBI").txn
        assertEquals(SENT, t.direction); assertEquals("20.0", t.amount); assertEquals("634599998888", t.ref)
    }

    @Test fun iciciDebitThatAlsoSaysCredited() {
        val t = match("ICICI Bank Acct XX123 debited for Rs 1,049.00 on 20-Dec-26; SWIGGY credited. UPI:634512340000. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.").txn
        assertEquals(SENT, t.direction); assertEquals("1,049.00", t.amount); assertEquals("634512340000", t.ref)
    }

    @Test fun iciciCredit() {
        val t = match("Dear Customer, Acct XX123 is credited with Rs 500.00 on 20-Dec-26 from PRIYA S. UPI:634512341111-ICICI Bank.").txn
        assertEquals(RECEIVED, t.direction); assertEquals("500.00", t.amount)
    }

    @Test fun axisDebit() {
        val t = match("INR 99.00 debited A/c no. XX1234 20-12-26 10:15:02 UPI/P2M/634512342222/ZOMATO Not you? SMS BLOCKALL 1234 to 919951860002 - Axis Bank").txn
        assertEquals(SENT, t.direction); assertEquals("99.00", t.amount)
    }

    @Test fun kotakReceived() {
        val t = match("Received Rs.100 in your Kotak Bank a/c X1234 from abc@ybl on 20-12-26.UPI Ref:634512343333.").txn
        assertEquals(RECEIVED, t.direction); assertEquals("100", t.amount)
    }

    @Test fun rupeeSymbolAndVpaOnly() {
        val t = match("₹75 paid to shop@paytm from A/c XX9876. Ref 634512344444").txn
        assertEquals(SENT, t.direction); assertEquals("75", t.amount)
    }

    // Things that must stay quiet.

    @Test fun ignoresOtp() = noMatch("123456 is your OTP to link your account to UPI. Do not share it with anyone. -HDFC Bank")

    @Test fun ignoresCollectRequest() = noMatch("RAHUL has requested Rs 300.00 from you on UPI. Approve in your UPI app. -SBI")

    @Test fun ignoresFailedPayment() = noMatch("Your UPI payment of Rs 200.00 to abc@okicici has failed. Amount if debited will be refunded.")

    @Test fun ignoresUpcomingMandate() = noMatch("Rs 199.00 will be debited from A/c XX1234 on 22-12-26 towards NETFLIX UPI AutoPay.")

    @Test fun ignoresCardSpendWithEmailFooter() =
        noMatch("Rs 500 spent on HDFC Bank Card x1234 at AMAZON on 2026-12-20. Not you? Mail support@hdfcbank.net")

    @Test fun ignoresPersonalNumberByDefault() = noMatch("lol I just got Rs 500 debited via UPI", sender = "+919876543210")

    @Test fun personalNumberAllowedWhenFilterOff() {
        val r = UpiParser.parse("+919876543210", "Rs 500 debited via UPI", bankSendersOnly = false)
        assertTrue(r is UpiParser.Result.Match)
    }

    @Test fun ignoresPromo() = noMatch("Get 10% cashback on your next UPI payment with RuPay credit card! T&C apply.")
}
