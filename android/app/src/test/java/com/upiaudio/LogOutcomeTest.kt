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
}
