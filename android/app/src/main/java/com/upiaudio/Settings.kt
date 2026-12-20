package com.upiaudio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** All app state lives in one small SharedPreferences file. */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("upi_audio", Context.MODE_PRIVATE)

    /**
     * Calls [onChange] on the main thread when Recent changes, e.g. a payment arrives while the screen is open.
     * Keep the returned listener referenced (SharedPreferences holds it weakly) and pass it to [unwatchLog].
     */
    fun watchLog(onChange: () -> Unit) =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == "log") onChange() }
            .also { prefs.registerOnSharedPreferenceChangeListener(it) }

    fun unwatchLog(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(v) = prefs.edit().putBoolean("enabled", v).apply()

    var sentEnabled: Boolean
        get() = prefs.getBoolean("sent_enabled", true)
        set(v) = prefs.edit().putBoolean("sent_enabled", v).apply()

    var receivedEnabled: Boolean
        get() = prefs.getBoolean("received_enabled", false)
        set(v) = prefs.edit().putBoolean("received_enabled", v).apply()

    var sentSound: String
        get() = prefs.getString("sent_sound", SoundLibrary.BUILTIN_FAAAH)!!
        set(v) = prefs.edit().putString("sent_sound", v).apply()

    var receivedSound: String
        get() = prefs.getString("received_sound", SoundLibrary.BUILTIN_CHIME)!!
        set(v) = prefs.edit().putString("received_sound", v).apply()

    /** Play through the alarm stream, which is heard even when the ringer is on silent/vibrate. */
    var playOnSilent: Boolean
        get() = prefs.getBoolean("play_on_silent", false)
        set(v) = prefs.edit().putBoolean("play_on_silent", v).apply()

    /** Adds a loudness boost on top of the phone's volume. */
    var louder: Boolean
        get() = prefs.getBoolean("louder", true)
        set(v) = prefs.edit().putBoolean("louder", v).apply()

    var bankSendersOnly: Boolean
        get() = prefs.getBoolean("bank_senders_only", true)
        set(v) = prefs.edit().putBoolean("bank_senders_only", v).apply()

    fun isEnabled(direction: UpiParser.Direction) = when (direction) {
        UpiParser.Direction.SENT -> sentEnabled
        UpiParser.Direction.RECEIVED -> receivedEnabled
    }

    fun soundFor(direction: UpiParser.Direction) = when (direction) {
        UpiParser.Direction.SENT -> sentSound
        UpiParser.Direction.RECEIVED -> receivedSound
    }

    /**
     * Some banks send two SMS for one payment (bank alert + UPI app alert).
     * Returns false when this alert repeats the previous one (see [isDuplicate]).
     */
    fun shouldPlay(txn: UpiParser.Txn, now: Long = System.currentTimeMillis()): Boolean {
        val key = dedupeKey(txn)
        val lastKey = prefs.getString("last_key", null)
        val lastAt = prefs.getLong("last_at", 0)
        prefs.edit().putString("last_key", key).putLong("last_at", now).apply()
        return !isDuplicate(key, lastKey, now - lastAt)
    }

    companion object {
        /**
         * The bank's reference number identifies a payment; without one, direction and amount have to do.
         * Direction stays in the key: a transfer between your own accounts sends a debit and a credit SMS
         * with the same reference, and both should play.
         */
        fun dedupeKey(txn: UpiParser.Txn) =
            txn.ref?.let { "ref:${txn.direction}|$it" } ?: "${txn.direction}|${txn.amount}"

        /**
         * The same alert sent twice. A repeated reference number is the same payment, whenever it comes.
         * Without one, two payments of the same amount a few seconds apart are more likely a resent alert.
         */
        fun isDuplicate(key: String, lastKey: String?, sinceLastMs: Long): Boolean = when {
            key != lastKey -> false
            key.startsWith("ref:") -> sinceLastMs < 30 * 60_000
            else -> sinceLastMs < 15_000
        }
    }

    data class LogEntry(val at: Long, val direction: String, val amount: String?, val sender: String?, val note: String) {
        enum class Outcome { PLAYED, SILENT, SKIPPED, FAILED, PENDING }

        /** What happened, read back from the note the receiver wrote, for the Recent list's status dot. */
        fun outcome(): Outcome = when {
            note.startsWith("played") -> Outcome.PLAYED
            note.startsWith("silent") -> Outcome.SILENT
            note.startsWith("skipped") -> Outcome.SKIPPED
            note.startsWith("couldn't") -> Outcome.FAILED
            else -> Outcome.PENDING
        }

        /**
         * The note, short enough for one line in the Recent list, e.g. "Played · volume 3/7" for
         * "played (notification volume 3/7)". The full note stays in the screen-reader description.
         */
        fun summary(): String {
            val inner = Regex("\\((.*)\\)").find(note)?.groupValues?.get(1)
            return when (outcome()) {
                Outcome.PLAYED -> inner?.let { "Played · " + it.removePrefix("notification ").removePrefix("alarm ") } ?: "Played"
                Outcome.SILENT -> "Silent: " + note.removePrefix("silent:").trim()
                Outcome.SKIPPED -> if (inner?.contains("duplicate") == true) "Skipped · duplicate SMS" else "Skipped"
                Outcome.FAILED -> "Couldn't play"
                Outcome.PENDING -> if (note.startsWith("starting")) "Starting…" else note.replaceFirstChar { it.uppercase() }
            }
        }
    }

    fun addLog(entry: LogEntry) {
        val list = JSONArray()
        list.put(
            JSONObject()
                .put("at", entry.at).put("dir", entry.direction)
                .put("amt", entry.amount ?: "").put("from", entry.sender ?: "").put("note", entry.note)
        )
        val old = JSONArray(prefs.getString("log", "[]"))
        for (i in 0 until minOf(old.length(), 19)) list.put(old.get(i))
        prefs.edit().putString("log", list.toString()).apply()
    }

    /** Replaces the note of the newest entry, e.g. "starting sound…" with how playback went. */
    fun updateLatestNote(note: String) {
        val arr = JSONArray(prefs.getString("log", "[]"))
        if (arr.length() == 0) return
        arr.getJSONObject(0).put("note", note)
        prefs.edit().putString("log", arr.toString()).apply()
    }

    fun log(): List<LogEntry> {
        val arr = JSONArray(prefs.getString("log", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            LogEntry(
                o.getLong("at"), o.getString("dir"),
                o.getString("amt").ifEmpty { null }, o.getString("from").ifEmpty { null }, o.getString("note")
            )
        }
    }

    /** Empties Recent and returns what it held, for Undo. */
    fun clearLog(): String {
        val old = prefs.getString("log", "[]") ?: "[]"
        prefs.edit().remove("log").apply()
        return old
    }

    /** Puts back what [clearLog] returned, after anything logged since, keeping the newest first. */
    fun restoreLog(saved: String) {
        val merged = JSONArray(prefs.getString("log", "[]"))
        val old = JSONArray(saved)
        for (i in 0 until old.length()) if (merged.length() < 20) merged.put(old.get(i))
        prefs.edit().putString("log", merged.toString()).apply()
    }
}
