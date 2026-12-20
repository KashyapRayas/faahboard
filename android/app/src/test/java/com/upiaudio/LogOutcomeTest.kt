package com.upiaudio

import com.upiaudio.Settings.LogEntry
import com.upiaudio.Settings.LogEntry.Outcome
import org.junit.Assert.assertEquals
import org.junit.Test

class LogOutcomeTest {
    private fun outcome(note: String) = LogEntry(0, "SENT", "1.00", "VM-HDFCBK", note).outcome()

    @Test fun played() = assertEquals(Outcome.PLAYED, outcome("played (notification volume 3/7)"))
    @Test fun silent() = assertEquals(Outcome.SILENT, outcome("silent: phone is on vibrate"))
    @Test fun skipped() = assertEquals(Outcome.SKIPPED, outcome("skipped (duplicate alert)"))
    @Test fun failed() = assertEquals(Outcome.FAILED, outcome("couldn't play the sound"))
    @Test fun stillStarting() = assertEquals(Outcome.PENDING, outcome("starting sound…"))

    private fun summary(note: String) = LogEntry(0, "SENT", "1.00", "VM-HDFCBK", note).summary()

    @Test fun playedSummaryKeepsTheVolume() = assertEquals("Played · volume 3/7", summary("played (notification volume 3/7)"))
    @Test fun playedOnAlarm() = assertEquals("Played · volume 6/7", summary("played (alarm volume 6/7)"))
    @Test fun silentSummary() = assertEquals("Silent: phone is on vibrate", summary("silent: phone is on vibrate"))
    @Test fun duplicateSummary() = assertEquals("Skipped · duplicate SMS", summary("skipped (duplicate alert)"))
    @Test fun failedSummary() = assertEquals("Couldn't play", summary("couldn't play the sound"))
    @Test fun startingSummary() = assertEquals("Starting…", summary("starting sound…"))
    @Test fun playedNamesTheSound() =
        assertEquals("Played Faaah · volume 3/7", summary("played Faaah (notification volume 3/7)"))
    @Test fun soundNameWithBrackets() =
        assertEquals("Played Song (2) · volume 3/7", summary("played Song (2) (notification volume 3/7)"))
}
