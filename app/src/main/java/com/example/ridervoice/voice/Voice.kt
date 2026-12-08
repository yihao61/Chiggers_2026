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
import java.util.Locale

data class VoiceStatus(
    val recognitionTag: String?,
    val speechTag: String?,
    val notice: String?,
    val recognitionBlocked: Boolean = false
)

class Voice(
    private val context: Context,
    initialLanguage: RiderLanguage,
    private val onHeard: (List<String>) -> Unit,
    private val onStatus: (VoiceStatus) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var language = initialLanguage
    private var ttsReady = false
    private var speechTag: String? = null
    private var speechId = 0
    private var afterSpeech: (() -> Unit)? = null
    private var speechTimeout: Runnable? = null
    private var released = false

    private var recognizer: SpeechRecognizer? = null
    private var recognitionTag: String? = null
    private var recognitionIndex = 0
    private var micWanted = false
    private var notice: String? = null
    private var recognitionBlocked = false
    private val startMic = Runnable { startListening() }
    private val tone = lazy {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull()
    }

    private val tts = TextToSpeech(context) { result ->
        handler.post {
            if (!released) {
                ttsReady = result == TextToSpeech.SUCCESS
                applySpeechLanguage()
            }
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) {
                handler.post { finishSpeech(id) }
            }
            @Deprecated("Required by Android")
            override fun onError(id: String?) {
                handler.post { finishSpeech(id, "Speech playback unavailable") }
            }
        })
    }

    fun selectLanguage(selected: RiderLanguage) {
        if (language == selected) return
        stopAll()
        language = selected
        recognitionIndex = 0
        applySpeechLanguage()
    }

    private fun applySpeechLanguage() {
        speechTag = if (ttsReady) language.localeTags.firstNotNullOfOrNull { tag ->
            val locale = Locale.forLanguageTag(tag)
            if (tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) null
            else tts.voice?.locale?.toLanguageTag() ?: tag
        } else null
        publish()
    }

    fun say(text: String, then: () -> Unit) {
        stopListening()
        cancelSpeech()
        val id = speechId.toString()
        afterSpeech = then
        val spoken = speechTag != null &&
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
        val timeout = Runnable {
            tts.stop()
            finishSpeech(id, if (spoken) "Speech playback timed out" else "Speech playback unavailable")
        }
        speechTimeout = timeout
        handler.postDelayed(timeout, if (spoken) 20_000 else 0)
    }

    private fun finishSpeech(id: String?, error: String? = null) {
        if (id != speechId.toString()) return
        val next = afterSpeech ?: return
        afterSpeech = null
        speechTimeout?.let(handler::removeCallbacks)
        speechTimeout = null
        if (error != null) {
            notice = error
            publish()
        }
        next()
    }

    private fun cancelSpeech() {
        speechId++
        afterSpeech = null
        speechTimeout?.let(handler::removeCallbacks)
        speechTimeout = null
        tts.stop()
    }

    fun beep() {
        tone.value?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
    }

    fun listen() {
        micWanted = true
        retry(300)
    }

    fun stopListening() {
        micWanted = false
        handler.removeCallbacks(startMic)
        retireRecognizer()
    }

    fun stopAll() {
        cancelSpeech()
        stopListening()
        recognitionTag = null
        recognitionBlocked = false
        notice = null
        publish()
    }

    fun release() {
        released = true
        stopAll()
        handler.removeCallbacksAndMessages(null)
        tts.shutdown()
        if (tone.isInitialized()) tone.value?.release()
    }

    private fun publish() {
        if (!released) onStatus(VoiceStatus(recognitionTag, speechTag, notice, recognitionBlocked))
    }

    private fun retireRecognizer() {
        val previous = recognizer
        recognizer = null
        if (previous != null) {
            previous.cancel()
            previous.destroy()
        }
    }

    private fun startListening() {
        if (!micWanted || recognizer != null) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            recognitionTag = null
            recognitionBlocked = true
            notice = "Speech recognition unavailable. Use the buttons."
            publish()
            return
        }
        val tag = language.localeTags[recognitionIndex]
        try {
            val attempt = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = attempt
            attempt.setRecognitionListener(listener(attempt, tag))
            attempt.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            })
        } catch (_: SecurityException) {
            stopListening()
            recognitionTag = null
            recognitionBlocked = true
            notice = "Microphone permission unavailable. Use the buttons."
            publish()
        } catch (_: IllegalStateException) {
            handleRecognitionError(SpeechRecognizer.ERROR_CLIENT)
        }
    }

    private fun retry(delay: Long) {
        if (!micWanted) return
        handler.removeCallbacks(startMic)
        handler.postDelayed(startMic, delay)
    }

    private fun listener(attempt: SpeechRecognizer, tag: String) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (recognizer !== attempt) return
            recognitionTag = tag
            recognitionBlocked = false
            notice = null
            publish()
        }

        override fun onResults(results: Bundle?) {
            if (recognizer !== attempt) return
            val options = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            retireRecognizer()
            if (options.isEmpty()) retry(250) else onHeard(options)
        }

        override fun onError(error: Int) {
            if (recognizer === attempt) handleRecognitionError(error)
        }

        override fun onPartialResults(partial: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun handleRecognitionError(error: Int) {
        retireRecognizer()
        if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            recognitionBlocked = true
        }
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> retry(250)
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                notice = "Recognition network unavailable. Use the buttons."
                retry(1_500)
            }
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                recognitionTag = null
                if (recognitionIndex + 1 < language.localeTags.size) {
                    recognitionIndex++
                    notice = "Trying recognition in ${language.localeTags[recognitionIndex]}."
                    retry(250)
                } else {
                    notice = "Recognition unavailable for ${language.label}. Use the buttons."
                }
            }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                recognitionTag = null
                notice = "Microphone unavailable. Use the buttons."
            }
            else -> {
                notice = "Reconnecting speech recognition. Use the buttons."
                retry(1_000)
            }
        }
        publish()
    }
}
