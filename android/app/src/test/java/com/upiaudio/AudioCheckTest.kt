package com.upiaudio

import android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS
import android.app.NotificationManager.INTERRUPTION_FILTER_ALL
import android.app.NotificationManager.INTERRUPTION_FILTER_NONE
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
import android.media.AudioManager.RINGER_MODE_NORMAL
import android.media.AudioManager.RINGER_MODE_SILENT
import android.media.AudioManager.RINGER_MODE_VIBRATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioCheckTest {

    private fun reason(alarm: Boolean = false, ringer: Int = RINGER_MODE_NORMAL, dnd: Int = INTERRUPTION_FILTER_ALL, volume: Int = 7) =
        AudioCheck.muteReason(alarm, ringer, dnd, volume)

    @Test fun audibleWhenRingerOnAndVolumeUp() = assertNull(reason())

    @Test fun vibrateMutesNotificationSound() = assertEquals("phone is on vibrate", reason(ringer = RINGER_MODE_VIBRATE))

    @Test fun silentMutesNotificationSound() = assertEquals("phone is on silent", reason(ringer = RINGER_MODE_SILENT))

    @Test fun dndMutesNotificationSound() = assertEquals("Do Not Disturb is on", reason(dnd = INTERRUPTION_FILTER_PRIORITY))

    @Test fun zeroNotificationVolumeMutes() = assertEquals("notification volume is at 0", reason(volume = 0))

    // "Play even when phone is on silent" uses the alarm stream, which ignores the ringer and normal DND.

    @Test fun alarmStreamIgnoresVibrate() = assertNull(reason(alarm = true, ringer = RINGER_MODE_VIBRATE))

    @Test fun alarmStreamIgnoresPriorityDnd() = assertNull(reason(alarm = true, dnd = INTERRUPTION_FILTER_ALARMS))

    @Test fun totalSilenceMutesEvenAlarms() =
        assertEquals("Do Not Disturb (total silence) is on", reason(alarm = true, dnd = INTERRUPTION_FILTER_NONE))

    @Test fun zeroAlarmVolumeMutes() = assertEquals("alarm volume is at 0", reason(alarm = true, volume = 0))
}
