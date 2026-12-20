package com.upiaudio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** All app state lives in one small SharedPreferences file. */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("upi_audio", Context.MODE_PRIVATE)
    private val library by lazy { SoundLibrary(context.applicationContext) }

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
        get() = prefs.getBoolean("received_enabled", true)
        set(v) = prefs.edit().putBoolean("received_enabled", v).apply()

    // A stored sound that no longer exists (a removed file, or the old Cha-ching and Chime built-ins) falls back to
    // that event's default: Faaah for money sent, Cash register for money received.
    var sentSound: String
        get() = soundOrDefault("sent_sound", UpiParser.Direction.SENT)
        set(v) = prefs.edit().putString("sent_sound", v).apply()

    var receivedSound: String
        get() = soundOrDefault("received_sound", UpiParser.Direction.RECEIVED)
        set(v) = prefs.edit().putString("received_sound", v).apply()

    private fun soundOrDefault(key: String, direction: UpiParser.Direction): String =
        prefs.getString(key, null)?.takeIf { library.isKnown(it) } ?: SoundLibrary.defaultFor(direction)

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

    /** The event's usual sound: it plays for every payment that no [AmountRule] catches. */
    fun soundFor(direction: UpiParser.Direction) = when (direction) {
        UpiParser.Direction.SENT -> sentSound
        UpiParser.Direction.RECEIVED -> receivedSound
    }

    /** The sound for a payment of [amount]: the highest matching amount rule, else the usual sound. */
    fun soundFor(direction: UpiParser.Direction, amount: String?): String =
        AmountRule.pick(amountRules, direction, amount, library::isKnown) ?: soundFor(direction)

    /** Amount rules whose sound still exists. */
    val amountRules: List<AmountRule>
        get() = AmountRule.decode(prefs.getString("amount_rules", null)).filter { library.isKnown(it.soundId) }

    fun ruleFor(soundId: String, direction: UpiParser.Direction): AmountRule? =
        amountRules.firstOrNull { it.soundId == soundId && it.direction == direction }

    /** Sets or (with a null [min]) removes [soundId]'s rule for [direction]. */
    fun setRule(soundId: String, direction: UpiParser.Direction, min: Long?) {
        val rest = amountRules.filterNot { it.soundId == soundId && it.direction == direction }
        saveRules(if (min == null) rest else rest + AmountRule(direction, soundId, min))
    }

    /** Keeps a renamed sound's usual-sound picks and amount rules. */
    fun soundRenamed(oldId: String, newId: String) {
        if (prefs.getString("sent_sound", null) == oldId) sentSound = newId
        if (prefs.getString("received_sound", null) == oldId) receivedSound = newId
        saveRules(AmountRule.decode(prefs.getString("amount_rules", null)).map {
            if (it.soundId == oldId) it.copy(soundId = newId) else it
        })
    }

    /** Forgets a removed sound: its events go back to their defaults and its amount rules go. */
    fun soundRemoved(id: String) {
        if (prefs.getString("sent_sound", null) == id) prefs.edit().remove("sent_sound").apply()
        if (prefs.getString("received_sound", null) == id) prefs.edit().remove("received_sound").apply()
        saveRules(AmountRule.decode(prefs.getString("amount_rules", null)).filterNot { it.soundId == id })
    }

    private fun saveRules(rules: List<AmountRule>) = prefs.edit().putString("amount_rules", AmountRule.encode(rules)).apply()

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
            // The last bracketed part: "played Song (2) (notification volume 3/7)" → "notification volume 3/7".
            val inner = Regex("\\(([^()]*)\\)\\s*$").find(note)?.groupValues?.get(1)
            return when (outcome()) {
                Outcome.PLAYED -> {
                    // Notes from before sounds were named read "played (notification volume 3/7)".
                    val rest = note.removePrefix("played")
                    val sound = (if (inner != null) rest.substringBeforeLast(" (", "") else rest).trim()
                    "Played" + (if (sound.isEmpty()) "" else " $sound") +
                        (inner?.let { " · " + it.removePrefix("notification ").removePrefix("alarm ") } ?: "")
                }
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
