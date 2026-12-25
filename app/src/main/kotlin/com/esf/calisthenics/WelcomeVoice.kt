package com.esf.calisthenics

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import com.esf.calisthenics.core.domain.story.WelcomeLine
import com.esf.calisthenics.core.domain.story.WelcomeLines
import java.util.Locale

/**
 * Says welcome when the athlete opens the app: a recording from `assets/voice`, or the phone's own voice where there is none.
 * Never over music, a call, a silent phone or a screen reader. Everything is said on the phone: the name goes nowhere.
 */
class WelcomeVoice(context: Context) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("esf_voice", Context.MODE_PRIVATE)
    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var player: MediaPlayer? = null
    private var speech: TextToSpeech? = null

    var on: Boolean
        get() = prefs.getBoolean("on", true)
        set(value) { prefs.edit().putBoolean("on", value).apply(); if (!value) stop() }

    /** Whether it is time for a welcome. Asking counts as giving it. */
    fun due(now: Long): Boolean {
        val last = prefs.getLong("last", 0)
        if (now - last in 0 until WelcomeLines.QUIET_MS) return false
        prefs.edit().putLong("last", now).apply()
        return true
    }

    fun welcome(line: WelcomeLine, name: String) {
        if (on && !busy()) say(line, name)
    }

    /** From the settings: always heard, whatever else is going on. */
    fun say(line: WelcomeLine, name: String) {
        stop()
        if (!play(line)) speak(line.to(name))
    }

    private fun busy(): Boolean {
        val audio = context.getSystemService(AudioManager::class.java)
        val reader = context.getSystemService(AccessibilityManager::class.java)
        return audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || audio.isMusicActive || audio.mode != AudioManager.MODE_NORMAL || reader.isTouchExplorationEnabled
    }

    private fun play(line: WelcomeLine): Boolean = runCatching {
        context.assets.openFd("voice/${line.id}.mp3").use { file ->
            player = MediaPlayer().apply {
                setAudioAttributes(sound)
                setDataSource(file.fileDescriptor, file.startOffset, file.length)
                setOnCompletionListener { stop() }
                prepare()
                start()
            }
        }
        true
    }.getOrDefault(false)

    private fun speak(text: String) {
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
                e.setSpeechRate(0.95f)
                e.speak(text, TextToSpeech.QUEUE_FLUSH, null, "welcome")
            }
        }
        speech = engine
    }

    fun stop() {
        player?.let { p -> runCatching { p.stop() }; p.release() }
        player = null
        speech?.shutdown()
        speech = null
    }
}
