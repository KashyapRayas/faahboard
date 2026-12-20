package com.upiaudio

import com.upiaudio.UpiParser.Direction.RECEIVED
import com.upiaudio.UpiParser.Direction.SENT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountRuleTest {
    private val rules = listOf(
        AmountRule(SENT, "file:Big.mp3", 500),
        AmountRule(SENT, "file:Huge.mp3", 5_000),
        AmountRule(RECEIVED, "file:Rich.mp3", 1_000),
    )

    @Test fun belowEveryRuleUsesTheUsualSound() = assertNull(AmountRule.pick(rules, SENT, "499.99"))
    @Test fun minimumIsInclusive() = assertEquals("file:Big.mp3", AmountRule.pick(rules, SENT, "500.00"))
    @Test fun highestMatchingMinimumWins() = assertEquals("file:Huge.mp3", AmountRule.pick(rules, SENT, "12,000.00"))
    @Test fun rulesAreSeparatePerDirection() = assertNull(AmountRule.pick(rules, RECEIVED, "900"))
    @Test fun receivedRule() = assertEquals("file:Rich.mp3", AmountRule.pick(rules, RECEIVED, "1,00,000.00"))
    @Test fun noAmountUsesTheUsualSound() = assertNull(AmountRule.pick(rules, SENT, null))
    @Test fun unreadableAmountUsesTheUsualSound() = assertNull(AmountRule.pick(rules, SENT, "abc"))
    @Test fun removedSoundsAreSkipped() =
        assertEquals("file:Big.mp3", AmountRule.pick(rules, SENT, "9000", isKnown = { it != "file:Huge.mp3" }))

    @Test fun encodeDecodeRoundTrip() = assertEquals(rules, AmountRule.decode(AmountRule.encode(rules)))
    @Test fun decodeSkipsBadLines() = assertEquals(
        listOf(AmountRule(SENT, "file:A|B.mp3", 10)),
        AmountRule.decode("SENT|10|file:A|B.mp3\nnonsense\nSENT|0|file:x\nSIDEWAYS|5|file:y\n"),
    )
    @Test fun nothingStored() = assertEquals(emptyList<AmountRule>(), AmountRule.decode(null))
}
