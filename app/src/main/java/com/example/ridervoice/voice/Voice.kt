package com.example.ridervoice.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.ridervoice.ai.Language
import com.example.ridervoice.ai.Languages
import java.util.Locale

// JOB: talking (text-to-speech) and listening (speech recognition).

class Voice(
    private val context: Context,
    /** Called with the phone's best guesses after the rider finishes a phrase. */
    private val onHeard: (List<String>) -> Unit,
    /** Short text to show on screen, such as what the mic is picking up. */
    private val onInfo: (String) -> Unit
) {
    /** The language the mic listens for. Examples: en-SG, cmn-Hans-CN, ms-MY, ta-IN */
    var language = Languages.default.speechLocale

    /** Switches both the mic language and the speaking voice to match the rider's choice. */
    fun setLanguage(lang: Language) {
        language = lang.speechLocale
        if (ttsReady) tts?.setLanguage(toLocale(lang.ttsLocale))
    }

    private fun toLocale(tag: String): Locale = Locale.forLanguageTag(tag)

    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechId = 0
    private var afterSpeech: (() -> Unit)? = null

    private var recognizer: SpeechRecognizer? = null
    private var micWanted = false
    private val startMic = Runnable { startListening() }
    private val tone by lazy {
        try { ToneGenerator(AudioManager.STREAM_MUSIC, 80) } catch (e: RuntimeException) { null }
    }

    init {
        tts = TextToSpeech(context) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (ttsReady) tts?.setLanguage(toLocale(language))
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { handler.post { speechFinished(id) } }
            @Deprecated("Required by Android")
            override fun onError(id: String?) { handler.post { speechFinished(id) } }
        })
    }

    // ── Talking ──

    /** Says the text, then runs "then". The mic is off while talking, so the app can't hear itself. */
    fun say(text: String, then: () -> Unit) {
        stopListening()
        afterSpeech = then
        val id = (++speechId).toString()
        val ok = ttsReady && tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
        if (!ok) handler.postDelayed({ speechFinished(id) }, 1_500)
    }

    fun beep() {
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
    }

    private fun speechFinished(id: String?) {
        if (id != speechId.toString()) return
        val next = afterSpeech
        afterSpeech = null
        next?.invoke()
    }

    // ── Listening ──

    /** Keeps listening until stopListening() is called. Call it again after handling each phrase. */
    fun listen() {
        micWanted = true
        restartMic(300)
    }

    fun stopListening() {
        micWanted = false
        handler.removeCallbacks(startMic)
        recognizer?.cancel()
    }

    /** Stops everything: talking, listening and anything waiting to happen. */
    fun stopAll() {
        afterSpeech = null
        handler.removeCallbacksAndMessages(null)
        tts?.stop()
        stopListening()
    }

    fun release() {
        stopAll()
        recognizer?.destroy()
        tts?.shutdown()
        tone?.release()
    }

    private fun startListening() {
        if (!micWanted) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onInfo("No speech service on this phone. Install or update the Google app.")
            return
        }
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        })
    }

    /** Android stops listening after each phrase or silence, so we keep restarting it. */
    private fun restartMic(delay: Long) {
        if (!micWanted) return
        handler.removeCallbacks(startMic)
        handler.postDelayed(startMic, delay)
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            if (!micWanted) return
            val options = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            if (options.isEmpty()) { restartMic(150); return }
            onInfo("Heard: ${options.first()}")
            onHeard(options)
        }

        // Only shown on screen. We wait for the full phrase before acting on it.
        override fun onPartialResults(partial: Bundle?) {
            val text = partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (micWanted && !text.isNullOrBlank()) onInfo("Hearing: $text")
        }

        override fun onError(error: Int) {
            if (!micWanted) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> restartMic(150)
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    onInfo("No internet for speech recognition")
                    restartMic(1_500)
                }
                12, 13 -> {
                    onInfo("$language isn't available on this phone. Using English.")
                    language = "en-US"
                    restartMic(500)
                }
                else -> {
                    onInfo("Mic restarting (error $error)")
                    recognizer?.destroy()
                    recognizer = null
                    restartMic(1_000)
                }
            }
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
