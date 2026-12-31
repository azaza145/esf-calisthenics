package com.esf.calisthenics

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.accessibility.AccessibilityManager
import com.esf.calisthenics.core.domain.story.WelcomeLine
import com.esf.calisthenics.core.domain.story.WelcomeLines
import com.esf.calisthenics.core.model.Tier
import java.util.Locale

/**
 * Welcomes the athlete with the music and the voice of their level. The music opens alone, then goes down under the words.
 * The voice is a recording from `assets/voice/<level>`, or the phone's own voice where there is none.
 * Never over music, a call, a silent phone or a screen reader. Everything is said on the phone: the name goes nowhere.
 */
class WelcomeVoice(context: Context) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("esf_voice", Context.MODE_PRIVATE)
    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var tune: MediaPlayer? = null
    private var speech: TextToSpeech? = null

    var on: Boolean
        get() = prefs.getBoolean("on", true)
        set(value) { prefs.edit().putBoolean("on", value).apply(); if (!value) stop() }

    var music: Boolean
        get() = prefs.getBoolean("music", true)
        set(value) { prefs.edit().putBoolean("music", value).apply(); if (!value) stop() }

    /** Whether it is time for a welcome. Asking counts as giving it. */
    fun due(now: Long): Boolean {
        val last = prefs.getLong("last", 0)
        if (now - last in 0 until WelcomeLines.QUIET_MS) return false
        prefs.edit().putLong("last", now).apply()
        return true
    }

    fun welcome(line: WelcomeLine, name: String, tier: Tier) {
        if (!busy()) start(line, name, tier, on, music)
    }

    /** Somebody who starts with a workout instead of the level test: the words alone, no music over the exercises. */
    fun welcomeWords(line: WelcomeLine, name: String, tier: Tier) {
        if (!busy()) start(line, name, tier, on, music = false)
    }

    /** From the settings: always heard, whatever else is going on. */
    fun sample(line: WelcomeLine, name: String, tier: Tier) = start(line, name, tier, voice = true, music = true)

    /** Something Kairo says, in the phone's own voice. A screen reader reads it already. */
    fun say(text: String) {
        stop()
        if (!context.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled) speak(text, Tier.ADVANCED)
    }

    private fun start(line: WelcomeLine, name: String, tier: Tier, voice: Boolean, music: Boolean) {
        stop()
        val level = tier.name.lowercase()
        if (music) tune = open("music/$level.ogg", AudioAttributes.CONTENT_TYPE_MUSIC, onFail = { tune?.release(); tune = null }) { tune?.release(); tune = null }?.apply { setVolume(OPENING, OPENING) }
        if (!voice) return
        val say = {
            tune?.setVolume(UNDER, UNDER)
            player = open("voice/$level/${line.id}.mp3", AudioAttributes.CONTENT_TYPE_SPEECH, onFail = { player?.release(); player = null; speak(line.to(name), tier) }) { player?.release(); player = null; said() }
            if (player == null) speak(line.to(name), tier)
        }
        if (tune != null) main.postDelayed(say, ALONE_MS) else say()
    }

    private fun said() {
        tune?.setVolume(AFTER, AFTER)
    }

    private fun busy(): Boolean {
        val audio = context.getSystemService(AudioManager::class.java)
        val reader = context.getSystemService(AccessibilityManager::class.java)
        return audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || audio.isMusicActive || audio.mode != AudioManager.MODE_NORMAL || reader.isTouchExplorationEnabled
    }

    /**
     * A sound of the app that starts by itself as soon as it is ready, or null when there is no such file.
     * It gets ready in the background: a slow phone must not hold a picture back for it.
     */
    private fun open(asset: String, type: Int, onFail: () -> Unit, onEnd: () -> Unit): MediaPlayer? = runCatching {
        context.assets.openFd(asset).use { file ->
            val p = MediaPlayer()
            runCatching {
                p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(type).build())
                p.setDataSource(file.fileDescriptor, file.startOffset, file.length)
                p.setOnCompletionListener { onEnd() }
                p.setOnErrorListener { _, _, _ -> onFail(); true }
                p.setOnPreparedListener { it.start() }
                p.prepareAsync()
            }.onFailure { p.release() }.getOrThrow()
            p
        }
    }.getOrNull()

    private fun speak(text: String, tier: Tier) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            val e = engine
            if (status != TextToSpeech.SUCCESS || e == null || e !== speech) return@TextToSpeech
            runCatching {
                // Only a voice that works without internet, so that nothing leaves the phone.
                val voice = e.voices.orEmpty().filter { it.locale.language == Locale.ENGLISH.language && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
                    .maxByOrNull { it.quality } ?: return@TextToSpeech
                e.voice = voice
                e.setAudioAttributes(sound)
                e.setPitch(when (tier) { Tier.BEGINNER -> 1.08f; Tier.INTERMEDIATE -> 1.0f; Tier.ADVANCED -> 0.92f; Tier.LEGEND -> 0.8f })
                e.setSpeechRate(if (tier == Tier.LEGEND) 0.85f else 0.95f)
                e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) { main.post { if (e === speech) said() } }
                    @Deprecated("Deprecated in Java") override fun onError(id: String?) = onDone(id)
                })
                e.speak(text, TextToSpeech.QUEUE_FLUSH, null, "welcome")
            }
        }
        speech = engine
    }

    fun stop() {
        main.removeCallbacksAndMessages(null)
        tune?.let { p -> runCatching { p.stop() }; p.release() }
        tune = null
        player?.let { p -> runCatching { p.stop() }; p.release() }
        player = null
        speech?.shutdown()
        speech = null
    }

    private companion object {
        /** How long the music plays before the voice starts, and how loud it is then, under the voice and after it. */
        const val ALONE_MS = 1_900L
        const val OPENING = 0.7f
        const val UNDER = 0.2f
        const val AFTER = 0.45f
    }
}
