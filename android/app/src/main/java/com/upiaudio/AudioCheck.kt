package com.upiaudio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager

/** Says why a sound would be inaudible right now, so the app can tell the user instead of failing silently. */
object AudioCheck {

    /**
     * Pure decision, unit-tested on the JVM.
     * @param alarmStream true when "Play even when phone is on silent" is on (alarm volume, ignores the ringer).
     * @param ringerMode an AudioManager.RINGER_MODE_* value.
     * @param interruptionFilter a NotificationManager.INTERRUPTION_FILTER_* value (Do Not Disturb).
     * @param volume the current volume of the stream the sound will use.
     * @return a short reason, or null if the sound should be heard.
     */
    fun muteReason(alarmStream: Boolean, ringerMode: Int, interruptionFilter: Int, volume: Int): String? {
        if (alarmStream) {
            return when {
                interruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE -> "Do Not Disturb (total silence) is on"
                volume == 0 -> "alarm volume is at 0"
                else -> null
            }
        }
        return when {
            ringerMode == AudioManager.RINGER_MODE_SILENT -> "phone is on silent"
            ringerMode == AudioManager.RINGER_MODE_VIBRATE -> "phone is on vibrate"
            interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                interruptionFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> "Do Not Disturb is on"
            volume == 0 -> "notification volume is at 0"
            else -> null
        }
    }

    fun muteReason(context: Context, alarmStream: Boolean): String? {
        val audio = context.getSystemService(AudioManager::class.java)
        val notifications = context.getSystemService(NotificationManager::class.java)
        return muteReason(
            alarmStream,
            audio.ringerMode,
            notifications.currentInterruptionFilter,
            audio.getStreamVolume(stream(alarmStream)),
        )
    }

    /** e.g. "notification volume 7/15", for the Recent list. */
    fun volumeText(context: Context, alarmStream: Boolean): String {
        val audio = context.getSystemService(AudioManager::class.java)
        val s = stream(alarmStream)
        val name = if (alarmStream) "alarm" else "notification"
        return "$name volume ${audio.getStreamVolume(s)}/${audio.getStreamMaxVolume(s)}"
    }

    /** The phone volume the app's sounds follow. */
    fun stream(alarmStream: Boolean) =
        if (alarmStream) AudioManager.STREAM_ALARM else AudioManager.STREAM_NOTIFICATION
}
