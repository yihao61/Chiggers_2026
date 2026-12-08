package com.example.ridervoice.voice

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ridervoice.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class VoiceRecognitionInstrumentedTest {
    @Test
    fun languageSwitchAndFallbackRejectCallbacksFromRetiredSessions() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val started = LinkedBlockingQueue<TestRecognitionSession>()
        val heard = mutableListOf<List<String>>()
        var status = VoiceStatus(null, null, null)
        lateinit var voice: Voice
        instrumentation.runOnMainSync {
            voice = Voice(
                context = instrumentation.targetContext,
                initialLanguage = RiderLanguage.ENGLISH,
                onHeard = { heard.add(it) },
                openRecognizer = { TestRecognitionSession(started) },
                onStatus = { status = it }
            )
            voice.listen()
        }

        try {
            val english = awaitSession(started, "en-SG")
            instrumentation.runOnMainSync {
                voice.selectLanguage(RiderLanguage.MANDARIN)
                voice.listen()
            }
            val mandarin = awaitSession(started, "zh-CN")
            instrumentation.runOnMainSync {
                assertTrue(english.closed)
                mandarin.callbacks.onReadyForSpeech(null)

                english.callbacks.onReadyForSpeech(null)
                english.callbacks.onError(SpeechRecognizer.ERROR_NETWORK)
                english.callbacks.onResults(result("骑手，接单"))

                assertTrue(heard.isEmpty())
                assertEquals("zh-CN", status.recognitionTag)
                assertEquals(null, status.notice)
                mandarin.callbacks.onError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
                val mandarinResources = instrumentation.targetContext.withRiderLanguage(RiderLanguage.MANDARIN)
                assertEquals(mandarinResources.getString(R.string.recognition_fallback, "zh-TW"), status.notice)
            }

            val fallback = awaitSession(started, "zh-TW")
            instrumentation.runOnMainSync {
                assertTrue(mandarin.closed)
                fallback.callbacks.onReadyForSpeech(null)
                mandarin.callbacks.onResults(result("騎手，接單"))
                fallback.callbacks.onPartialResults(result("騎手，接單"))

                assertTrue(heard.isEmpty())
                assertEquals("zh-TW", status.recognitionTag)
                fallback.callbacks.onResults(result("騎手，接單"))
                assertEquals(listOf(listOf("騎手，接單")), heard)
                voice.listen()
            }

            val next = awaitSession(started, "zh-TW")
            instrumentation.runOnMainSync {
                voice.stopAll()
                assertTrue(next.closed)
                next.callbacks.onResults(result("騎手，接單"))
                assertEquals(listOf(listOf("騎手，接單")), heard)
                voice.selectLanguage(RiderLanguage.TAMIL)
                voice.listen()
            }

            val tamil = awaitSession(started, "ta-IN")
            instrumentation.runOnMainSync {
                tamil.callbacks.onReadyForSpeech(null)
                assertEquals("ta-IN", status.recognitionTag)
                tamil.callbacks.onResults(result("ஓட்டுநர், ஏற்று"))
                assertEquals(listOf(listOf("騎手，接單"), listOf("ஓட்டுநர், ஏற்று")), heard)
            }
        } finally {
            instrumentation.runOnMainSync { voice.release() }
        }
    }

    private fun result(text: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
    }

    private fun awaitSession(started: LinkedBlockingQueue<TestRecognitionSession>, expectedLocale: String):
        TestRecognitionSession {
        val session = checkNotNull(started.poll(5, TimeUnit.SECONDS)) { "Expected recognition in $expectedLocale" }
        assertEquals(expectedLocale, session.locale)
        return session
    }

    private class TestRecognitionSession(
        private val started: LinkedBlockingQueue<TestRecognitionSession>
    ) : RecognitionSession {
        lateinit var locale: String
        lateinit var callbacks: RecognitionListener
        var closed = false
            private set

        override fun start(intent: Intent, listener: RecognitionListener) {
            locale = checkNotNull(intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
            callbacks = listener
            started.add(this)
        }

        override fun close() {
            closed = true
        }
    }
}
