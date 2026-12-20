package com.upiaudio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Telephony

/**
 * Android wakes the app for each incoming SMS, even when it is closed. Nothing runs between
 * messages: no service, no polling, no wake locks, so the app costs nothing while idle.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val settings = Settings(context)
        if (!settings.enabled) return

        // One intent can carry several messages, and a long message arrives in parts.
        val bySender = linkedMapOf<String?, StringBuilder>()
        Telephony.Sms.Intents.getMessagesFromIntent(intent)?.forEach { part ->
            bySender.getOrPut(part.displayOriginatingAddress) { StringBuilder() }.append(part.displayMessageBody ?: "")
        }

        for ((sender, body) in bySender) {
            val result = UpiParser.parse(sender, body.toString(), settings.bankSendersOnly)
            if (result !is UpiParser.Result.Match) continue
            val txn = result.txn
            if (!settings.isEnabled(txn.direction)) continue

            val duplicate = !settings.shouldPlay(txn)
            val muted = if (duplicate) null else AudioCheck.muteReason(context, settings.playOnSilent)
            // Logged before playback so the entry survives even if the process dies; updated with the outcome.
            settings.addLog(
                Settings.LogEntry(
                    System.currentTimeMillis(), txn.direction.name, txn.amount, sender,
                    when {
                        duplicate -> "skipped (duplicate alert)"
                        muted != null -> "silent: $muted"
                        else -> "starting sound…"
                    }
                )
            )
            if (duplicate) return

            // Played even when muted: the system decides, and some phones are more lenient than the check.
            playThenFinish(context, settings, settings.soundFor(txn.direction, txn.amount), report = muted == null)
            return // one sound per broadcast is enough
        }
    }

    /**
     * Keeps the process alive while the clip starts. The broadcast is released after the clip
     * ends or 8 s, whichever comes first; the audio itself keeps playing in the system's media
     * server, so longer clips still finish.
     */
    private fun playThenFinish(context: Context, settings: Settings, soundId: String, report: Boolean) {
        val pending = goAsync()
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        val finish = Runnable { if (!finished) { finished = true; pending.finish() } }
        handler.postDelayed(finish, 8_000)
        val alarmStream = settings.playOnSilent
        SoundPlayer.play(context, soundId, alarmStream) { durationMs ->
            if (report) {
                settings.updateLatestNote(
                    if (durationMs < 0) "couldn't play the sound"
                    else "played ${SoundLibrary(context).nameOf(soundId)} (${AudioCheck.volumeText(context, alarmStream)})"
                )
            }
            handler.removeCallbacks(finish)
            handler.postDelayed(finish, if (durationMs < 0) 0 else minOf(durationMs + 250, 8_000))
        }
    }
}
