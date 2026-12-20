package com.upiaudio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * The soundboard: two built-in sounds (Faaah for money sent, Cash register for money received) plus any audio files
 * you add. Added files are copied into the app's private storage, so they keep working if the original is moved or
 * deleted. The file's name (without extension) is the sound's name.
 */
class SoundLibrary(private val context: Context) {

    data class Sound(val id: String, val name: String, val builtin: Boolean)

    companion object {
        const val BUILTIN_FAAAH = "builtin:faaah"
        const val BUILTIN_CASH_REGISTER = "builtin:cash_register"

        /** Required limits for an added sound. The preferred ones are only advice, shown in [RULES]. */
        const val MAX_BYTES = 5L * 1024 * 1024
        const val MAX_MS = 10_000L

        /** Encoders pad a clip by a few tens of ms, so a clip trimmed to exactly 10 s still counts as 10 s. */
        private const val LENGTH_GRACE_MS = 500L
        const val MAX_NAME = 40

        /** The file rules, as shown under the Soundboard card and under "Add a sound". */
        const val RULES = "MP3, M4A, OGG or WAV · up to 10 s and 5 MB. Short, loud clips of 1–3 s work best."

        private val builtins = listOf(
            Sound(BUILTIN_FAAAH, "Faaah", true),
            Sound(BUILTIN_CASH_REGISTER, "Cash register", true),
        )

        fun defaultFor(direction: UpiParser.Direction) = when (direction) {
            UpiParser.Direction.SENT -> BUILTIN_FAAAH
            UpiParser.Direction.RECEIVED -> BUILTIN_CASH_REGISTER
        }

        /**
         * "cash-register_sound_effect (1).mp3" → "Cash register sound effect (1)". Blank → "Sound". With
         * [stripExtension] off (a typed name), "Mr. Bean" stays "Mr. Bean".
         */
        fun tidyName(fileName: String, stripExtension: Boolean = true): String {
            val base = if (stripExtension) fileName.substringBeforeLast('.', fileName) else fileName
            // File names use _ and - for spaces; a typed name keeps its hyphens ("Cha-ching").
            return (if (stripExtension) base.replace(Regex("""[_\-]+"""), " ") else base.replace('_', ' '))
                .replace(Regex("""[^\p{L}\p{M}\p{N} .()'&!,\-]"""), "") // \p{M}: Indic vowel signs
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trimStart('.', ' ') // a leading dot would make a hidden file with an empty name
                .take(MAX_NAME)
                .trim()
                .replaceFirstChar { it.uppercase() }
                .ifBlank { "Sound" }
        }

        /** Why a file can't be added, or null when it can. [durationMs] is null when Android can't read it as audio. */
        fun problem(name: String, bytes: Long, durationMs: Long?): String? = when {
            bytes > MAX_BYTES -> "$name is ${megabytes(bytes)}. Sounds can be up to 5 MB: pick a shorter clip."
            durationMs == null || durationMs <= 0 -> "$name isn't audio this phone can play. Try an MP3 or M4A."
            durationMs > MAX_MS + LENGTH_GRACE_MS -> "$name is ${length(durationMs)} long. Sounds can be up to 10 s: trim it and add it again."
            else -> null
        }

        /** 1340 → "1.3 s", 42_000 → "42 s", 222_000 → "3:42". */
        fun length(ms: Long): String = when {
            ms < 9_950 -> "%.1f s".format(java.util.Locale.US, ms / 1000.0)
            ms < 60_000 -> "${(ms + 500) / 1000} s"
            else -> "%d:%02d".format(java.util.Locale.US, ms / 60_000, ms / 1000 % 60)
        }

        private fun megabytes(bytes: Long) = "%.1f MB".format(java.util.Locale.US, bytes / (1024.0 * 1024.0))

        private val durations = HashMap<String, Long>()
    }

    private val dir = File(context.filesDir, "sounds").apply { mkdirs() }

    fun all(): List<Sound> = builtins + (dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() }?.map {
        Sound("file:${it.name}", it.nameWithoutExtension, false)
    } ?: emptyList())

    /** True for a built-in sound or an added file that still exists. Stale ids (removed sounds) fall back to defaults. */
    fun isKnown(id: String): Boolean = builtins.any { it.id == id } || fileFor(id) != null

    fun nameOf(id: String): String = all().firstOrNull { it.id == id }?.name ?: "Faaah"

    /** Raw resource id for a built-in sound, or null for an added file. */
    fun rawResFor(id: String): Int? = when (id) {
        BUILTIN_FAAAH -> R.raw.faaah
        BUILTIN_CASH_REGISTER -> R.raw.cash_register
        else -> null
    }

    /** File for an added sound, or null if it is built in or was deleted. */
    fun fileFor(id: String): File? =
        if (id.startsWith("file:")) File(dir, id.removePrefix("file:")).takeIf { it.isFile } else null

    /** Length in ms, or null when it can't be read. Cached, as rows show it on every refresh. */
    fun durationMs(id: String): Long? {
        val file = fileFor(id)
        val res = rawResFor(id)
        if (file == null && res == null) return null
        val key = file?.let { "$id@${it.lastModified()}@${it.length()}" } ?: id
        synchronized(durations) { durations[key]?.let { return it } }
        val r = MediaMetadataRetriever()
        val ms = try {
            if (file != null) {
                r.setDataSource(file.absolutePath)
            } else {
                context.resources.openRawResourceFd(res!!).use { r.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        } ?: return null
        synchronized(durations) { durations[key] = ms }
        return ms
    }

    /**
     * Copies a picked audio file into the library and returns its id, or throws with a message that says what to fix.
     * Blocking: call it off the main thread.
     */
    fun import(uri: Uri): String {
        val resolver = context.contentResolver
        var displayName = "That file"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { displayName = it }
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        if (size > MAX_BYTES) throw IllegalArgumentException(problem(displayName, size, null))

        val ext = displayName.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5)
        val target = freeFile(tidyName(displayName), if (ext.isEmpty()) "" else ".$ext")

        try {
            resolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Couldn't open $displayName." }
                target.outputStream().use { out ->
                    // Providers don't always report a size, so the cap is enforced while copying too.
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) throw IllegalArgumentException(problem(displayName, total, null))
                        out.write(buffer, 0, n)
                    }
                }
            }
            val id = "file:${target.name}"
            problem(displayName, target.length(), durationMs(id))?.let { throw IllegalArgumentException(it) }
            return id
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    /** Renames an added sound and returns its new id (the id is the file name). Built-in sounds can't be renamed. */
    fun rename(id: String, newName: String): String {
        val file = requireNotNull(fileFor(id)) { "That sound is gone." }
        val name = tidyName(newName, stripExtension = false)
        if (name == file.nameWithoutExtension) return id
        val ext = file.name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        val target = freeFile(name, ext)
        check(file.renameTo(target)) { "Couldn't rename it." }
        return "file:${target.name}"
    }

    fun delete(id: String) {
        fileFor(id)?.delete()
    }

    /** "Name.mp3", or "Name (2).mp3" when that's taken. */
    private fun freeFile(name: String, ext: String): File {
        var target = File(dir, "$name$ext")
        var n = 2
        while (target.exists()) target = File(dir, "$name ($n)$ext").also { n++ }
        return target
    }
}
