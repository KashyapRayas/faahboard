package com.upiaudio

import com.upiaudio.Settings.Companion.dedupeKey
import com.upiaudio.Settings.Companion.isDuplicate
import com.upiaudio.UpiParser.Direction.SENT
import com.upiaudio.UpiParser.Txn
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DedupeTest {
    private val a = dedupeKey(Txn(SENT, "3.00", "634500000001"))
    private val b = dedupeKey(Txn(SENT, "3.00", "634500000002"))
    private val noRef = dedupeKey(Txn(SENT, "3.00"))

    @Test fun twoPaymentsOfTheSameAmountBothPlay() = assertFalse(isDuplicate(b, a, 20_000))
    @Test fun sameReferenceIsTheSameAlert() = assertTrue(isDuplicate(a, a, 5 * 60_000))
    @Test fun sameReferenceMuchLaterPlays() = assertFalse(isDuplicate(a, a, 60 * 60_000))
    @Test fun noReferenceResentWithinSecondsIsSkipped() = assertTrue(isDuplicate(noRef, noRef, 5_000))
    @Test fun noReferenceSameAmountLaterPlays() = assertFalse(isDuplicate(noRef, noRef, 20_000))
    @Test fun selfTransferDebitAndCreditBothPlay() =
        assertFalse(isDuplicate(dedupeKey(Txn(UpiParser.Direction.RECEIVED, "3.00", "634500000001")), a, 5_000))
    @Test fun firstEverPlays() = assertFalse(isDuplicate(a, null, Long.MAX_VALUE))
}
