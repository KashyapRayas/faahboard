package com.upiaudio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Plays one sound at a time. Briefly ducks music or video that is already playing. */
object SoundPlayer {
    private const val TAG = "UpiAudio"

    /** "Make sounds louder": +6 dB. LoudnessEnhancer compresses peaks instead of clipping them. */
    private const val BOOST_MILLIBELS = 600
    private var enhancer: LoudnessEnhancer? = null
    private var current: MediaPlayer? = null
    private var currentId: String? = null
    private var focus: AudioFocusRequest? = null

    /** True while [soundId] is the sound loaded or playing. */
    fun isCurrent(soundId: String) = currentId == soundId

    /**
     * @param onStarted called with the clip length in ms once playback begins, or with -1 on failure.
     */
    fun play(context: Context, soundId: String, alarmStream: Boolean, onStarted: (Long) -> Unit = {}) {
        val app = context.applicationContext
        val library = SoundLibrary(app)
        stop(app)

        val attrs = AudioAttributes.Builder()
            .setUsage(if (alarmStream) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val player = MediaPlayer()
        try {
            player.setAudioAttributes(attrs)
            val file = library.fileFor(soundId)
            if (file != null) {
                player.setDataSource(file.absolutePath)
            } else {
                val res = library.rawResFor(soundId) ?: R.raw.faaah
                app.resources.openRawResourceFd(res).use {
                    player.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            }
            player.setOnPreparedListener {
                if (Settings(app).louder) {
                    enhancer = runCatching {
                        LoudnessEnhancer(it.audioSessionId).apply { setTargetGain(BOOST_MILLIBELS); enabled = true }
                    }.onFailure { e -> Log.w(TAG, "Loudness boost unavailable", e) }.getOrNull()
                }
                requestFocus(app, attrs)
                it.start()
                onStarted(it.duration.toLong().coerceAtLeast(0))
            }
            player.setOnCompletionListener { stop(app) }
            player.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "Playback error $what/$extra")
                stop(app)
                onStarted(-1)
                true
            }
            current = player
            currentId = soundId
            player.prepareAsync()
        } catch (e: Exception) {
            Log.w(TAG, "Could not play $soundId", e)
            player.release()
            current = null
            currentId = null
            Handler(Looper.getMainLooper()).post { onStarted(-1) }
        }
    }

    fun stop(context: Context) {
        current?.let {
            runCatching { if (it.isPlaying) it.stop() }
            it.release()
        }
        current = null
        currentId = null
        enhancer?.release()
        enhancer = null
        focus?.let { context.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun requestFocus(context: Context, attrs: AudioAttributes) {
        // The SMS notification tone arrives a moment later and asks to duck other sounds. Taking that
        // call ourselves (and ignoring it) keeps Android from lowering ours: once ducked, a sound that
        // finishes first is never restored, so every later sound would start almost inaudible.
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { }
            .build()
        context.getSystemService(AudioManager::class.java).requestAudioFocus(req)
        focus = req
    }
}
