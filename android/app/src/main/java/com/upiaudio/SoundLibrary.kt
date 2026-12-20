package com.upiaudio

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * Your sounds: three built in (Faaah is the default for money sent), plus any audio files you add. Added files are copied into the
 * app's private storage, so they keep working if the original is moved or deleted.
 */
class SoundLibrary(private val context: Context) {

    data class Sound(val id: String, val name: String, val builtin: Boolean)

    companion object {
        const val BUILTIN_FAAAH = "builtin:faaah"
        const val BUILTIN_CHA_CHING = "builtin:cha_ching"
        const val BUILTIN_CHIME = "builtin:chime"
        private const val MAX_BYTES = 25L * 1024 * 1024
    }

    private val dir = File(context.filesDir, "sounds").apply { mkdirs() }

    fun all(): List<Sound> = listOf(
        Sound(BUILTIN_FAAAH, "Faaah (built in)", true),
        Sound(BUILTIN_CHA_CHING, "Cha-ching (built in)", true),
        Sound(BUILTIN_CHIME, "Chime (built in)", true),
    ) + (dir.listFiles()?.sortedBy { it.lastModified() }?.map {
        Sound("file:${it.name}", it.nameWithoutExtension, false)
    } ?: emptyList())

    fun nameOf(id: String): String = all().firstOrNull { it.id == id }?.name ?: "Faaah (built in)"

    /** Raw resource id for a built-in sound, or null for an added file. */
    fun rawResFor(id: String): Int? = when (id) {
        BUILTIN_FAAAH -> R.raw.faaah
        BUILTIN_CHA_CHING -> R.raw.cha_ching
        BUILTIN_CHIME -> R.raw.chime
        else -> null
    }

    /** File for an added sound, or null if it is built in or was deleted. */
    fun fileFor(id: String): File? =
        if (id.startsWith("file:")) File(dir, id.removePrefix("file:")).takeIf { it.exists() } else null

    /** Copies a picked audio file into the library and returns its id. Blocking: call it off the main thread. */
    fun import(uri: Uri): String {
        val resolver = context.contentResolver
        var displayName = "sound"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { displayName = it }
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        require(size <= MAX_BYTES) { "That file is over 25 MB. Pick a shorter clip." }

        val safe = displayName.replace(Regex("""[^\w .()-]"""), "_").take(80).ifBlank { "sound" }
        val base = safe.substringBeforeLast('.', safe)
        val ext = safe.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var target = File(dir, safe)
        var n = 2
        while (target.exists()) target = File(dir, "$base ($n)$ext").also { n++ }

        try {
            resolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Could not open that file." }
                target.outputStream().use { out ->
                    // Providers don't always report a size, so the cap is enforced while copying too.
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= MAX_BYTES) { "That file is over 25 MB. Pick a shorter clip." }
                        out.write(buffer, 0, n)
                    }
                }
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return "file:${target.name}"
    }

    fun delete(id: String) {
        fileFor(id)?.delete()
    }
}
